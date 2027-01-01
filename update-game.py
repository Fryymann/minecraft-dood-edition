#!/usr/bin/env python3
"""Puts the Family World mod, and the Fabric versions it needs, into the local Minecraft.

./install runs this once with "setup". ./update gets the latest code and then runs this. With no arguments it shows a menu. Works on Linux, and in WSL, where it updates the
Windows game. Uses only Python's standard library.
"""
import argparse
import hashlib
import io
import json
import os
import platform
import re
import shlex
import shutil
import subprocess
import sys
import tarfile
import tempfile
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

RELEASE_URL = os.environ.get(
    "FAMILY_WORLD_RELEASE_URL",
    "https://api.github.com/repos/Fryymann/minecraft-dood-edition/releases/latest",
)
FABRIC_META = "https://meta.fabricmc.net/v2/versions/loader"
FABRIC_API = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api"
MOD_JAR = re.compile(r"family-world-(.+)\.jar")
API_JAR = re.compile(r"fabric-api-\d.*\.jar")
PROFILE = "family-world"
# A second game with its own worlds and mods, for trying changes nobody else has yet.
TEST_PROFILE = "family-world-test"

REPO = Path(__file__).resolve().parent
if not (REPO / "gradlew").is_file():
    REPO = None  # run straight from the web, without a copy of the project
JDK_URL = os.environ.get(
    "FAMILY_WORLD_JDK_URL",
    "https://api.adoptium.net/v3/assets/latest/25/hotspot?os=linux&image_type=jdk&vendor=eclipse&architecture=",
)
JDKS = Path.home() / ".local/share/jdks"
GAME_VARIABLE = "FAMILY_WORLD_MINECRAFT_DIR"


class Problem(Exception):
    """Something the player can understand and fix."""


# --- Downloads and files ---

def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": "family-world-updater"})
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def download(url):
    try:
        return fetch(url)
    except OSError as error:
        raise Problem(f"Couldn't download {url} ({error})")


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def check_sha256(name, data, expected):
    if sha256(data) != expected.strip().lower():
        raise Problem(f"{name} didn't download correctly. Nothing was changed. Try again.")


def parse_properties(text):
    pairs = (line.split("=", 1) for line in text.splitlines() if "=" in line and not line.lstrip().startswith("#"))
    return {key.strip(): value.strip() for key, value in pairs}


# --- Finding the game ---

def windows_minecraft():
    powershell = shutil.which("powershell.exe") or "/mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe"
    command = "[Console]::OutputEncoding=[Text.Encoding]::UTF8; $env:APPDATA"
    try:
        appdata = subprocess.run([powershell, "-NoProfile", "-Command", command], cwd="/mnt/c",
                                 check=True, capture_output=True, encoding="utf-8").stdout.strip()
        path = subprocess.run(["wslpath", "-u", appdata], check=True, capture_output=True, encoding="utf-8").stdout.strip()
    except (OSError, subprocess.CalledProcessError) as error:
        raise Problem(f"Couldn't find the Windows Minecraft folder from WSL ({error}).\n"
                      f"Set {GAME_VARIABLE} to it in .env. See .env.example.")
    return Path(path) / ".minecraft"


def launcher_files(game):
    # The Microsoft Store launcher keeps its own copy of the profile list.
    names = ("launcher_profiles.json", "launcher_profiles_microsoft_store.json")
    return [game / name for name in names if (game / name).is_file()]


def launcher_places():
    if os.environ.get("WSL_DISTRO_NAME"):
        return [windows_minecraft()]
    return [Path.home() / ".minecraft", Path.home() / ".var/app/com.mojang.Minecraft/.minecraft"]


def find_minecraft():
    if os.environ.get(GAME_VARIABLE):
        game = Path(os.environ[GAME_VARIABLE]).expanduser()
        if not game.is_dir():
            raise Problem(f"{GAME_VARIABLE} is set to {game}, but that isn't a folder.")
        return game

    places = launcher_places()
    for game in places:
        if launcher_files(game):
            return game
    raise Problem(f"Minecraft Java Edition isn't set up in {places[0]} yet.\n"
                  "Open the Minecraft Launcher, sign in, press Play on Java Edition once, close it, then run this again.\n"
                  f"If you use another launcher, such as Prism, set {GAME_VARIABLE} to the instance's minecraft folder in .env. See .env.example.")


def find_jars(game, pattern):
    mods = game / "mods"
    return sorted(path for path in mods.iterdir() if pattern.fullmatch(path.name)) if mods.is_dir() else []


# --- Where the mod comes from ---

def get_release():
    try:
        release = json.loads(fetch(RELEASE_URL))
    except urllib.error.HTTPError as error:
        if error.code == 404:
            raise Problem("No shared version has been published yet.")
        raise Problem(f"GitHub couldn't look up the shared version ({error}). Try again in a while.")
    except OSError as error:
        raise Problem(f"Couldn't reach GitHub to look up the shared version ({error})")
    assets = {asset["name"]: asset for asset in release["assets"]}
    jar = next((name for name in assets if MOD_JAR.fullmatch(name)), None)
    if not jar or "gradle.properties" not in assets:
        raise Problem(f"The shared version {release['tag_name']} is missing files.")
    return {
        "name": jar,
        "version": MOD_JAR.fullmatch(jar)[1],
        "url": assets[jar]["browser_download_url"],
        "sha256": (assets[jar].get("digest") or "").removeprefix("sha256:"),
        "properties_url": assets["gradle.properties"]["browser_download_url"],
    }


def shared_version():
    release = get_release()
    print(f"Downloading Family World {release['version']}...")
    jar = download(release["url"])
    if release["sha256"]:
        check_sha256(release["name"], jar, release["sha256"])
    return release["name"], jar, parse_properties(download(release["properties_url"]).decode())


def build_environment():
    # A JDK 25 unpacked in ~/.local/share/jdks works even when the system's Java is older.
    jdks = sorted(JDKS.glob("*25*/bin/javac"))
    if "JAVA_HOME" in os.environ or not jdks:
        return None
    return {**os.environ, "JAVA_HOME": str(jdks[-1].parent.parent)}


def own_build():
    if not REPO:
        raise Problem("Building needs the project folder. Clone the repository and run the script from there.")
    print("Building the mod from this folder...", flush=True)
    if subprocess.run(["./gradlew", "build"], cwd=REPO, env=build_environment()).returncode != 0:
        raise Problem("The build failed, so your game wasn't changed. The messages above say why. Building needs JDK 25.")
    properties = parse_properties((REPO / "gradle.properties").read_text(encoding="utf-8"))
    name = f"family-world-{properties['version']}.jar"
    return name, (REPO / "build/libs" / name).read_bytes(), properties


# --- Installing ---

def replace_file(path, data):
    """Writes a whole file or leaves the old one alone."""
    path.parent.mkdir(parents=True, exist_ok=True)
    part = path.with_name(path.name + ".new")
    part.write_bytes(data)
    os.replace(part, path)


def swap_jars(mods, new, old):
    """Swaps jars by renaming, so a locked file (Minecraft running) leaves the old set in place."""
    mods.mkdir(exist_ok=True)
    moved, placed = [], []
    try:
        for name, data in new.items():
            (mods / f"{name}.new").write_bytes(data)
        for path in old:
            os.replace(path, f"{path}.old")
            moved.append(path)
        for name in new:
            os.replace(mods / f"{name}.new", mods / name)
            placed.append(mods / name)
    except OSError as error:
        for path in placed:
            path.unlink()
        for path in moved:
            os.replace(f"{path}.old", path)
        for name in new:
            (mods / f"{name}.new").unlink(missing_ok=True)
        raise Problem(f"Couldn't replace the mod files, so your old ones are still in place.\nClose Minecraft and try again. ({error})")
    for path in moved:
        Path(f"{path}.old").unlink()


def jar_changes(mods, mod_name, mod, api):
    """The mod files to add, and the old copies of them to take away. ./server uses this too."""
    new, old = {}, []
    api_name = f"fabric-api-{api}.jar"
    installed = find_jars(mods.parent, API_JAR)
    if [path.name for path in installed] != [api_name]:
        print(f"Downloading Fabric API {api}...")
        url = f"{FABRIC_API}/{api}/{api_name}"
        data = download(url)
        check_sha256(api_name, data, download(url + ".sha256").decode())
        new[api_name] = data
        old += installed

    installed = find_jars(mods.parent, MOD_JAR)
    if [path.name for path in installed] != [mod_name] or sha256(installed[0].read_bytes()) != sha256(mod):
        new[mod_name] = mod
        old += installed
    return new, old


def read_launcher(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        data.setdefault("profiles", {})
        return data
    except (ValueError, AttributeError):
        raise Problem(f"Couldn't read {path}. Open the Minecraft Launcher once and close it, then try again.")


def launcher_path(folder):
    """A folder the way the launcher writes it, which is a Windows path in WSL."""
    if not os.environ.get("WSL_DISTRO_NAME"):
        return str(folder)
    try:
        return subprocess.run(["wslpath", "-w", str(folder)], check=True, capture_output=True, encoding="utf-8").stdout.strip()
    except (OSError, subprocess.CalledProcessError) as error:
        raise Problem(f"Couldn't get the Windows path of {folder} ({error}).")


def set_launcher_profile(path, version_id, key, name, folder):
    data = read_launcher(path)
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.000Z")
    profile = data["profiles"].setdefault(key, {
        "name": name, "type": "custom", "icon": "Grass", "created": now, "lastUsed": now,
    })
    profile["lastVersionId"] = version_id
    if folder:
        profile["gameDir"] = folder
    shutil.copyfile(path, f"{path}.family-world-backup")
    replace_file(path, json.dumps(data, indent=2, ensure_ascii=False).encode())


def install(game, source, yes, test=False):
    """Puts the mod in the game, or with test in a second game next to it that has its own worlds and mods."""
    mod_name, mod, properties = source
    key, name = (TEST_PROFILE, "Family World Test") if test else (PROFILE, "Family World")
    if test and not launcher_files(game):
        raise Problem("The separate test game needs the official Minecraft Launcher. In another launcher, copy your instance and set\n"
                      f"{GAME_VARIABLE} to the copy, then use the build option.")
    mods = (game / TEST_PROFILE if test else game) / "mods"
    try:
        minecraft, loader, api = (properties[key] for key in ("minecraft_version", "loader_version", "fabric_api_version"))
    except KeyError as missing:
        raise Problem(f"gradle.properties is missing {missing}.")
    changes = []

    # Fabric Loader: the same version file and launcher profile that Fabric's own installer makes.
    # Other launchers, such as Prism, have no profile list and manage Fabric Loader themselves.
    version_id = f"fabric-loader-{loader}-{minecraft}"
    version_file = game / "versions" / version_id / f"{version_id}.json"
    launchers = launcher_files(game)
    outdated = [path for path in launchers
                if read_launcher(path)["profiles"].get(key, {}).get("lastVersionId") != version_id]
    version_data = None
    if launchers and not version_file.is_file():
        version_data = download(f"{FABRIC_META}/{minecraft}/{loader}/profile/json")
    if version_data or outdated:
        changes.append(f'Set up Fabric Loader {loader} for Minecraft {minecraft}, as "{name}" in the launcher')

    new, old = jar_changes(mods, mod_name, mod, api)
    replaced = {path.name for path in old} & set(new)
    changes += [f"Remove {path.name}" for path in old if path.name not in replaced]
    changes += [f"{'Replace' if name in replaced else 'Add'} {name}" for name in new]

    if not changes:
        print("Your game already has exactly this version. Nothing to do.")
    else:
        print("\nThis will change your game:")
        for change in changes:
            print(f"  - {change}")
        print("Your worlds and other mods are left alone. Close Minecraft and its launcher first.")
        if not yes and not input("Go ahead? (y/n) ").strip().lower().startswith("y"):
            print("Nothing was changed.")
            return False
        if new:
            mods.parent.mkdir(exist_ok=True)
            swap_jars(mods, new, old)
        if version_data:
            replace_file(version_file, version_data)
        for path in outdated:
            set_launcher_profile(path, version_id, key, name, launcher_path(mods.parent) if test else None)
        print("\nDone.")

    if launchers:
        print(f'To play, pick "{name}" next to the Play button in the Minecraft Launcher.')
    else:
        print(f"In your launcher, set this instance to Minecraft {minecraft} with Fabric Loader {loader}.")
    return True


# --- Setting up a new computer ---

def find_all_games():
    """Every game folder on this computer: the official launcher's first, then Prism's instances."""
    games = [game for game in launcher_places() if launcher_files(game)]
    for data in (".local/share", ".var/app/org.prismlauncher.PrismLauncher/data"):
        for config in sorted((Path.home() / data / "PrismLauncher/instances").glob("*/instance.cfg")):
            games += [path for path in (config.parent / "minecraft", config.parent / ".minecraft") if path.is_dir()][:1]
    return games


def pick_game():
    if os.environ.get(GAME_VARIABLE):
        return find_minecraft()
    games = find_all_games()
    while not games:
        print("\nMinecraft Java Edition isn't set up on this computer yet.\n"
              "  1. If you don't have the Minecraft Launcher, get it from https://www.minecraft.net/download\n"
              "  2. Open it, sign in, and press Play on Java Edition once.\n"
              "  3. Close the game and the launcher.\n")
        answer = input("Then press Enter to look again, or type the game folder's path (q to quit): ").strip()
        if answer.lower() == "q":
            raise Problem("Stopped. Run ./install again when Minecraft is set up.")
        if answer:
            game = Path(answer).expanduser().absolute()
            if game.is_dir():
                return game
            print(f"{game} isn't a folder.")
        games = find_all_games()
    if len(games) == 1:
        return games[0]
    print("\nWhich Minecraft should get the mod?")
    for number, game in enumerate(games, 1):
        print(f"  {number}  {game}")
    while True:
        answer = input("Choose: ").strip()
        if answer.isdecimal() and 1 <= int(answer) <= len(games):
            return games[int(answer) - 1]
        print("Type one of the numbers above, then press Enter.")


def save_game_folder(game):
    path = REPO / ".env"
    lines = path.read_text(encoding="utf-8").splitlines() if path.is_file() else []
    lines = [line for line in lines if not line.startswith(f"{GAME_VARIABLE}=")]
    lines.append(f"{GAME_VARIABLE}={shlex.quote(str(game))}")
    replace_file(path, ("\n".join(lines) + "\n").encode())


def install_jdk():
    machine = {"x86_64": "x64", "aarch64": "aarch64"}.get(platform.machine())
    if not machine:
        raise Problem(f"There is no automatic JDK setup for {platform.machine()}. Install JDK 25 yourself.")
    try:
        package = json.loads(download(JDK_URL + machine))[0]["binary"]["package"]
    except (ValueError, LookupError):
        raise Problem("Couldn't look up JDK 25. Run ./install again later.")
    print("Downloading JDK 25...", flush=True)
    data = download(package["link"])
    check_sha256("JDK 25", data, package["checksum"])
    JDKS.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=JDKS, prefix=".unpack-") as temp:
        with tarfile.open(fileobj=io.BytesIO(data)) as archive:
            archive.extractall(temp)
        javac = next(Path(temp).glob("*/bin/javac"), None)
        if not javac:
            raise Problem("The JDK 25 download wasn't what this script expected.")
        os.replace(javac.parent.parent, JDKS / "temurin-25")
    print(f"JDK 25 is in {JDKS / 'temurin-25'}. Your system's own Java is unchanged.")


def setup(yes):
    if not REPO:
        raise Problem("Setup needs the project folder. Clone the repository and run ./install from there.")
    print("Setting up Family World on this computer.")
    game = pick_game()
    print(f"\nMinecraft folder: {game}")
    save_game_folder(game)
    if not install(game, shared_version(), yes):
        print("Run ./update when you want to install the mod.")

    if "JAVA_HOME" not in os.environ and not build_environment():
        print("\nTo change the mod on this computer, you also need JDK 25. To just play, you don't.")
        if input("Download JDK 25 into your home folder? (y/n) ").strip().lower().startswith("y"):
            install_jdk()
    print("\nThis computer is set up. From now on, run ./update in this folder to get new versions.")


# --- Menu ---

def show_status(game):
    print(f"\nFamily World\n  Minecraft folder: {game}")
    release = None
    try:
        release = get_release()
        print(f"  Shared version:   {release['version']}")
    except Problem as problem:
        print(f"  Shared version:   {problem}")
    installed = find_jars(game, MOD_JAR)
    if not installed:
        print("  In your game:     not installed")
    for path in installed:
        note = ""
        if release:
            same = release["sha256"] == sha256(path.read_bytes())
            note = " (matches the shared version)" if same else " (different from the shared version)"
        print(f"  In your game:     {MOD_JAR.fullmatch(path.name)[1]}{note}")
    if len(installed) > 1:
        print("  More than one copy is installed. Updating fixes that.")
    print()


def choose():
    options = {"1": "latest", "q": "quit"}
    print("  1  Get the shared version (what everyone should play on)")
    if REPO:
        options["2"] = "build"
        options["3"] = "try"
        print("  2  Build and install my own changes (for testing)")
        print("  3  Try my own changes in a separate test game, with its own worlds")
    print("  q  Quit\n")
    while True:
        answer = input("Choose: ").strip().lower()
        if answer in options:
            return options[answer]
        print("Type one of the choices above, then press Enter.")


def main():
    parser = argparse.ArgumentParser(description="Update the Family World mod in your Minecraft.")
    parser.add_argument("action", nargs="?", choices=["latest", "build", "try", "status", "setup"], help="skip the menu")
    parser.add_argument("-y", "--yes", action="store_true", help="don't ask before changing files")
    args = parser.parse_args()

    if args.action == "setup":
        return setup(args.yes)
    game = find_minecraft()
    action = args.action
    if action in (None, "status"):
        show_status(game)
    action = action or choose()
    if action == "latest":
        install(game, shared_version(), args.yes)
    elif action == "build":
        install(game, own_build(), args.yes)
    elif action == "try":
        install(game, own_build(), args.yes, test=True)


if __name__ == "__main__":
    try:
        main()
    except (Problem, OSError) as problem:
        sys.exit(f"\n{problem}")
    except (KeyboardInterrupt, EOFError):
        sys.exit("\nStopped.")
