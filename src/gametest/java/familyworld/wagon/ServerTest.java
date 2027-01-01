package familyworld.wagon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import familyworld.SuperMode;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Runs on a server without a window, as part of every build. The tests share one world and its one wagon, so only one of them uses it. */
public class ServerTest {
	/** The End's way out makes a new player, who has to be as strong as they look. */
	@GameTest(maxTicks = 100)
	public void strengthSurvivesTheEnd(GameTestHelper helper) {
		PlayerList players = helper.getLevel().getServer().getPlayerList();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setAttached(SuperMode.UNLOCKED_TIER, 1);
		SuperMode.toggle(player);
		helper.runAfterDelay(SuperMode.CHARGE_TICKS + 10, () -> {
			double strong = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			helper.assertTrue(SuperMode.form(player) == SuperMode.SUPER && strong > 1, "the player didn't transform");
			ServerPlayer back = players.respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION);
			helper.assertTrue(SuperMode.form(back) == SuperMode.SUPER, "the player lost their form in the End");
			helper.assertTrue(back.getAttributeValue(Attributes.ATTACK_DAMAGE) == strong, "the player lost their strength in the End");
			ServerPlayer reborn = players.respawn(back, false, Entity.RemovalReason.KILLED);
			helper.assertTrue(SuperMode.form(reborn) == SuperMode.BASE && reborn.getAttributeValue(Attributes.ATTACK_DAMAGE) == 1,
					"the player kept super mode after dying");
			players.remove(reborn);
			helper.succeed();
		});
	}

	/** A power cut while the game saves must not cost everyone what is in the wagon. */
	@GameTest
	public void damagedWagonFileComesBack(GameTestHelper helper) throws IOException {
		Path folder = Files.createTempDirectory("wagon");
		Path file = folder.resolve("wagon.dat");
		write(file, "first");
		WagonData.recover(file);
		helper.assertTrue(read(file).equals("first"), "a good file was changed");

		WagonData.keepCopy(file);
		write(file, "second");
		byte[] whole = Files.readAllBytes(file);
		for (int length : new int[] {0, 10, whole.length / 2}) {
			Files.write(file, Arrays.copyOf(whole, length));
			// Saving again before anyone notices doesn't spoil the copy.
			WagonData.keepCopy(file);
			WagonData.recover(file);
			helper.assertTrue(read(file).equals("first"), "the copy didn't come back after " + length + " bytes");
		}
		helper.succeed();
	}

	private static void write(Path file, String text) throws IOException {
		CompoundTag tag = new CompoundTag();
		tag.putString("data", text);
		NbtIo.writeCompressed(tag, file);
	}

	private static String read(Path file) throws IOException {
		return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getStringOr("data", "");
	}

	/** Players vote, camp and leave together, get a raft ready, and then one walks far ahead over a long bridge. */
	@GameTest(maxTicks = 200)
	public void wagonWithTwoPlayers(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		WagonData data = WagonData.get(level.getServer());
		int y = 100;
		int z = 3000;
		int length = 400;
		for (int x = -14; x < length + 10; x++) {
			for (int side = -14; side <= 14; side++) {
				boolean bank = x < 20;
				if (!bank && Math.abs(side) > 6) continue;
				for (int down = 0; down < 5; down++) {
					Block block = bank || down == 4 ? Blocks.STONE : down > 0 ? Blocks.WATER : Math.abs(side) <= 1 ? Blocks.OAK_PLANKS : Blocks.AIR;
					level.setBlock(new BlockPos(x, y - down, z + side), block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
		ServerPlayer first = helper.makeMockServerPlayerInLevel();
		ServerPlayer second = helper.makeMockServerPlayerInLevel();
		for (ServerPlayer player : List.of(first, second)) {
			player.setNoGravity(true);
			player.setPos(4, y + 1, z + 4.5);
		}
		Wagon wagon = new Wagon(Wagons.WAGON, level);
		wagon.place(new Vec3(0.5, y + 1, z + 0.5), -90);
		data.setWagon(wagon.getUUID());

		// The raft takes what a player carries and then what is in the storage, wherever the wagon is.
		first.getInventory().add(new ItemStack(Items.BIRCH_LOG, 10));
		data.shared.setItem(3, new ItemStack(Items.OAK_LOG, 10));
		data.shared.setItem(4, new ItemStack(Items.STRING, 10));
		wagon.act(first, Wagon.Action.RAFT);
		wagon.act(first, Wagon.Action.RAFT);
		helper.assertTrue(wagon.view().raftReady() && wagon.view().storedLogs() == 4 && wagon.view().storedString() == 6, "the raft took the wrong things: " + wagon.view());
		data.shared.clearContent();

		wagon.act(first, Wagon.Action.CAMP);
		helper.assertTrue(data.camp().size() == 10, "blocks in the camp: " + data.camp().size());
		wagon.act(first, Wagon.Action.MOVE);
		wagon.act(first, Wagon.Action.MOVE);
		helper.assertTrue(data.camped() && wagon.view().vote().isPresent(), "one player broke camp alone");
		wagon.act(second, Wagon.Action.STAY);
		helper.assertTrue(data.camped() && wagon.view().vote().isEmpty(), "the vote goes on after a no that decides it");
		second.setPos(4, y + 1, z + 30);
		wagon.act(first, Wagon.Action.MOVE);
		wagon.act(second, Wagon.Action.MOVE);
		helper.assertTrue(data.camped(), "a player voted from too far away");
		second.setPos(4, y + 1, z + 4.5);
		wagon.act(second, Wagon.Action.MOVE);
		helper.assertTrue(!data.camped() && wagon.view().leader().filter(first.getUUID()::equals).isPresent(), "two players couldn't break camp");

		// On the road a third player makes two of three enough, and the one who asked leads.
		ServerPlayer third = helper.makeMockServerPlayerInLevel();
		third.setNoGravity(true);
		third.setPos(4, y + 1, z + 4.5);
		wagon.act(second, Wagon.Action.MOVE);
		helper.assertTrue(wagon.view().vote().orElseThrow().needed() == 2, "votes needed: " + wagon.view().vote());
		wagon.act(first, Wagon.Action.STAY);
		helper.assertTrue(wagon.view().vote().isPresent(), "one no of three ended the vote");
		wagon.act(third, Wagon.Action.MOVE);
		helper.assertTrue(wagon.view().leader().filter(second.getUUID()::equals).isPresent(), "the wagon doesn't follow the player who won the vote");
		// Resting stops it without a camp, until they vote again.
		wagon.act(first, Wagon.Action.REST);
		Vec3 resting = wagon.position();
		for (int i = 0; i < 20; i++) {
			second.setPos(4 + i * 0.4, y + 1, z + 0.5);
			wagon.tick();
		}
		helper.assertTrue(!data.camped() && wagon.status() == Wagon.Status.PARKED && wagon.position().equals(resting), "the wagon doesn't rest: " + wagon.status());
		second.setPos(4, y + 1, z + 4.5);
		wagon.act(first, Wagon.Action.MOVE);
		wagon.act(third, Wagon.Action.MOVE);
		level.getServer().getPlayerList().remove(third);

		for (int x = 6; x < length; x++) {
			first.setPos(x, y + 1, z + 0.5);
			wagon.tick();
		}
		helper.assertTrue(wagon.status() == Wagon.Status.ROLLING, "the wagon doesn't follow the first player: " + wagon.status());
		int far = length - 100 >> 4;
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(!level.getChunkSource().hasChunk(far, z >> 4), "the land between the wagon and its leader should have been unloaded by now");
			wagon.tick();
			helper.assertTrue(!level.getChunkSource().hasChunk(far, z >> 4), "the wagon loads all the land on the way to its leader");
			level.getServer().getPlayerList().remove(first);
			level.getServer().getPlayerList().remove(second);
			helper.succeed();
		});
	}
}
