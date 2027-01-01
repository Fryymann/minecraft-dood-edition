package familyworld.test;

import familyworld.client.TrailGuide;
import familyworld.client.TrailGuide.Guidance;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Stands at a few places on and off the trail in the journey's real world, and checks which way the arrow points. */
public class TrailClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			check(at(context, world, -4455, 1990) == null, "the arrow shows up in another world");
		}

		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creator -> creator.setSeed("159")).create()) {
			run(world, "gamemode spectator @a");
			run(world, "time set 6000");

			Guidance start = at(context, world, -4455, 1990);
			check(start.onTrail() && start.stop() == 1, "at the start: " + start);

			// On the way to the second stop. Its beam has to be easy to see from here.
			Guidance before = at(context, world, -3615, 3668);
			check(before.onTrail() && before.stop() == 2, "before the second stop: " + before);
			look(context, before);
			context.waitTicks(40);
			world.getConnection().waitForChunksRender();
			context.takeScreenshot("trail-1-beam");

			Guidance stop = at(context, world, -3678, 3685);
			check(stop.onTrail() && stop.stop() == 3, "at the second stop: " + stop);

			Guidance lost = at(context, world, -3900, 3300);
			check(!lost.onTrail(), "far off the trail: " + lost);
			context.waitTicks(40);
			world.getConnection().waitForChunksRender();
			context.takeScreenshot("trail-2-lost");

			Guidance last = at(context, world, -4850, 5450);
			check(last.stop() == last.stops(), "after the last stop: " + last);
			check(at(context, world, -4583, 6214) == null, "the arrow is still there in the town");

			run(world, "execute in the_nether run tp @a -4455 100 1990");
			context.waitTicks(20);
			check(context.computeOnClient(client -> TrailGuide.guidance()) == null, "the arrow shows up in the Nether");
			run(world, "execute in overworld run tp @a -4455 110 1990");
			context.waitTicks(20);
			check(context.computeOnClient(client -> TrailGuide.guidance()) != null, "the arrow is gone after coming back from the Nether");
		}
	}

	private static Guidance at(ClientGameTestContext context, TestSingleplayerContext world, int x, int z) {
		run(world, "tp @a " + x + " 110 " + z + " 0 15");
		context.waitFor(client -> Math.abs(client.player.getX() - x) < 1 && Math.abs(client.player.getZ() - z) < 1);
		context.waitTicks(5);
		return context.computeOnClient(client -> TrailGuide.guidance());
	}

	private static void look(ClientGameTestContext context, Guidance way) {
		context.runOnClient(client -> client.player.setYRot((float) Math.toDegrees(Math.atan2(-(way.x() - client.player.getX()), way.z() - client.player.getZ()))));
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
