package familyworld.test;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.client.WagonScreen;
import familyworld.wagon.Camp;
import familyworld.wagon.Wagon;
import familyworld.wagon.Wagons;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Sets up camp, spends a dangerous night in it, dies far away, and packs up with a full wagon. */
public class CampClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			run(world, "gamemode survival @a");
			run(world, "gamerule spawn_mobs false");
			run(world, "gamerule immediate_respawn true");
			run(world, "gamerule advance_time true");
			run(world, "time set 6000");
			run(world, "tp @a 0.5 -60 0.5 0 0");
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			run(world, "execute as @a at @s run wagon create");
			context.waitTicks(10);

			setUp(context, world);
			storage(context, world);
			night(context, world);
			respawn(context, world);
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksDownload();
			context.waitTicks(20);
			check(camp(world).size() == 10, "the camp is gone after reopening the world");
			packUp(context, world);
			newWagon(context, world);
		}
	}

	private static void setUp(ClientGameTestContext context, TestSingleplayerContext world) {
		// The way a player does it: right-click the wagon and press the button.
		run(world, "tp @a 0.5 -60 4.5 facing 0.5 -58.5 7.5");
		context.waitTicks(5);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitForScreen(WagonScreen.class);
		context.clickScreenButton("screen.familyworld.wagon.camp");
		context.waitTicks(5);
		List<BlockPos> camp = camp(world);
		check(camp.size() == 10, "blocks in the camp, instead of a campfire, a barrel and four bedrolls: " + camp.size());
		run(world, "tp @a ~13 -52 ~-5 facing entity @e[type=familyworld:wagon,limit=1]");
		run(world, "gamemode spectator @a");
		context.waitTicks(10);
		context.takeScreenshot("camp-1-day");
		run(world, "gamemode survival @a");
		run(world, "tp @a " + beside(world));

		// Nobody can break it, or lead the wagon away from it.
		for (BlockPos pos : camp) {
			boolean broken = onServer(world, player -> player.gameMode.destroyBlock(pos));
			check(!broken, "a player broke the camp at " + pos);
		}
		check(camp(world).size() == 10, "the camp lost a block");
	}

	private static void storage(ClientGameTestContext context, TestSingleplayerContext world) {
		onServer(world, player -> {
			find(player.level()).act(player, Wagon.Action.STORAGE);
			for (int slot = 0; slot < 54; slot++) player.containerMenu.getSlot(slot).set(new ItemStack(Items.COBBLESTONE, slot < 27 ? 64 : 32));
			return null;
		});
		context.waitTicks(5);
		context.takeScreenshot("camp-2-shared");
		onServer(world, player -> {
			player.closeContainer();
			use(player, blocks(player.level(), Blocks.BARREL).getFirst());
			check(player.containerMenu.slots.size() == 9 + 36, "slots in the player's own barrel: " + player.containerMenu.slots.size());
			check(player.containerMenu.getSlot(0).getItem().isEmpty(), "the barrel isn't empty");
			player.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND, 3));
			player.closeContainer();
			return null;
		});
	}

	private static void night(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "difficulty hard");
		run(world, "time set 18000");
		context.waitTicks(5);
		run(world, "execute at @e[type=familyworld:wagon] run summon zombie ~5 ~ ~5");
		run(world, "execute at @e[type=familyworld:wagon] run summon creeper ~-6 ~ ~2");
		// These have a name, so they are pushed out instead, and the others try to walk in.
		run(world, "execute at @e[type=familyworld:wagon] run summon zombie ~-10 ~ ~ {CustomName:\"Bob\",PersistenceRequired:1b}");
		for (int side = -20; side <= 20; side += 40) {
			run(world, "execute at @e[type=familyworld:wagon] run summon zombie ~" + side + " ~ ~");
			run(world, "execute at @e[type=familyworld:wagon] run summon skeleton ~ ~ ~" + side);
			run(world, "execute at @e[type=familyworld:wagon] run summon spider ~" + side + " ~ ~8");
		}
		for (int i = 0; i < 40; i++) {
			context.waitTicks(10);
			if (i < 6) continue;
			String inside = onServer(world, player -> {
				Vec3 wagon = find(player.level()).position();
				for (var mob : player.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, new AABB(wagon, wagon).inflate(30))) {
					double distance = mob.position().subtract(wagon).horizontalDistance();
					if (distance < 14.5) return mob + " is " + distance + " from the wagon";
					if (mob.getTarget() != null) return mob + " is after the player";
				}
				return null;
			});
			check(inside == null, inside);
		}
		int left = onServer(world, player -> player.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player.getBoundingBox().inflate(60)).size());
		check(left == 7, "monsters left outside: " + left);
		float health = onServer(world, ServerPlayer::getHealth);
		check(health == 20, "the player was hurt in camp: " + health);
		context.takeScreenshot("camp-3-night");

		// Safe in camp, and not one step outside.
		onServer(world, player -> {
			Zombie zombie = new Zombie(EntityTypes.ZOMBIE, player.level());
			check(!player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), 2), "a zombie hurt the player in camp");
			player.teleportTo(player.getX(), player.getY(), player.getZ() + 40);
			check(player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), 2), "a zombie can't hurt the player outside");
			player.heal(20);
			return null;
		});
		run(world, "kill @e[type=!player,type=!familyworld:wagon]");
		run(world, "tp @a " + beside(world));
		context.waitTicks(30);
		run(world, "kill @e[type=item]");

		BlockPos bed = onServer(world, player -> blocks(player.level(), Camp.BEDROLL).getFirst());
		run(world, "tp @a " + bed.getX() + ".5 -59 " + bed.getZ() + ".5");
		context.waitTicks(3);
		onServer(world, player -> {
			use(player, bed);
			check(player.isSleeping(), "the player can't sleep in the bedroll");
			return null;
		});
		context.waitTicks(20);
		context.takeScreenshot("camp-4-asleep");
		world.getServer().waitFor(server -> !server.getPlayerList().getPlayers().getFirst().isSleeping(), 300);
		check(world.getServer().computeOnServer(server -> server.overworld().isBrightOutside()), "sleeping didn't skip the night");
		check(camp(world).size() == 10, "the bedroll didn't last the night");
	}

	private static void respawn(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "setworldspawn 0 -60 -300");
		run(world, "tp @a 500 -60 500");
		context.waitTicks(40);
		run(world, "kill @a");
		context.waitTicks(40);
		world.getConnection().waitForChunksDownload();
		Vec3 player = onServer(world, ServerPlayer::position);
		check(player.distanceTo(wagon(world)) < 8, "the player came back at " + player + ", and the wagon is at " + wagon(world));
		check(onServer(world, Camp::protects), "the player didn't come back in camp");
		context.takeScreenshot("camp-5-respawned");
	}

	private static void packUp(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "tp @a " + beside(world));
		context.waitTicks(5);
		// One player alone can't, however often they try.
		act(world, Wagon.Action.MOVE);
		act(world, Wagon.Action.MOVE);
		check(camp(world).size() == 10, "one player packed up the camp alone");
		onServer(world, player -> find(player.level()).interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO));
		context.waitForScreen(WagonScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("camp-6-vote");
		context.clickScreenButton("screen.familyworld.wagon.call_off");
		context.waitTicks(10);
		check(onServer(world, player -> find(player.level()).view().vote().isEmpty()), "the vote wasn't called off");
		// Two players voting is in ServerTest.
		run(world, "wagon solo true");
		context.clickScreenButton("screen.familyworld.wagon.move");
		context.waitTicks(10);
		context.setScreen(() -> null);
		check(camp(world).isEmpty(), "the camp is still there after the vote: " + camp(world));
		int dropped = onServer(world, player -> player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(30)).size());
		check(dropped == 0, "packing up dropped items: " + dropped);
		double full = topSpeed(context, world);

		// Setting up again, alone this time.
		act(world, Wagon.Action.CAMP);
		check(camp(world).size() == 10, "the second camp is not complete");
		onServer(world, player -> {
			find(player.level()).act(player, Wagon.Action.STORAGE);
			check(player.containerMenu.getSlot(0).getItem().getCount() == 64, "the shared storage was not saved");
			for (int slot = 0; slot < 54; slot++) player.containerMenu.getSlot(slot).set(ItemStack.EMPTY);
			player.containerMenu.getSlot(0).set(new ItemStack(Items.EMERALD));
			player.closeContainer();
			use(player, blocks(player.level(), Blocks.BARREL).getFirst());
			check(player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND), "the player's own things were not saved");
			player.closeContainer();
			return null;
		});
		act(world, Wagon.Action.MOVE);
		check(camp(world).isEmpty(), "solo mode doesn't let one player pack up");
		double empty = topSpeed(context, world);
		check(full < empty * 0.8 && full > empty * 0.6, "blocks per tick when 75% full: " + full + ", and empty: " + empty);
	}

	/** A new wagon far away takes over everything, and the old one and its camp are gone. */
	private static void newWagon(ClientGameTestContext context, TestSingleplayerContext world) {
		act(world, Wagon.Action.CAMP);
		check(camp(world).size() == 10, "the third camp is not complete");
		List<BlockPos> old = camp(world);
		run(world, "tp @a 400 -60 0 0 0");
		context.waitTicks(60);
		run(world, "execute as @a at @s run wagon create");
		context.waitTicks(5);
		onServer(world, player -> {
			for (BlockPos pos : old) check(player.level().getBlockState(pos).isAir(), "the old camp is still there");
			find(player.level()).act(player, Wagon.Action.STORAGE);
			check(player.containerMenu.getSlot(0).getItem().is(Items.EMERALD), "the new wagon is empty");
			player.closeContainer();
			return null;
		});
		run(world, "tp @a 0 -60 40");
		context.waitTicks(60);
		int wagons = world.getServer().computeOnServer(server -> server.overworld().getEntities(Wagons.WAGON, wagon -> wagon.getX() < 200).size());
		check(wagons == 0, "the old wagon is still there");
	}

	/** Walks ahead of the wagon and returns its best speed. */
	private static double topSpeed(ClientGameTestContext context, TestSingleplayerContext world) {
		context.getInput().lookAt(0, 0);
		context.getInput().holdKey(InputConstants.KEY_W);
		double best = 0;
		for (int i = 0; i < 12; i++) {
			Vec3 before = wagon(world);
			context.waitTicks(20);
			best = Math.max(best, wagon(world).distanceTo(before) / 20);
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		context.waitTicks(100);
		run(world, "tp @a " + beside(world));
		context.waitTicks(5);
		return best;
	}

	private static void act(TestSingleplayerContext world, Wagon.Action action) {
		onServer(world, player -> {
			find(player.level()).act(player, action);
			return null;
		});
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	private static String beside(TestSingleplayerContext world) {
		Vec3 wagon = wagon(world);
		return (wagon.x + 2.5) + " " + wagon.y + " " + wagon.z;
	}

	private static List<BlockPos> camp(TestSingleplayerContext world) {
		return onServer(world, player -> {
			List<BlockPos> camp = blocks(player.level(), Blocks.CAMPFIRE);
			camp.addAll(blocks(player.level(), Blocks.BARREL));
			camp.addAll(blocks(player.level(), Camp.BEDROLL));
			return camp;
		});
	}

	private static List<BlockPos> blocks(ServerLevel level, Block block) {
		List<BlockPos> found = new ArrayList<>();
		BlockPos wagon = find(level).blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(wagon.offset(-14, -4, -14), wagon.offset(14, 5, 14))) {
			if (level.getBlockState(pos).is(block)) found.add(pos.immutable());
		}
		return found;
	}

	private static Vec3 wagon(TestSingleplayerContext world) {
		return onServer(world, player -> find(player.level()).position());
	}

	private static Wagon find(ServerLevel level) {
		return level.getEntities(Wagons.WAGON, wagon -> true).getFirst();
	}

	private interface OnServer<T> {
		T run(ServerPlayer player);
	}

	private static <T> T onServer(TestSingleplayerContext world, OnServer<T> action) {
		return world.getServer().computeOnServer(server -> action.run(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
