# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

## Super mode

Press **G** to charge up and transform, and G again to power down.

Press **H** to design your own super mode: its name, hair style, hair size, hair, eye and aura colors, eye height, and lightning. If the eyes don't line up with your skin, use the eye height slider. Everyone starts with the same look, called Super Mode. Both keys can be changed in Options > Controls.

Save keeps your look in `config/familyworld/profiles/` in your Minecraft folder, one file per Minecraft account. It follows you into every world, and other players with the mod see it. Looks don't change strength or speed.

The world's host can always transform. Everyone else needs `/supermode grant <player>` once per world from someone with cheats on, and `/supermode revoke <player>` takes it away.

The damage, speed, jump and fall numbers are in `BOOSTS` in `src/main/java/familyworld/SuperMode.java`. The settings in a profile are in `PlayerProfile.java`, and the hair shapes are in `HairModel.java`.

## Build and run

You need JDK 25. If your system's Java is older, unpack one into `~/.local/share/jdks/temurin-25` and `./update` will build with it. For the commands below, set `JAVA_HOME` to that folder.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runClientGameTest` runs the in-game test. Screenshots go to `build/run/clientGameTest/screenshots/`.

## Install or update

Do this once on each computer:

1. Open the Minecraft Launcher, sign in, and press Play on Java Edition once. Then close the game and the launcher.
2. Get the project: `git clone https://github.com/Fryymann/minecraft-dood-edition.git`

Then, now and whenever there is a new version, run this in the project folder:

```
./update
```

It gets the latest project code, shows which version you have, asks before changing your game, and installs the mod with the matching Fabric Loader and Fabric API. It works on Linux, and in WSL, where it updates the Windows game.

It finds the usual Minecraft folder by itself. If yours is somewhere else, or you use another launcher such as Prism, copy `.env.example` to `.env` and set `FAMILY_WORLD_MINECRAFT_DIR` there.

## Change the mod

**Keep it original.** Ideas can be inspired by shows, games, films and books, but the mod only contains our own generic versions of them. Don't use names, characters, logos, artwork, music or sounds that belong to someone else, in the game, the code, file names or release notes.

`./update` also has an option to build your own changes and put them in your game. It only gets new code when you are on `main`, so work on another branch is left alone.

To share a change with everyone:

1. Raise `version` in `gradle.properties`.
2. Merge the change to `main`. GitHub builds the mod and publishes that version within a few minutes.
3. Everyone runs `./update`. Do this before playing together, so all the computers match.

Changes merged without a new version number are not published. To change the Minecraft or Fabric versions, edit `gradle.properties`, and the updater follows it.

`python3 scripts/test_update_game.py` tests the updater.
