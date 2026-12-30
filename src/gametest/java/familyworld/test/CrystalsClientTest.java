package familyworld.test;

import familyworld.skill.RareFinds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Makes new land in the right biomes, counts the crystals that grew there, and breaks one of each. */
public class CrystalsClientTest implements FabricClientGameTest {
	/** Has every crystal biome close to the start. */
	private static final String SEED = "6";

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creator -> creator.setSeed(SEED)).create()) {
			world.getServer().runCommand("gamemode spectator @a");
			count(context, world, RareFinds.SUN_CRYSTAL_CLUSTER, "minecraft:savanna", "sun");
			count(context, world, RareFinds.FROST_CRYSTAL_CLUSTER, "minecraft:ice_spikes", "frost");
		}
	}

	private static void count(ClientGameTestContext context, TestSingleplayerContext world, Block crystal, String biome, String name) {
		int radius = 6;
		BlockPos found = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			var at = level.findClosestBiome3d(b -> b.unwrapKey().orElseThrow().identifier().toString().equals(biome), new BlockPos(0, 80, 0), 6400, 32, 64);
			check(at != null, "there is no " + biome + " in this world");
			BlockPos center = at.getFirst();
			BlockPos best = null;
			int total = 0;
			int land = 0;
			for (int x = -radius; x <= radius; x++) {
				for (int z = -radius; z <= radius; z++) {
					LevelChunk chunk = level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z);
					BlockPos middle = chunk.getPos().getMiddleBlockPosition(0);
					int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, middle.getX(), middle.getZ());
					if (level.getBiome(middle.atY(top)).unwrapKey().orElseThrow().identifier().toString().equals(biome)) land++;
					for (BlockPos pos : BlockPos.betweenClosed(chunk.getPos().getMinBlockX(), 50, chunk.getPos().getMinBlockZ(),
							chunk.getPos().getMaxBlockX(), 250, chunk.getPos().getMaxBlockZ())) {
						if (!chunk.getBlockState(pos).is(crystal)) continue;
						total++;
						best = pos.immutable();
					}
				}
			}
			System.out.println("CRYSTALS " + name + ": " + total + " in " + land + " chunks of " + biome);
			return best;
		});
		check(found != null, "no " + name + " crystal grew in " + biome);
		world.getServer().runCommand("tp @a " + (found.getX() + 0.5) + " " + (found.getY() + 0.5) + " " + (found.getZ() - 3.5) + " 0 25");
		world.getServer().runCommand("time set 6000");
		context.waitTicks(40);
		world.getConnection().waitForChunksRender();
		context.takeScreenshot("skills-9-crystal-" + name);

		// Breaking it gives exactly one crystal.
		int dropped = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			level.destroyBlock(found, true, player(server));
			return level.getEntitiesOfClass(ItemEntity.class, new AABB(found).inflate(2)).stream()
					.mapToInt(entity -> entity.getItem().getCount()).sum();
		});
		check(dropped == 1, "the crystal dropped " + dropped + " items");
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
