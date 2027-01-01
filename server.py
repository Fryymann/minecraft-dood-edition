#!/usr/bin/env python3
"""Sets up and looks after the shared Family World server on a Linux computer. Run it with ./server.

The server runs in the background as a systemd user service, so it starts with the computer. Its world, player list
and backups live in the server folder, outside this project, because the project is public.
"""
import argparse
import importlib.util
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import tarfile
import time
from datetime import datetime
from pathlib import Path

REPO = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("update_game", REPO / "update-game.py")
game = importlib.util.module_from_spec(spec)
spec.loader.exec_module(game)
Problem = game.Problem

FOLDER = Path(os.environ.get("FAMILY_WORLD_SERVER_DIR") or Path.home() / "family-world-server").expanduser()
MEMORY = os.environ.get("FAMILY_WORLD_SERVER_MEMORY") or "4G"
SERVICE = "family-world-server"
UNITS = Path.home() / ".config/systemd/user"
CONSOLE = FOLDER / "console"  # what is written to this pipe is typed into the server
LOG = FOLDER / "logs/latest.log"
FABRIC_INSTALLER = "2.0.1"
BACKUPS_KEPT = 7

# The world for the wagon journey, and where its trail starts.
JOURNEY_SEED = "159"
JOURNEY_SPAWN = "-4455 75 1990"

PROPERTIES = {
    "motd": "Family World",
    "difficulty": "normal",
    "max-players": "8",
    # Only people on the player list get in, and Mojang checks that they are who they say.
    "online-mode": "true",
    "white-list": "true",
    "enforce-whitelist": "true",
    # Otherwise only admins can build near the start.
    "spawn-protection": "0",
}


# --- The running server ---

def systemctl(*args, check=True):
    result = subprocess.run(["systemctl", "--user", *args], capture_output=True, encoding="utf-8")
    if check and result.returncode:
        raise Problem(f"systemctl {' '.join(args)} failed: {result.stderr.strip()}")
    return result.stdout.strip()


def running():
    return systemctl("is-active", SERVICE, check=False) in ("active", "activating")


def need_setup():
    if not (FOLDER / "server.jar").is_file():
        raise Problem(f"There is no server in {FOLDER} yet. Run ./server setup.")


def start():
    need_setup()
    if running():
        print("The server is already running.")
        return
    LOG.unlink(missing_ok=True)
    systemctl("start", SERVICE)
    print("Starting the server. The first time takes a few minutes...", flush=True)
    for _ in range(600):
        if LOG.is_file() and "]: Done (" in LOG.read_text(encoding="utf-8", errors="replace"):
            print("The server is running.")
            return
        if not running():
            break
        time.sleep(1)
    raise Problem(f"The server didn't start. {LOG} says why.")


def stop():
    if not running():
        print("The server isn't running.")
        return
    print("Saving the world and stopping...", flush=True)
    systemctl("stop", SERVICE)
    print("Stopped.")


def type_command(command, wait_for=None, seconds=3):
    """Types a command into the server and returns what the server answered."""
    if not running():
        raise Problem("The server isn't running. Start it with ./server start.")
    before = LOG.stat().st_size
    with CONSOLE.open("w") as console:
        console.write(command + "\n")
    answer = ""
    for _ in range(seconds * 5):
        time.sleep(0.2)
        with LOG.open(encoding="utf-8", errors="replace") as log:
            log.seek(before)
            answer = log.read()
        if wait_for and wait_for in answer:
            return answer
    if wait_for:
        raise Problem(f"The server didn't answer {command!r} in time. {LOG} may say why.")
    return answer


def run_command(command):
    for line in type_command(command).splitlines():
        # Only the answer itself, not the technical details of an error.
        if match := re.match(r"\[[^]]*\] \[[^]]*/INFO\]: (?:System chat: )?(.*)", line):
            print("  " + match[1])


def allow(player):
    run_command(f"whitelist add {player}")
    names = [entry["name"].lower() for entry in json.loads((FOLDER / "whitelist.json").read_text(encoding="utf-8"))]
    if player.lower() not in names:
        print(f"  {player} was NOT added. Check the spelling, then run ./server allow <name>.")
        return False
    return True


# --- Backups ---

def backup():
    need_setup()
    world = FOLDER / "world"
    if not world.is_dir():
        print("There is no world to back up yet.")
        return
    folder = FOLDER / "backups"
    folder.mkdir(exist_ok=True)
    target = folder / f"world-{datetime.now():%Y-%m-%d-%H%M%S}.tar.gz"
    part = target.with_suffix(".part")
    live = running()
    if live:
        type_command("save-off")
    try:
        if live:
            type_command("save-all flush", "Saved the game", 120)
        with tarfile.open(part, "w:gz", compresslevel=3) as archive:
            archive.add(world, "world", filter=lambda item: None if item.name.endswith("session.lock") else item)
        os.replace(part, target)
    finally:
        part.unlink(missing_ok=True)
        if live:
            type_command("save-on")
    for old in sorted(folder.glob("world-*.tar.gz"))[:-BACKUPS_KEPT]:
        old.unlink()
    print(f"Backed up the world to {target}")


# --- Installing ---

def java():
    environment = game.build_environment() or os.environ
    home = environment.get("JAVA_HOME")
    return Path(home) / "bin/java" if home else None


def install_files():
    """Puts the shared mod version, and the Fabric versions it needs, in the server folder."""
    name, mod, properties = game.shared_version()
    minecraft, loader, api = (properties[key] for key in ("minecraft_version", "loader_version", "fabric_api_version"))
    print(f"Downloading the server for Minecraft {minecraft}...")
    server = game.download(f"{game.FABRIC_META}/{minecraft}/{loader}/{FABRIC_INSTALLER}/server/jar")
    new, old = game.jar_changes(FOLDER / "mods", name, mod, api)
    if new:
        game.swap_jars(FOLDER / "mods", new, old)
    game.replace_file(FOLDER / "server.jar", server)


def write_properties(seed):
    path = FOLDER / "server.properties"
    if path.exists():
        return
    lines = [f"{key}={value}" for key, value in {**PROPERTIES, "level-seed": seed}.items()]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_service():
    if not CONSOLE.exists():
        os.mkfifo(CONSOLE, 0o600)
    # Opened for reading and writing, so the server never sees the end of its input.
    run = FOLDER / "run.sh"
    run.write_text(f"#!/bin/bash\ncd {shlex.quote(str(FOLDER))} || exit 1\n"
                   f"exec {shlex.quote(str(java()))} -Xmx{MEMORY} -jar server.jar nogui 0<>console\n", encoding="utf-8")
    run.chmod(0o755)
    quote = lambda path: '"' + str(path).replace("%", "%%") + '"'
    UNITS.mkdir(parents=True, exist_ok=True)
    (UNITS / f"{SERVICE}.service").write_text(f"""[Unit]
Description=Family World Minecraft server

[Service]
ExecStart=/bin/bash {quote(run)}
Restart=on-failure
RestartSec=10
SuccessExitStatus=143
TimeoutStopSec=120

[Install]
WantedBy=default.target
""", encoding="utf-8")
    (UNITS / f"{SERVICE}-backup.service").write_text(f"""[Unit]
Description=Back up the Family World server

[Service]
Type=oneshot
ExecStart=/bin/bash {quote(REPO / 'server')} backup
""", encoding="utf-8")
    (UNITS / f"{SERVICE}-backup.timer").write_text("""[Unit]
Description=Back up the Family World server every night

[Timer]
OnCalendar=*-*-* 04:30
Persistent=true

[Install]
WantedBy=timers.target
""", encoding="utf-8")
    systemctl("daemon-reload")
    systemctl("enable", SERVICE)
    systemctl("enable", "--now", f"{SERVICE}-backup.timer")


def ask(question):
    return input(f"{question} ").strip()


def setup():
    if not shutil.which("systemctl"):
        raise Problem("The server needs Linux with systemd.")
    print(f"Setting up the Family World server in {FOLDER}.")
    if (FOLDER / "server.jar").exists():
        raise Problem("There already is a server there. Use ./server update to get a new version of the mod.")
    print("\nMinecraft servers need you to agree to Mojang's terms: https://aka.ms/MinecraftEULA")
    if not ask("Do you agree? (y/n)").lower().startswith("y"):
        raise Problem("Stopped. Nothing was changed.")
    owner = ask("Your Minecraft name (you'll be the admin):")
    others = ask("Who else can join? Minecraft names with spaces between them:").split()
    names = [owner, *others]
    for name in names:
        if not re.fullmatch(r"\w{3,16}", name, re.ASCII):
            raise Problem(f"{name!r} isn't a Minecraft name. Nothing was changed.")
    seed = ask(f"World seed (press Enter for the wagon journey world, {JOURNEY_SEED}):") or JOURNEY_SEED

    if not java():
        game.install_jdk()
    FOLDER.mkdir(parents=True, exist_ok=True)
    (FOLDER / "eula.txt").write_text("eula=true\n", encoding="utf-8")
    write_properties(seed)
    install_files()
    write_service()
    start()
    if seed == JOURNEY_SEED:
        run_command(f"setworldspawn {JOURNEY_SPAWN}")
    for name in others:
        allow(name)
    if allow(owner):
        run_command(f"op {owner}")
    else:
        print(f"  Then make yourself the admin with: ./server run op {owner}")

    linger = subprocess.run(["loginctl", "enable-linger"], capture_output=True)
    if linger.returncode:
        print("\nTo keep the server running when you're logged out, run: sudo loginctl enable-linger $USER")
    print("\nThe server is set up. On this home network, join it with this computer's address:")
    print("  " + subprocess.run(["hostname", "-I"], capture_output=True, encoding="utf-8").stdout.split(" ")[0])


def update():
    need_setup()
    was_running = running()
    if was_running:
        print("Anyone who is playing will be disconnected.")
        stop()
    backup()
    install_files()
    write_service()
    if was_running:
        start()
    print("Everyone who plays needs this version too, so ask them to run ./update.")


def status():
    need_setup()
    print(f"Server folder: {FOLDER}")
    for path in game.find_jars(FOLDER, game.MOD_JAR):
        print(f"Mod version:   {game.MOD_JAR.fullmatch(path.name)[1]}")
    print(f"Running:       {'yes' if running() else 'no'}")
    if running():
        run_command("list")


def main():
    parser = argparse.ArgumentParser(prog="./server", description="Look after the shared Family World server.")
    commands = parser.add_subparsers(dest="action", required=True)
    for name, text in (("setup", "make the server on this computer"), ("start", "start it"), ("stop", "save and stop it"),
                       ("status", "show whether it runs and who is playing"), ("update", "get the shared mod version"),
                       ("backup", "back up the world now")):
        commands.add_parser(name, help=text)
    for name, text in (("allow", "let a player join"), ("remove", "stop letting a player join")):
        commands.add_parser(name, help=text).add_argument("player")
    commands.add_parser("run", help="run a game command, such as: run supermode grant <player>").add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()

    if args.action == "allow":
        if not allow(args.player):
            sys.exit(1)
    elif args.action == "remove":
        run_command(f"whitelist remove {args.player}")
    elif args.action == "run":
        run_command(" ".join(args.command))
    else:
        {"setup": setup, "start": start, "stop": stop, "status": status, "update": update, "backup": backup}[args.action]()


if __name__ == "__main__":
    try:
        main()
    except (Problem, OSError) as problem:
        sys.exit(f"\n{problem}")
    except (KeyboardInterrupt, EOFError):
        sys.exit("\nStopped.")
