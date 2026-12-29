# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

## Super mode

Press **G** to charge up and transform, and G again to power down.

Press **H** to design your own super mode: its name, hair style, hair size, hair, eye and aura colors, eye height, and lightning. If the eyes don't line up with your skin, use the eye height slider. Everyone starts with the same look, called Super Mode. Both keys can be changed in Options > Controls.

Save keeps your look in `config/familyworld/profiles/` in your Minecraft folder, one file per Minecraft account. It follows you into every world, and other players with the mod see it. Looks don't change strength or speed.

The world's host can always transform. Everyone else needs `/supermode grant <player>` once per world from someone with cheats on, and `/supermode revoke <player>` takes it away.

The damage, speed, jump and fall numbers are in `BOOSTS` in `src/main/java/familyworld/SuperMode.java`. The settings in a profile are in `PlayerProfile.java`, and the hair shapes are in `HairModel.java`.

## Build and run

You need JDK 25. `./install` can download it into `~/.local/share/jdks/temurin-25`, and `./update` then builds with it. For the commands below, set `JAVA_HOME` to that folder.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runClientGameTest` runs the in-game test. Screenshots go to `build/run/clientGameTest/screenshots/`.

## Install or update

On a new computer, open the Minecraft Launcher, sign in, press Play on Java Edition once, and close it again. Then run this in a terminal:

```
git clone https://github.com/Fryymann/minecraft-dood-edition.git
cd minecraft-dood-edition
./install
```

It finds your Minecraft, installs the mod with the matching Fabric Loader and Fabric API, and offers to download the JDK if you want to change the mod too. You only run it once.

After that, whenever there is a new version, run this in the same folder:

```
./update
```

It gets the latest project code, shows which version you have, and asks before changing your game.

Both work on Linux, and in WSL, where they update the Windows game. `./install` also finds Prism Launcher instances, and saves the game folder you choose in `.env`. To change it later, edit `.env`, or run `./install` again after deleting it. `.env.example` lists the settings.

## Change the mod

**Keep it original.** Ideas can be inspired by shows, games, films and books, but the mod only contains our own generic versions of them. Don't use names, characters, logos, artwork, music or sounds that belong to someone else, in the game, the code, file names or release notes.

`./update` also has an option to build your own changes and put them in your game. It only gets new code when you are on `main`, so work on another branch is left alone.

To share a change with everyone:

1. Raise `version` in `gradle.properties`.
2. Merge the change to `main`. GitHub builds the mod and publishes that version within a few minutes.
3. Everyone runs `./update`. Do this before playing together, so all the computers match.

Changes merged without a new version number are not published. To change the Minecraft or Fabric versions, edit `gradle.properties`, and the updater follows it.

`python3 scripts/test_update_game.py` tests the updater.
