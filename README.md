# Family World

Our own Minecraft Java Edition mod. It uses Fabric on Minecraft 26.4.1.

Press **K** to open the menu. It has a tab for each part of the mod: **Skills** and **My Look**. Press K again, or Escape, to close it. The keys can be changed in Options > Controls.

To add a tab, extend `MenuScreen` and add it to the list in `MenuScreen.open`. Give something its own key only if players use it in the middle of the action, like transforming.

## Super mode

Press **G** to charge up and transform, and G again to power down.

Press **K** and pick the **My Look** tab to design your own super mode: its name, hair style, hair size, hair, eye and aura colors, eye height, and lightning. Hair can be wild (Spiky, Flame, Long, Short, Mohawk) or calm (Crew cut, Side part, Swept back, Curtains, Ponytail). **My own, dyed** keeps the hair on your skin and only changes its color, and **My own** leaves it alone. If the eyes don't line up with your skin, use the eye height slider. Everyone starts with the same look, called Super Mode.

Save keeps your look in `config/familyworld/profiles/` in your Minecraft folder, one file per Minecraft account. It follows you into every world, and other players with the mod see it. Looks don't change strength or speed. Ranks do, and each rank also adds a little to how super mode looks.

Super mode uses energy, and gets stronger as you level it up. See [Skills](#skills).

The world's host can always transform. Everyone else needs `/supermode grant <player>` once per world from someone with cheats on, and `/supermode revoke <player>` takes it away.

The settings in a profile are in `PlayerProfile.java`, and the hair shapes are in `HairModel.java`. `SkinHair.java` finds the hair on a skin by its color.

## Skills

Press **K** to see your skills, on the first tab of the menu. The more you do something, the better you get at it. Every skill has 5 ranks with 10 levels each. At level 10, bring a rare crystal and press **Rank up!** to start the next rank.

| Skill | How it levels up | What it does |
|---|---|---|
| Super Mode | Being transformed while you move, dig or fight. Standing still doesn't count. | More damage, speed and jump, and hits hurt less. Higher levels use less energy. |
| Wayfaring | Going to places you have never been. New biomes count the most. | After walking 100 blocks you move faster and get hungry slower, until you rest for 10 seconds. |

| Crystal | Takes a skill to | Where it grows |
|---|---|---|
| Sun Crystal | Rank 2 | Deserts, savannas and badlands |
| Frost Crystal | Rank 3 | Frozen peaks, jagged peaks and ice spikes |

Crystals glow and sparkle, and only grow in land nobody has visited yet. In a world you already play in, travel past the parts you know.

**Energy** is the bar above your food. Super mode drains it, and drops when it runs out. It refills by itself while you are in your normal form. You need to be past the mark on the bar to transform. Wayfaring and normal play never use energy.

Ranks 4 and 5 can only be given by someone with cheats on:

- `/skills rank <player> super_mode 4` sets a rank. Add a number from 1 to 10 at the end to set the level too.
- `/skills show <player>` shows someone's skills.

### Change the balance

| What | Where |
|---|---|
| Super mode's strength and energy use at each rank | `POWERS` in `SuperModeSkill.java` |
| How long each rank takes | The numbers in the constructors of `SuperModeSkill.java` and `Wayfaring.java` |
| Wayfaring's bonuses and points | The top of `Wayfaring.java` |
| How fast energy refills | `REFILL_PER_SECOND` in `Energy.java` |
| How rare crystals are | `chance` in `src/main/resources/data/familyworld/worldgen/placed_feature/`, where a bigger number is rarer |
| Where crystals grow | `RareFinds.java` |

To add a skill, extend `Skill`, add it to `Skills.ALL`, and add its texts to `en_us.json`. The skills screen, saving, ranking up and commands then work for it.

## The wagon and its camp

A large covered wagon with two oxen that rolls along the path you walk, and turns into a camp wherever you stop. There is only one in the world.

**The first wagon** comes from a command for now. In a world without cheats, whoever hosts it opens Options > World Options, turns on Allow Cheats, and types `/wagon create`. Cheats can be turned off again after that. Everything else about the wagon works without them.

Right-click the wagon to open its menu, which also says what the wagon is waiting for:

| In the menu | What happens |
|---|---|
| Storage | Opens the storage everyone shares. The fuller it is, the slower the wagon rolls, most of all uphill |
| Add to raft | Sets aside 16 logs and 4 string for the next deep water, from what you carry and then from the storage. Works anywhere and at any time |
| Rest the oxen | Stops the wagon where it is, without a camp. Any player can do this, and moving on takes a vote |
| Set up camp | Turns the wagon into a camp |
| Ask to move on, or to lead the wagon | Starts a vote. When more than half of the players within 48 blocks say yes within 60 seconds, the camp is packed up and the wagon follows the one who asked. Leaving camp always takes at least two players |

**The camp** has a campfire, up to four bedrolls, and a barrel where each player finds their own 9 slots. It needs some flat, dry ground, and uneven ground may leave room for fewer bedrolls.

- Monsters can't come within 16 blocks, and can't hurt you there. Outside camp and on the road, they can.
- Nobody can break the camp's blocks. They disappear when you pack up.
- Bedrolls and beds skip the night, but when you die you come back at the wagon, wherever it is. In a world without a wagon, beds work as usual.

**On the road**, the wagon is picky about where it goes:

- **Trees and other solid blocks** stop it. The ones to clear light up in orange. It rolls over anything one block high, and through leaves.
- **Deep water** needs a raft: add 16 logs and 4 string in the wagon's menu, then lead it into the water. A raft lasts for one crossing.
- **Walkways over water** don't count, unless they are a real bridge: 3 blocks wide, of planks, logs, slabs, stairs or bricks.
- **Cliffs and ladders** stop it. It climbs up to 2 blocks at a time and drops up to 3. Come back to it and find another way.

| Command (needs cheats) | What it does |
|---|---|
| `/wagon create` | Puts the wagon in front of you, and makes you its leader. If there already is one, it moves here with everything in it |
| `/wagon solo true` | Lets one player move the wagon without a vote, for testing. `false` turns it off again |
| `/wagon remove` | Takes the wagon and its camp away. What was in it is kept for the next one |

The numbers for all of this are at the top of `Wagon.java`, `Trail.java`, `Camp.java` and `WagonData.java`.

What is in the wagon is saved in `data/familyworld/wagon.dat` in the world folder. The save before it is kept next to it as `wagon.dat_old`. If the game crashes while saving and damages the first file, the next start brings the older one back by itself.

## The way along the trail

In the journey's world (seed 159), the game shows the way to the town:

- **The arrow** in the top left corner follows the trail, so it also leads around water and forest. It is green while you are on the trail and orange when you are more than 16 blocks away from it. Then it points back to the trail, a little further ahead. Below it is how far the next stop is.
- **A yellow beam of light** stands at each of the four stops and at the town. Like the land, it only shows within your render distance.

The arrow goes away when you reach the town. F1 hides it with the rest of the screen. Other worlds don't show any of this. The trail is in `trails/159.txt`, and the distances are at the top of `TrailGuide.java`.

## Build and run

You need JDK 25. `./install` can download it into `~/.local/share/jdks/temurin-25`, and `./update` then builds with it. For the commands below, set `JAVA_HOME` to that folder.

- `./gradlew build` makes the mod file in `build/libs/`.
- `./gradlew runClient` starts Minecraft with the mod loaded.
- `./gradlew runGameTest` runs the quick server tests. They are also part of every build.
- `./gradlew runClientGameTest` runs the in-game tests. Screenshots go to `build/run/clientGameTest/screenshots/`.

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

## The shared server

`./server` runs a server that is always on, so people can play together from different houses without anyone hosting. It needs a Linux computer with systemd, and about 4 GB of free memory.

On the computer that will run it:

```
git clone https://github.com/Fryymann/minecraft-dood-edition.git
cd minecraft-dood-edition
./server setup
```

It asks who can join, then installs the shared version of the mod and starts the server. From then on it starts with the computer. The world, player list and backups are in `~/family-world-server`, not in this project, because the project is public. `.env.example` shows how to change that folder and the memory.

| Command | What it does |
|---|---|
| `./server status` | Shows whether it is running, and who is playing |
| `./server allow <player>` | Lets a player join. `remove` takes it back |
| `./server run <command>` | Runs a game command, such as `./server run supermode grant <player>` |
| `./server update` | Backs up the world and gets the shared version of the mod. Run `git pull` first. Everyone else runs `./update` |
| `./server backup` | Backs up the world now. This also happens every night, and the last 7 are kept |
| `./server stop`, `./server start` | Stops or starts it |

Nobody is the host on a server, so everyone needs `/supermode grant` once, admins too.

**To restore a backup**, stop the server, rename its `world` folder, and unpack the backup in its place with `tar -xzf backups/<file>` from the server folder.

**Playing from another house:** don't open a port on your router. Install [Tailscale](https://tailscale.com/download) on the server computer, [share that computer](https://tailscale.com/docs/features/sharing) with the player, and have them join its Tailscale address in Minecraft.

## Change the mod

**Keep it original.** Ideas can be inspired by shows, games, films and books, but the mod only contains our own generic versions of them. Don't use names, characters, logos, artwork, music or sounds that belong to someone else, in the game, the code, file names or release notes.

`./update` also has an option to build your own changes and put them in your game. `./update try` puts them in a separate game instead, called **Family World Test** in the launcher, with its own worlds and settings. It only gets new code when you are on `main`, so work on another branch is left alone.

To share a change with everyone:

1. Raise `version` in `gradle.properties`.
2. Merge the change to `main`. GitHub builds the mod and publishes that version within a few minutes.
3. Everyone runs `./update`. Do this before playing together, so all the computers match.

Players can only join a server that has the same first two version numbers, so 0.9.0 and 0.9.1 can play together but 0.9 and 0.10 can't. The game tells them when theirs is different. Raise the middle number when a change needs a new version on both sides, and update the server right after publishing it.

Changes merged without a new version number are not published. To change the Minecraft or Fabric versions, edit `gradle.properties`, and the updater follows it.

`python3 scripts/test_update_game.py` tests the updater.
