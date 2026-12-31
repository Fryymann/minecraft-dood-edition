package familyworld.wagon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

import org.jspecify.annotations.Nullable;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The camp around the parked wagon: a campfire, bedrolls and a barrel for each player's own things. Monsters can't come in
 * or hurt anyone there. The blocks belong to the camp, so nobody can break them, and packing up takes them away.
 */
public final class Camp {
	/** How far the camp reaches from the middle of the wagon, and how far up and down. */
	static final double RADIUS = 16;
	private static final double HEIGHT = 8;
	/** Monsters are pushed back over this last stretch. Any that are further in vanish. */
	private static final double EDGE = 3;
	private static final int BEDROLLS = 4;

	/** The space the wagon and the oxen take up, which the camp keeps free. */
	private static final double WAGON_FRONT = 8;
	private static final double WAGON_BACK = -3.5;
	private static final double WAGON_SIDE = 3;
	/** The campfire goes this far to the side of the wagon, and the middle of each bedroll this far from the campfire. */
	private static final double FIRE_DISTANCE = 7;
	private static final double BEDROLL_DISTANCE = 2.5;
	private static final int SEARCH = 11;
	private static final int UP_OR_DOWN = 3;

	/** The bedrolls and the barrel are only taken away with the camp, never dropped. */
	private static final int TAKE_AWAY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private static final ResourceKey<Block> BEDROLL_KEY = ResourceKey.create(Registries.BLOCK, FamilyWorld.id("bedroll"));
	public static final Block BEDROLL = Registry.register(BuiltInRegistries.BLOCK, BEDROLL_KEY, new BedrollBlock(BlockBehaviour.Properties.of()
			.setId(BEDROLL_KEY).mapColor(MapColor.COLOR_YELLOW).sound(BlockSoundSets.STRAW_BED).strength(0.2F).noOcclusion().noLootTable()
			.pushReaction(PushReaction.IMMOVEABLE)));

	private Camp() { }

	static void initialize() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (!isPart(level, pos)) return true;
			player.sendOverlayMessage(Component.translatable("message.familyworld.camp.keep"));
			return false;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer server) || player.isSpectator() || !level.getBlockState(hit.getBlockPos()).is(Blocks.BARREL)
					|| !isPart(level, hit.getBlockPos())) return InteractionResult.PASS;
			openOwn(server);
			return InteractionResult.SUCCESS;
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(source.getEntity() instanceof Enemy && entity instanceof Player && protects(entity)));
	}

	private static boolean isPart(Level level, BlockPos pos) {
		return level instanceof ServerLevel server && level.dimension() == Level.OVERWORLD && WagonData.get(server.getServer()).camp().contains(pos);
	}

	/** Whether this is somewhere inside the camp. Always false on a player's own computer, which doesn't know. */
	public static boolean protects(Entity entity) {
		if (!(entity.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return false;
		WagonData data = WagonData.get(level.getServer());
		return data.camped() && data.place() != null && inside(data.place().pos(), entity.position());
	}

	private static boolean inside(Vec3 wagon, Vec3 pos) {
		return Math.abs(pos.y - wagon.y) <= HEIGHT && pos.subtract(wagon).horizontalDistanceSqr() <= RADIUS * RADIUS;
	}

	static void openShared(ServerPlayer player) {
		WagonData data = WagonData.get(player.level().getServer());
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.sixRows(id, inventory, data.shared),
				Component.translatable("screen.familyworld.wagon.shared")));
	}

	private static void openOwn(ServerPlayer player) {
		WagonData data = WagonData.get(player.level().getServer());
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inventory, data.own(player.getUUID()), 1),
				Component.translatable("screen.familyworld.wagon.own")));
	}

	/** Puts the camp on flat spots beside the wagon. Returns false, and changes nothing, if there is no room for it. */
	static boolean setUp(ServerLevel level, WagonData data) {
		WagonData.Place wagon = data.place();
		if (wagon == null) return false;
		List<BlockPos> free = freeSpots(level, wagon);
		BlockPos fire = best(free, pos -> Math.abs(ahead(wagon, pos)) + Math.abs(Math.abs(aside(wagon, pos)) - FIRE_DISTANCE));
		if (fire == null) return false;
		free.removeIf(pos -> tooClose(pos, fire));

		List<Bedroll> bedrolls = new ArrayList<>();
		for (int i = 0; i < BEDROLLS; i++) {
			Bedroll bedroll = bedroll(free, fire);
			if (bedroll == null) break;
			bedrolls.add(bedroll);
			free.removeIf(pos -> tooClose(pos, bedroll.foot) || tooClose(pos, bedroll.head));
		}
		double side = Math.signum(aside(wagon, fire));
		BlockPos barrel = best(free, pos -> Math.abs(ahead(wagon, pos) + 2) + Math.abs(aside(wagon, pos) - side * (WAGON_SIDE + 0.5)));
		if (bedrolls.isEmpty() || barrel == null) return false;

		List<BlockPos> camp = new ArrayList<>(List.of(fire, barrel));
		level.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(barrel, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP), Block.UPDATE_ALL);
		for (Bedroll bedroll : bedrolls) {
			BlockState state = BEDROLL.defaultBlockState().setValue(BedrollBlock.FACING, bedroll.facing);
			level.setBlock(bedroll.foot, state.setValue(BedrollBlock.PART, BedPart.FOOT), Block.UPDATE_ALL);
			level.setBlock(bedroll.head, state.setValue(BedrollBlock.PART, BedPart.HEAD), Block.UPDATE_ALL);
			camp.add(bedroll.foot);
			camp.add(bedroll.head);
		}
		data.setCamp(camp);
		level.playSound(null, fire, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
		return true;
	}

	/** Takes the camp's blocks away again. */
	static void packUp(ServerLevel level, WagonData data) {
		for (BlockPos pos : data.camp()) {
			BlockState state = level.getBlockState(pos);
			if (state.is(BEDROLL) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.BARREL)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), TAKE_AWAY);
		}
		data.setCamp(List.of());
	}

	/** Called every tick while the camp is up. Monsters at the edge are pushed back, and any that appear inside vanish. */
	static void guard(ServerLevel level, Vec3 wagon) {
		AABB box = new AABB(wagon, wagon).inflate(RADIUS, HEIGHT, RADIUS);
		for (Mob mob : level.getEntitiesOfClass(Mob.class, box, mob -> mob instanceof Enemy && inside(wagon, mob.position()))) {
			Vec3 out = mob.position().subtract(wagon).multiply(1, 0, 1);
			// Monsters with a name, or with something they picked up, are never lost.
			if (out.length() < RADIUS - EDGE && !mob.isPersistenceRequired()) {
				level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(0.5), mob.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
				mob.discard();
				continue;
			}
			Vec3 push = (out.length() < 0.1 ? new Vec3(1, 0, 0) : out.normalize()).scale(0.35);
			mob.getNavigation().stop();
			mob.setDeltaMovement(push.x, mob.horizontalCollision ? 0.35 : mob.getDeltaMovement().y, push.z);
			mob.needsSync = true;
		}
	}

	/** Where players come back after dying: next to the wagon, wherever it is by now. Null if the world has no wagon. */
	public static @Nullable Vec3 respawnSpot(MinecraftServer server) {
		WagonData data = WagonData.get(server);
		WagonData.Place wagon = data.place();
		if (wagon == null) return null;
		List<BlockPos> free = freeSpots(server.overworld(), wagon);
		data.camp().forEach(part -> free.removeIf(pos -> tooClose(pos, part)));
		BlockPos spot = best(free, pos -> Vec3.atBottomCenterOf(pos).distanceTo(wagon.pos()));
		return spot == null ? wagon.pos() : Vec3.atBottomCenterOf(spot);
	}

	private record Bedroll(BlockPos foot, BlockPos head, Direction facing) { }

	/** The best place for a bedroll that points away from the fire, so everyone has warm feet. */
	private static @Nullable Bedroll bedroll(List<BlockPos> free, BlockPos fire) {
		Bedroll best = null;
		double bestScore = 3;
		for (BlockPos foot : free) {
			for (Direction facing : Direction.Plane.HORIZONTAL) {
				BlockPos head = foot.relative(facing);
				if (!free.contains(head)) continue;
				Vec3 middle = Vec3.atCenterOf(foot).add(Vec3.atCenterOf(head)).scale(0.5).subtract(Vec3.atCenterOf(fire));
				double outward = middle.dot(facing.getUnitVec3());
				double score = Math.abs(outward - BEDROLL_DISTANCE) + middle.subtract(facing.getUnitVec3().scale(outward)).length();
				if (score < bestScore) {
					bestScore = score;
					best = new Bedroll(foot, head, facing);
				}
			}
		}
		return best;
	}

	/** Leaves room to walk between the parts of the camp. */
	private static boolean tooClose(BlockPos a, BlockPos b) {
		return Math.abs(a.getX() - b.getX()) <= 1 && Math.abs(a.getZ() - b.getZ()) <= 1;
	}

	private static @Nullable BlockPos best(List<BlockPos> spots, ToDoubleFunction<BlockPos> score) {
		return spots.stream().min(Comparator.comparingDouble(score)).orElse(null);
	}

	/** Every dry, solid place around the wagon with nothing standing on it. */
	private static List<BlockPos> freeSpots(ServerLevel level, WagonData.Place wagon) {
		List<BlockPos> spots = new ArrayList<>();
		BlockPos middle = BlockPos.containing(wagon.pos().add(0, 0.5, 0));
		for (int x = -SEARCH; x <= SEARCH; x++) {
			for (int z = -SEARCH; z <= SEARCH; z++) {
				BlockPos column = middle.offset(x, 0, z);
				double ahead = ahead(wagon, column);
				if (ahead > WAGON_BACK && ahead < WAGON_FRONT && Math.abs(aside(wagon, column)) < WAGON_SIDE) continue;
				for (int y = UP_OR_DOWN; y >= -UP_OR_DOWN; y--) {
					BlockPos pos = column.above(y);
					if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
					if (isEmpty(level, pos) && isEmpty(level, pos.above()) && level.getEntitiesOfClass(Player.class, new AABB(pos)).isEmpty()) spots.add(pos);
					break;
				}
			}
		}
		return spots;
	}

	private static boolean isEmpty(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getFluidState().isEmpty() && (state.isAir() || state.canBeReplaced());
	}

	/** How far in front of the middle of the wagon this is, in blocks. */
	private static double ahead(WagonData.Place wagon, BlockPos pos) {
		return Vec3.atBottomCenterOf(pos).subtract(wagon.pos()).dot(Vec3.directionFromRotation(0, wagon.yaw()));
	}

	/** How far to the side of the wagon this is: negative on one side, positive on the other. */
	private static double aside(WagonData.Place wagon, BlockPos pos) {
		return Vec3.atBottomCenterOf(pos).subtract(wagon.pos()).dot(Vec3.directionFromRotation(0, wagon.yaw() + 90));
	}
}
