"""Runs update-game.py against a throwaway Minecraft folder and a fake GitHub release.

python3 scripts/test_update_game.py
Fabric files come from the real Fabric servers. Set FW_TEST_BUILD=1 to test the build option and the real JDK download too.
"""
import functools
import hashlib
import http.server
import io
import json
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import threading
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SCRIPT = REPO / "update-game.py"
PROPERTIES = dict(line.split("=", 1) for line in (REPO / "gradle.properties").read_text().splitlines()
                  if "=" in line and not line.startswith("#"))
FABRIC_API = f"fabric-api-{PROPERTIES['fabric_api_version']}.jar"


class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


class UpdateGameTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name) / "ho me"
        self.web = Path(temp.name) / "web"
        self.game = self.home / ".minecraft"
        self.mods = self.game / "mods"
        self.web.mkdir()
        self.home.mkdir()
        server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(QuietHandler, directory=self.web))
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        self.url = f"http://127.0.0.1:{server.server_port}"

    def open_launcher(self, name="launcher_profiles.json"):
        self.game.mkdir(exist_ok=True)
        (self.game / name).write_text(json.dumps({
            "profiles": {"abc": {"name": "Kidé", "lastVersionId": "latest-release"}},
            "settings": {"keepLauncherOpen": True}, "version": 3}))

    def publish(self, version, content):
        name = f"family-world-{version}.jar"
        (self.web / name).write_bytes(content)
        (self.web / "gradle.properties").write_bytes((REPO / "gradle.properties").read_bytes())
        (self.web / "latest.json").write_text(json.dumps({"tag_name": f"v{version}", "assets": [
            {"name": "gradle.properties", "browser_download_url": f"{self.url}/gradle.properties"},
            {"name": name, "browser_download_url": f"{self.url}/{name}",
             "digest": "sha256:" + hashlib.sha256(content).hexdigest()}]}))

    def run_script(self, *args, keys="", command=None, **env):
        base = {key: value for key, value in os.environ.items() if key not in ("FAMILY_WORLD_MINECRAFT_DIR", "WSL_DISTRO_NAME", "JAVA_HOME")}
        env = {**base, "FAMILY_WORLD_RELEASE_URL": f"{self.url}/latest.json", "HOME": str(self.home),
               "no_proxy": "127.0.0.1", **env}
        result = subprocess.run(command or [sys.executable, SCRIPT, *args], input=keys, env=env,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, encoding="utf-8")
        return result.returncode, result.stdout

    def names(self):
        return sorted(path.name for path in self.mods.iterdir()) if self.mods.exists() else []

    def test_minecraft_never_opened(self):
        code, out = self.run_script("latest", "-y")
        self.assertEqual(code, 1)
        self.assertIn("isn't set up", out)

    def test_nothing_published(self):
        self.open_launcher()
        code, out = self.run_script("latest", "-y")
        self.assertEqual(code, 1)
        self.assertIn("No shared version", out)

    def test_menu_install(self):
        self.open_launcher()
        self.publish("0.1.0", b"one")
        for keys in ("1\nn\n", "1\n", "q\n", ""):
            self.run_script(keys=keys)
            self.assertEqual(self.names(), [])
        code, out = self.run_script(keys="what\n1\ny\n")
        self.assertEqual(code, 0, out)
        self.assertEqual(self.names(), [FABRIC_API, "family-world-0.1.0.jar"])

        launcher = json.loads((self.game / "launcher_profiles.json").read_text(encoding="utf-8"))
        version = launcher["profiles"]["family-world"]["lastVersionId"]
        details = json.loads((self.game / "versions" / version / f"{version}.json").read_text())
        self.assertEqual((details["id"], details["inheritsFrom"]), (version, PROPERTIES["minecraft_version"]))
        self.assertEqual(launcher["profiles"]["abc"]["name"], "Kidé")
        self.assertTrue(launcher["settings"]["keepLauncherOpen"])
        self.assertIn("Nothing to do", self.run_script("latest", "-y")[1])

    def test_update_keeps_other_mods(self):
        self.open_launcher("launcher_profiles_microsoft_store.json")
        self.mods.mkdir()
        for name in ("family-world-0.1.0.jar", "family-world-0.0.9.jar", "fabric-api-0.1.0+1.0.jar", "other-mod.jar"):
            (self.mods / name).write_bytes(b"old")
        self.publish("0.2.0", b"two")
        self.assertIn("different from the shared", self.run_script("status")[1])
        self.run_script("latest", "-y")
        self.assertEqual(self.names(), [FABRIC_API, "family-world-0.2.0.jar", "other-mod.jar"])
        self.assertIn("matches the shared", self.run_script("status")[1])

        # Someone's own build with the same number is replaced by the shared one.
        (self.mods / "family-world-0.2.0.jar").write_bytes(b"my build")
        self.assertIn("Replace family-world-0.2.0.jar", self.run_script("latest", "-y")[1])
        self.assertEqual((self.mods / "family-world-0.2.0.jar").read_bytes(), b"two")

    def test_failures_keep_old_files(self):
        self.open_launcher()
        self.publish("0.1.0", b"one")
        self.run_script("latest", "-y")
        before = self.names()
        self.publish("0.2.0", b"two")

        # Windows refuses to rename a jar that a running game holds open.
        locked = ("import os, runpy, sys; real = os.replace\n"
                  "def replace(a, b):\n"
                  "    if str(a).endswith('family-world-0.2.0.jar.new'): raise PermissionError('in use')\n"
                  "    real(a, b)\n"
                  "os.replace = replace; sys.argv = sys.argv[1:]; runpy.run_path(sys.argv[0], run_name='__main__')")
        code, out = self.run_script(command=[sys.executable, "-c", locked, SCRIPT, "latest", "-y"])
        self.assertEqual(code, 1)
        self.assertIn("Close Minecraft", out)
        self.assertEqual(self.names(), before)

        (self.web / "family-world-0.2.0.jar").write_bytes(b"damaged")
        code, out = self.run_script("latest", "-y")
        self.assertIn("didn't download correctly", out)
        self.assertEqual(self.names(), before)

    def test_folder_from_variable(self):
        instance = self.home / "prism/mine craft"
        instance.mkdir(parents=True)
        self.publish("0.1.0", b"one")
        out = self.run_script("latest", "-y", FAMILY_WORLD_MINECRAFT_DIR=str(instance))[1]
        self.assertIn("set this instance to Minecraft", out)
        self.assertTrue((instance / "mods/family-world-0.1.0.jar").exists())
        code, out = self.run_script("latest", "-y", FAMILY_WORLD_MINECRAFT_DIR="/nowhere")
        self.assertEqual(code, 1)
        self.assertIn("isn't a folder", out)

    def test_update_command(self):
        def git(where, *args):
            subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@example.com", "-C", where, *args],
                           check=True, capture_output=True)

        origin, clone = self.home / "origin", self.home / "my clone"
        origin.mkdir()
        for name in ("update", "update-game.py", "gradlew", "gradle.properties"):
            shutil.copy(REPO / name, origin / name)
        git(origin, "init", "-b", "main")
        git(origin, "add", "-A")
        git(origin, "commit", "-m", "one")
        git(self.home, "clone", origin, clone)
        with (origin / "update-game.py").open("a") as script:
            script.write("print('newest script')\n")
        git(origin, "commit", "-am", "two")

        instance = self.home / "an instance"
        instance.mkdir()
        (clone / ".env").write_text('FAMILY_WORLD_MINECRAFT_DIR="$HOME/an instance"\n')
        self.publish("0.1.0", b"one")
        code, out = self.run_script(command=[clone / "update"], keys="1\ny\n")
        self.assertEqual(code, 0, out)
        self.assertIn("newest script", out)
        self.assertIn("Build and install", out)
        self.assertTrue((instance / "mods/family-world-0.1.0.jar").exists())

        # Work on another branch is never touched, and being offline doesn't stop the update.
        git(clone, "switch", "-c", "idea")
        self.assertIn("on branch idea", self.run_script(command=[clone / "update", "status"])[1])
        git(clone, "switch", "main")
        origin.rename(self.home / "gone")
        code, out = self.run_script(command=[clone / "update", "status"])
        self.assertEqual(code, 0, out)
        self.assertIn("uses the copy you have", out)
        self.assertIn("matches the shared", out)

    def copy_project(self):
        project = self.home / "the project"
        project.mkdir()
        for name in ("install", "update", "update-game.py", "gradlew", "gradle.properties"):
            shutil.copy(REPO / name, project / name)
        subprocess.run(["git", "init", "-qb", "test", project], check=True)
        return project

    def test_install_new_computer(self):
        project = self.copy_project()
        self.publish("0.1.0", b"one")
        code, out = self.run_script(command=[project / "install"], keys="\nq\n")
        self.assertEqual(code, 1)
        self.assertEqual(out.count("isn't set up on this computer"), 2)

        self.open_launcher()
        code, out = self.run_script(command=[project / "install"], keys="y\nn\n")
        self.assertEqual(code, 0, out)
        self.assertEqual(self.names(), [FABRIC_API, "family-world-0.1.0.jar"])
        out = self.run_script(command=[project / "update", "status"])[1]
        self.assertIn("matches the shared", out)
        self.assertEqual(self.run_script(command=[project / "install"], keys="n\n")[0], 0)
        self.assertEqual((project / ".env").read_text().count("FAMILY_WORLD_MINECRAFT_DIR"), 1)

    def test_install_picks_prism_instance_and_jdk(self):
        project = self.copy_project()
        (project / ".env").write_text("OTHER=kept\n")
        self.publish("0.1.0", b"one")
        self.open_launcher()
        instance = self.home / ".local/share/PrismLauncher/instances/Kid's $World"
        (instance / "minecraft").mkdir(parents=True)
        (instance / "instance.cfg").touch()

        jdk = io.BytesIO()
        with tarfile.open(fileobj=jdk, mode="w:gz") as archive:
            archive.addfile(tarfile.TarInfo("jdk-25.0.9+1/bin/javac"))
        (self.web / "jdk.tar.gz").write_bytes(jdk.getvalue())
        for machine in ("x64", "aarch64"):
            (self.web / f"jdk-{machine}").write_text(json.dumps([{"binary": {"package": {
                "link": f"{self.url}/jdk.tar.gz", "checksum": hashlib.sha256(jdk.getvalue()).hexdigest()}}}]))

        code, out = self.run_script(command=[project / "install"], keys="9\n2\ny\ny\n",
                                    FAMILY_WORLD_JDK_URL=f"{self.url}/jdk-")
        self.assertEqual(code, 0, out)
        self.assertTrue((instance / "minecraft/mods/family-world-0.1.0.jar").exists())
        self.assertEqual(self.names(), [])
        self.assertEqual([path.name for path in (self.home / ".local/share/jdks").iterdir()], ["temurin-25"])
        self.assertIn("OTHER=kept", (project / ".env").read_text())
        out = self.run_script(command=[project / "update", "status"])[1]
        self.assertIn("matches the shared", out)

    @unittest.skipUnless(os.environ.get("FW_TEST_BUILD"), "set FW_TEST_BUILD=1 to run")
    def test_real_jdk(self):
        project = self.copy_project()
        self.publish("0.1.0", b"one")
        self.open_launcher()
        code, out = self.run_script(command=[project / "install"], keys="y\ny\n")
        self.assertEqual(code, 0, out)
        version = subprocess.run([self.home / ".local/share/jdks/temurin-25/bin/javac", "-version"],
                                 capture_output=True, text=True)
        self.assertIn("javac 25", version.stdout + version.stderr)

    def test_wsl_uses_the_windows_folder(self):
        self.open_launcher()
        self.publish("0.1.0", b"one")
        tools = self.home / "bin"
        tools.mkdir()
        (tools / "powershell.exe").write_text("#!/bin/sh\nprintf 'C:\\\\Users\\\\Kid\\\\AppData\\\\Roaming\\r\\n'\n")
        (tools / "wslpath").write_text('#!/bin/sh\n[ "$2" = \'C:\\Users\\Kid\\AppData\\Roaming\' ] && echo "$HOME"\n')
        for tool in tools.iterdir():
            tool.chmod(0o755)
        wrapper = f"import subprocess, runpy, sys; real = subprocess.run\n" \
                  "subprocess.run = lambda *a, **k: real(*a, **{**k, 'cwd': None})\n" \
                  "sys.argv = sys.argv[1:]; runpy.run_path(sys.argv[0], run_name='__main__')"
        code, out = self.run_script(command=[sys.executable, "-c", wrapper, SCRIPT, "latest", "-y"],
                                    WSL_DISTRO_NAME="Ubuntu", PATH=f"{tools}:{os.environ['PATH']}")
        self.assertEqual(code, 0, out)
        self.assertIn("family-world-0.1.0.jar", self.names())

    def test_one_line_install(self):
        self.open_launcher()
        self.publish("0.1.0", b"one")
        code, out = self.run_script(command=["bash", "-c", f"python3 <(cat '{SCRIPT}')"], keys="1\ny\n")
        self.assertEqual(code, 0, out)
        self.assertNotIn("Build and install", out)
        self.assertIn("family-world-0.1.0.jar", self.names())

    @unittest.skipUnless(os.environ.get("FW_TEST_BUILD"), "set FW_TEST_BUILD=1 to run")
    def test_own_build(self):
        self.open_launcher()
        gradle_home = os.environ.get("GRADLE_USER_HOME") or str(Path.home() / ".gradle")
        java = {"JAVA_HOME": os.environ["JAVA_HOME"]} if "JAVA_HOME" in os.environ else {}
        code, out = self.run_script("build", "-y", GRADLE_USER_HOME=gradle_home, **java)
        self.assertEqual(code, 0, out)
        self.assertEqual(self.names(), [FABRIC_API, f"family-world-{PROPERTIES['version']}.jar"])
        self.assertGreater((self.mods / f"family-world-{PROPERTIES['version']}.jar").stat().st_size, 1000)

        # The test game gets the build without touching the real one.
        for path in self.mods.iterdir():
            path.write_bytes(b"real game")
        code, out = self.run_script("try", "-y", GRADLE_USER_HOME=gradle_home, **java)
        self.assertEqual(code, 0, out)
        self.assertTrue(all(path.read_bytes() == b"real game" for path in self.mods.iterdir()))
        test_game = self.game / "family-world-test"
        self.assertGreater((test_game / "mods" / f"family-world-{PROPERTIES['version']}.jar").stat().st_size, 1000)
        self.assertTrue((test_game / "mods" / FABRIC_API).exists())
        profiles = json.loads((self.game / "launcher_profiles.json").read_text(encoding="utf-8"))["profiles"]
        self.assertEqual(profiles["family-world-test"]["gameDir"], str(test_game))
        self.assertNotIn("gameDir", profiles["family-world"])
        self.assertIn("Nothing to do", self.run_script("try", "-y", GRADLE_USER_HOME=gradle_home, **java)[1])


if __name__ == "__main__":
    unittest.main()
