# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

## Super Saiyan

Press **G** to charge up and transform, and G again to power down. The key can be changed in Options > Controls.

The world's host can always transform. Everyone else needs `/saiyan grant <player>` from someone with cheats on, and `/saiyan revoke <player>` takes it away.

The damage, speed, jump and fall numbers are in `BOOSTS` in `src/main/java/familyworld/Saiyan.java`.

## Build and run

You need JDK 25. If your system's Java is older, unpack one into `~/.local/share/jdks/temurin-25` and `./update-game.py` will build with it. For the commands below, set `JAVA_HOME` to that folder.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runClientGameTest` runs the in-game test. Screenshots go to `build/run/clientGameTest/screenshots/`.

## Install or update

First open the Minecraft Launcher, sign in, and press Play on Java Edition once. Then close the game and the launcher, and run this in a terminal:

```
python3 <(curl -fsSL https://raw.githubusercontent.com/Fryymann/minecraft-dood-edition/main/update-game.py)
```

It shows which version you have, asks before changing anything, and installs the mod with the matching Fabric Loader and Fabric API. Run it again whenever there is a new version. It works on Linux, and in WSL, where it updates the Windows game.

If you use another launcher, such as Prism, add `--minecraft-dir` and the instance's `minecraft` folder to the end the first time. The script remembers it.

## Change the mod

From a clone of this repository, run `./update-game.py`. It has the same menu, plus an option to build your own changes and put them in your game.

To share a change with everyone:

1. Raise `version` in `gradle.properties`.
2. Merge the change to `main`. GitHub builds the mod and publishes that version within a few minutes.
3. Everyone runs the updater. Do this before playing together, so all the computers match.

Changes merged without a new version number are not published. To change the Minecraft or Fabric versions, edit `gradle.properties`, and the updater follows it.

`python3 scripts/test_update_game.py` tests the updater.
