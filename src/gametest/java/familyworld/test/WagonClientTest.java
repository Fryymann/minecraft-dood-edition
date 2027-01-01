package familyworld.test;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.client.WagonScreen;
import familyworld.wagon.Wagon;
import familyworld.wagon.Wagons;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Leads the wagon south through a flat world, past everything it is picky about. */
public class WagonClientTest implements FabricClientGameTest {
	private static final int GROUND = -61;

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			run(world, "gamemode survival @a");
			run(world, "difficulty peaceful");
			run(world, "time set 6000");
			run(world, "tp @a 0.5 " + (GROUND + 1) + " 0.5 0 0");
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			run(world, "execute as @a at @s run wagon create");
			context.waitTicks(10);
			context.takeScreenshot("wagon-1-new");

			tree(context, world);
			walkway(context, world);
			raft(context, world);
			hillAndCliff(context, world);
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksDownload();
			context.waitTicks(20);
			Vec3 before = wagon(world);
			walkTo(context, world, 157);
			settle(context, world);
			check(wagon(world).z > before.z + 3, "the wagon forgot its leader after reopening the world");
		}
	}

	private static void tree(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill 1 -60 30 1 -56 30 oak_log");
		run(world, "fill -2 -56 27 3 -55 33 oak_leaves replace air");
		walkTo(context, world, 45);
		settle(context, world);
		expect(world, Wagon.Status.IN_THE_WAY);
		check(wagon(world).z < 25, "the wagon went into the tree: " + wagon(world));
		int logs = world.getServer().computeOnServer(server -> find(server.overworld()).inTheWay().size());
		check(logs == 3, "blocks to clear: " + logs);
		// Walk back to the tree, which has to stay lit up, and clear it from there.
		look(context, 180);
		context.getInput().holdKey(InputConstants.KEY_W);
		context.waitFor(client -> client.player.getZ() < 34);
		context.getInput().releaseKey(InputConstants.KEY_W);
		context.waitTicks(20);
		context.takeScreenshot("wagon-2-tree");
		int lit = context.computeOnClient(client -> client.level.getEntitiesOfClass(Wagon.class, client.player.getBoundingBox().inflate(30)).getFirst().inTheWay().size());
		check(lit == 3, "blocks lit up for the player: " + lit);
		run(world, "fill 1 -60 30 1 -56 30 air");
		context.waitTicks(10);
		walkTo(context, world, 45);
		settle(context, world);
		expect(world, Wagon.Status.NEAR_LEADER);
		check(wagon(world).z > 34, "the wagon did not go on after the tree was gone: " + wagon(world));
	}

	private static void walkway(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -20 -63 60 20 -61 69 water");
		run(world, "fill 0 -61 60 0 -61 69 dirt");
		walkTo(context, world, 80);
		settle(context, world);
		expect(world, Wagon.Status.OVER_WATER);
		check(wagon(world).z < 55, "the wagon went onto the walkway: " + wagon(world));
		// A single row of planks is still a walkway. Three rows are a bridge.
		run(world, "fill 0 -61 60 0 -61 69 oak_planks");
		settle(context, world);
		expect(world, Wagon.Status.OVER_WATER);
		run(world, "fill -1 -61 60 1 -61 69 oak_planks");
		context.waitTicks(60);
		look(context, 180);
		context.takeScreenshot("wagon-3-bridge");
		settle(context, world);
		expect(world, Wagon.Status.NEAR_LEADER);
	}

	private static void raft(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -20 -63 92 20 -61 107 water");
		walkTo(context, world, 115);
		settle(context, world);
		expect(world, Wagon.Status.NEEDS_RAFT);
		check(wagon(world).z < 87, "the wagon went into the water: " + wagon(world));
		// The leader swims back with logs in hand, and there is string in the storage.
		look(context, 180);
		context.getInput().holdKey(InputConstants.KEY_W);
		for (int i = 0; i < 80 && context.computeOnClient(client -> client.player.getZ()) > wagon(world).z + 3.5; i++) {
			if (context.computeOnClient(client -> client.player.isInWater())) context.getInput().holdKeyFor(InputConstants.KEY_SPACE, 5);
			else context.waitTicks(2);
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			find(server.overworld()).act(player, Wagon.Action.STORAGE);
			player.containerMenu.getSlot(0).set(new ItemStack(Items.STRING, 9));
			player.closeContainer();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPRUCE_LOG, 20));
		});
		context.getInput().lookAt(180, 0);
		context.waitTicks(10);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitForScreen(WagonScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("wagon-4-menu");
		context.clickScreenButton("screen.familyworld.wagon.raft");
		context.waitTicks(10);
		context.takeScreenshot("wagon-4-menu-ready");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			check(find(server.overworld()).view().raftReady(), "the raft is not ready: " + find(server.overworld()).view());
			check(player.getMainHandItem().getCount() == 20 - Wagon.RAFT_LOGS, "logs left: " + player.getMainHandItem().getCount());
			check(find(server.overworld()).view().storedString() == 9 - Wagon.RAFT_STRING, "string left: " + find(server.overworld()).view());
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
		context.setScreen(() -> null);
		walkTo(context, world, 115);
		world.getServer().waitFor(server -> find(server.overworld()).getZ() > 99, 600);
		check(world.getServer().computeOnServer(server -> find(server.overworld()).isAfloat()), "the wagon crossed without its raft");
		look(context, 165);
		context.takeScreenshot("wagon-4-raft");
		settle(context, world);
		expect(world, Wagon.Status.NEAR_LEADER);
	}

	private static void hillAndCliff(ClientGameTestContext context, TestSingleplayerContext world) {
		for (int i = 0; i < 5; i++) run(world, "fill -6 " + (-60 + i) + " " + (125 + i * 2) + " 6 " + (-60 + i) + " 150 grass_block");
		// A full load, put in the way a player does.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			// The leader stands 9 blocks ahead of the middle of the wagon, close enough to its storage.
			find(server.overworld()).act(player, Wagon.Action.STORAGE);
			for (int slot = 0; slot < 54; slot++) player.containerMenu.getSlot(slot).set(new ItemStack(Items.COBBLESTONE, 64));
			player.closeContainer();
		});
		walkTo(context, world, 144);
		look(context, 180);
		context.waitTicks(80);
		context.takeScreenshot("wagon-5-hill");
		settle(context, world);
		expect(world, Wagon.Status.NEAR_LEADER);
		// Five blocks down is too far to follow.
		walkTo(context, world, 155);
		settle(context, world);
		expect(world, Wagon.Status.NO_WAY);
		check(wagon(world).z < 146, "the wagon went over the cliff: " + wagon(world));
		// Coming back and building a ramp is an easier way.
		run(world, "tp @a 0.5 -55 145 0 0");
		context.waitTicks(10);
		for (int i = 0; i < 5; i++) run(world, "fill -6 " + (-60 + i) + " 151 6 " + (-60 + i) + " " + (159 - i * 2) + " grass_block");
		context.waitTicks(10);
		walkTo(context, world, 150);
	}

	/** Holds W, jumping up steps and swimming, until the player is this far south. */
	private static void walkTo(ClientGameTestContext context, TestSingleplayerContext world, double z) {
		look(context, 0);
		context.runOnClient(client -> client.options.autoJump().set(true));
		context.getInput().holdKey(InputConstants.KEY_W);
		for (int i = 0; i < 80; i++) {
			boolean there = context.computeOnClient(client -> client.player.getZ() >= z);
			if (there) break;
			boolean swim = context.computeOnClient(client -> client.player.isInWater());
			if (swim) context.getInput().holdKeyFor(InputConstants.KEY_SPACE, 9);
			context.waitTicks(1 + (swim ? 0 : 9));
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		double at = context.computeOnClient(client -> client.player.getZ());
		check(at >= z, "the player only got to " + at + " of " + z);
	}

	/** Waits until the wagon has stopped. */
	private static void settle(ClientGameTestContext context, TestSingleplayerContext world) {
		for (int i = 0; i < 80; i++) {
			Vec3 before = wagon(world);
			context.waitTicks(20);
			if (wagon(world).distanceTo(before) < 0.01) return;
		}
		throw new AssertionError("the wagon never stopped");
	}

	private static void look(ClientGameTestContext context, float yaw) {
		context.getInput().lookAt(yaw, 10);
		context.waitTicks(2);
	}

	private static void expect(TestSingleplayerContext world, Wagon.Status wanted) {
		Wagon.Status status = world.getServer().computeOnServer(server -> find(server.overworld()).status());
		check(status == wanted, "the wagon is " + status + " at " + wagon(world) + ", not " + wanted);
	}

	private static Vec3 wagon(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> find(server.overworld()).position());
	}

	private static Wagon find(net.minecraft.server.level.ServerLevel level) {
		return level.getEntities(Wagons.WAGON, wagon -> true).getFirst();
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
