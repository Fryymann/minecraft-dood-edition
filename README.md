# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

## Super Saiyan

Press **G** to charge up and transform, and G again to power down. The key can be changed in Options > Controls.

The world's host can always transform. Everyone else needs `/saiyan grant <player>` from someone with cheats on, and `/saiyan revoke <player>` takes it away.

The damage, speed, jump and fall numbers are in `BOOSTS` in `src/main/java/familyworld/Saiyan.java`.

## Build and run

You need JDK 25.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runClientGameTest` runs the in-game test. Screenshots go to `build/run/clientGameTest/screenshots/`.

## Install

Every player needs the Fabric Loader for 26.4.1, with [Fabric API](https://modrinth.com/mod/fabric-api) and this mod's jar in their `mods` folder.
