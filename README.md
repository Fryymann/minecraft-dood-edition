# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

## Power forms

Press **G** to charge up and transform, and G again to power down.

Press **H** to design your own form: its name, hair style, hair size, hair, eye and aura colors, eye height, and lightning. If the eyes don't line up with your skin, use the eye height slider. Everyone starts as a Super Saiyan. Both keys can be changed in Options > Controls.

Save keeps your look in `config/familyworld/profiles/` in your Minecraft folder, one file per Minecraft account. It follows you into every world, and other players with the mod see it. Looks don't change strength or speed.

The world's host can always transform. Everyone else needs `/saiyan grant <player>` once per world from someone with cheats on, and `/saiyan revoke <player>` takes it away.

The damage, speed, jump and fall numbers are in `BOOSTS` in `src/main/java/familyworld/Saiyan.java`. The settings in a profile are in `PlayerProfile.java`, and the hair shapes are in `HairModel.java`.

## Build and run

You need JDK 25.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runClientGameTest` runs the in-game test. Screenshots go to `build/run/clientGameTest/screenshots/`.

## Install

Every player needs the Fabric Loader for 26.4.1, with [Fabric API](https://modrinth.com/mod/fabric-api) and this mod's jar in their `mods` folder.
