package familyworld.test;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.OldSaves;
import familyworld.SuperMode;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Presses the real key in a real world, checks the rules, and takes pictures. */
public class SuperModeClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.runOnClient(client -> client.options.fov().set(40));
			context.waitTicks(20);
			context.takeScreenshot("1-base");
			double baseSpeed = speed(world);

			context.getInput().pressKey(InputConstants.KEY_G);
			context.waitTicks(20);
			expect(world, SuperMode.CHARGING);
			context.takeScreenshot("2-charging");

			context.waitTicks(SuperMode.CHARGE_TICKS + 20);
			expect(world, SuperMode.SUPER);
			if (context.computeOnClient(client -> SuperMode.form(client.player)) != SuperMode.SUPER) {
				throw new AssertionError("client was not told about the transformation");
			}
			if (speed(world) <= baseSpeed) throw new AssertionError("no speed boost");
			context.takeScreenshot("3-super-front");
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(5);
			context.takeScreenshot("4-super-back");

			context.getInput().pressKey(InputConstants.KEY_G);
			context.waitTicks(10);
			expect(world, SuperMode.BASE);
			if (speed(world) != baseSpeed) throw new AssertionError("speed boost was not removed");

			// Dying while transformed must bring the player back in base form with no boosts.
			context.getInput().pressKey(InputConstants.KEY_G);
			context.waitTicks(SuperMode.CHARGE_TICKS + 20);
			expect(world, SuperMode.SUPER);
			world.getServer().runCommand("gamerule minecraft:immediate_respawn true");
			world.getServer().runCommand("kill @a");
			context.waitTicks(40);
			expect(world, SuperMode.BASE);
			if (speed(world) != baseSpeed) throw new AssertionError("speed boost survived death");

			world.getServer().runCommand("supermode grant @a");
			expectTier(world, 1);
			world.getServer().runCommand("supermode revoke @a");
			expectTier(world, 0);
			world.getServer().runOnServer(server -> {
				player(server).removeAttached(SuperMode.UNLOCKED_TIER);
				player(server).setAttached(OldSaves.UNLOCKED, true);
			});
			save = world.getWorldSave();
		}

		// A player unlocked in a world from before 0.4.0 stays unlocked.
		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksDownload();
			expectTier(world, 1);
			if (world.getServer().computeOnServer(server -> player(server).hasAttached(OldSaves.UNLOCKED))) {
				throw new AssertionError("the old unlock was not cleaned up");
			}
		}
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void expectTier(TestSingleplayerContext world, int tier) {
		int actual = world.getServer().computeOnServer(server -> player(server).getAttachedOrElse(SuperMode.UNLOCKED_TIER, 0));
		if (actual != tier) throw new AssertionError("expected unlocked tier " + tier + " but was " + actual);
	}

	private static double speed(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> player(server).getAttributeValue(Attributes.MOVEMENT_SPEED));
	}

	private static void expect(TestSingleplayerContext world, int form) {
		int actual = world.getServer().computeOnServer(server -> SuperMode.form(player(server)));
		if (actual != form) throw new AssertionError("expected form " + form + " but was " + actual);
	}
}
