package familyworld.wagon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A large covered wagon pulled by two oxen, which walks the path its leader walked. The oxen are part of the wagon.
 * It is picky: solid blocks such as tree trunks have to be cleared first, it waits at cliffs, it needs a raft for deep
 * water, and it won't cross a walkway over water unless that is a proper bridge.
 */
public class Wagon extends Entity {
	public static final int RAFT_LOGS = 16;
	public static final int RAFT_STRING = 4;

	/** Blocks per tick. Walking is 0.216 and sprinting 0.28, so an empty wagon keeps up with a walk. */
	private static final double SPEED = 0.24;
	private static final double RAFT_SPEED = 0.14;
	/** The share of its speed a full wagon loses on flat ground. */
	private static final double WEIGHT_DRAG = 0.35;
	/** How much climbing slows the wagon when it is empty, and how much more when it is full. */
	private static final double CLIMB_DRAG = 0.3;
	private static final double CLIMB_WEIGHT_DRAG = 2.5;
	/** From the middle of the wagon to the noses of the oxen. */
	private static final double FRONT = 6;
	/** How far the oxen stop from their leader, and from anything they won't cross. */
	private static final double LEADER_ROOM = 3;
	private static final double EDGE_ROOM = 1.2;
	/** Half the distance between the axles. The wagon's height and tilt come from the ground between them. */
	private static final double HALF_LENGTH = 1.8;
	/** From the middle of the wagon to where the shaft turns, and to the middle of the oxen. */
	public static final double HITCH = 2.3;
	private static final double OXEN = 4.7;
	/** How deep the oxen sink when they swim. */
	private static final double SWIM_DEPTH = 0.8;
	/** The space that has to be free: this far to each side, and between these heights above the ground. */
	private static final double HALF_WIDTH = 1.4;
	private static final double CLEAR_FROM = 1.15;
	/** Natural ground may be this much higher beside the trail, or every hillside would need digging. */
	private static final double CLEAR_FROM_GROUND = 2.15;
	private static final double CLEAR_TO = 3.4;
	/** Open water this close on both sides makes a strip of land a walkway. */
	private static final int WALKWAY_WIDTH = 4;
	/** How far past the oxen blocks in the way light up, so players can clear ahead. */
	private static final double LOOK_AHEAD = 10;
	/** Someone this close to a block in the way is there to break it. */
	private static final double CLEARING_DISTANCE = 8;
	static final int MOST_LIT = 64;
	/** A raft is carried along this many blocks after landing, so a swamp doesn't need one for every pond. */
	private static final double RAFT_LASTS = 32;
	private static final double WHEEL_RADIUS = 0.7;
	/** How long a vote lasts, in ticks. Players this close to the wagon count. */
	private static final int VOTE_TIME = 60 * 20;
	private static final double PARTY_DISTANCE = 48;
	/** How far away the menu still works, from the middle of the wagon. */
	public static final double MENU_DISTANCE = 14;

	private static final EntityDataAccessor<Boolean> AFLOAT = SynchedEntityData.defineId(Wagon.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> OXEN_YAW = SynchedEntityData.defineId(Wagon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> OXEN_PITCH = SynchedEntityData.defineId(Wagon.class, EntityDataSerializers.FLOAT);

	public static final Predicate<ItemStack> LOG = stack -> stack.is(ItemTags.LOGS);
	public static final Predicate<ItemStack> STRING = stack -> stack.is(Items.STRING);

	public enum Status { PARKED, ROLLING, NEAR_LEADER, NO_WAY, IN_THE_WAY, NEEDS_RAFT, OVER_WATER, LEADER_AWAY }

	/** The buttons in the wagon's menu. {@code MOVE} asks for a vote, or agrees to the one that is going on. */
	public enum Action { STORAGE, RAFT, REST, CAMP, MOVE, STAY }

	private final Trail trail = new Trail();
	/** Ground already covered that the back wheels are still on, nearest first. */
	private final Deque<Vec3> behind = new ArrayDeque<>();
	/** Where the wagon is on the trail. Its real position is this, smoothed. */
	private @Nullable Vec3 onTrail;
	private @Nullable UUID leader;
	private Status status = Status.PARKED;
	private double speed;
	private int logs;
	private int string;
	/** How much further the raft in use can be carried. 0 when there is none. */
	private double raftLeft;
	private double sinceCreak;
	/** The player who wants to move the wagon and have it follow them, or null when there is no vote. */
	private @Nullable UUID asker;
	private long voteEnds;
	private final Set<UUID> yes = new LinkedHashSet<>();
	private final Set<UUID> no = new LinkedHashSet<>();
	private final Set<UUID> inCamp = new HashSet<>();

	/** Client only: how far the wheels have turned, in radians. */
	private float wheels;
	private float oldWheels;
	private float oxenYaw;
	private float oldOxenYaw;
	private float oxenPitch;
	private float oldOxenPitch;

	public Wagon(EntityType<? extends Wagon> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) {
			WagonData data = WagonData.get(level.getServer());
			if (data.wagon() == null) data.setWagon(getUUID());
			if (!getUUID().equals(data.wagon())) {
				// Another wagon was made while this one was far away. The storage went with that one.
				discard();
				return;
			}
			follow(level, data);
			data.setPlace(new WagonData.Place(position(), getYRot()));
			if (data.camped()) Camp.guard(level, position());
			if (tickCount % 10 == 0) tellCampers(level, data);
			if (tickCount % 5 == 0) {
				countVotes(level, data);
				updateView(level, data);
			}
		} else {
			Vec3 moved = position().subtract(xo, yo, zo);
			oldWheels = wheels;
			oldOxenYaw = oxenYaw;
			oldOxenPitch = oxenPitch;
			oxenYaw = tickCount <= 1 ? entityData.get(OXEN_YAW) : Mth.rotLerp(0.4F, oxenYaw, entityData.get(OXEN_YAW));
			oxenPitch = Mth.lerp(0.4F, oxenPitch, entityData.get(OXEN_PITCH));
			wheels += (float) (moved.dot(Vec3.directionFromRotation(0, getYRot())) / WHEEL_RADIUS);
		}
	}

	private void follow(ServerLevel level, WagonData data) {
		if (onTrail == null) onTrail = position();
		if (leader == null) {
			status = Status.PARKED;
			speed = 0;
			light(List.of());
			return;
		}
		ServerPlayer player = level.getPlayerByUUID(leader) instanceof ServerPlayer found && found.isAlive() && !found.isSpectator() ? found : null;
		List<BlockPos> lit = inTheWay();
		boolean clearing = player != null && status == Status.IN_THE_WAY && !lit.isEmpty()
				&& player.distanceToSqr(Vec3.atCenterOf(lit.getFirst())) < CLEARING_DISTANCE * CLEARING_DISTANCE;
		if (player != null) trail.follow(onTrail, player, clearing);

		// Where the middle of the wagon has to stop: behind the leader, or short of the first thing the oxen won't cross.
		status = trail.broken() ? Status.NO_WAY : player == null ? Status.LEADER_AWAY : Status.NEAR_LEADER;
		double length = 0;
		double room = Double.MAX_VALUE;
		boolean raft = raftLeft > 0 || raftReady();
		LinkedHashSet<BlockPos> blocks = new LinkedHashSet<>();
		Vec3 from = onTrail;
		for (Trail.Step step : trail.steps) {
			Vec3 to = step.pos();
			Vec3 way = to.subtract(from);
			length += way.horizontalDistance();
			from = to;
			// Past this the wagon only needs to know how long the trail is. That land may not be loaded any more, and looking would load it.
			if (length > FRONT + LOOK_AHEAD) continue;
			Status stop = null;
			int before = blocks.size();
			findBlocks(level, to, way, blocks);
			if (blocks.size() > before) stop = Status.IN_THE_WAY;
			if (step.kind() == Trail.Kind.OVER_WATER && isWalkway(level, to, way) && !properBridge(level, to, way)) stop = Status.OVER_WATER;
			if (step.kind() == Trail.Kind.DEEP_WATER) {
				if (!raft) stop = Status.NEEDS_RAFT;
				else if (raftLeft <= 0 && length <= FRONT + EDGE_ROOM + 1) buildRaft();
			}
			if (stop != null && length - FRONT - EDGE_ROOM < room) {
				room = length - FRONT - EDGE_ROOM;
				status = stop;
			}
		}
		if (tickCount % 5 == 0) light(blocks.stream().limit(MOST_LIT).toList());
		double end = length - FRONT - (trail.broken() ? EDGE_ROOM : LEADER_ROOM);
		if (end < room) {
			room = end;
			if (status != Status.LEADER_AWAY) status = trail.broken() ? Status.NO_WAY : Status.NEAR_LEADER;
		}

		double wanted = Math.clamp(room * 0.15, 0, topSpeed(data.load()));
		speed = wanted < 0.005 ? 0 : speed + Math.clamp(wanted - speed, -0.03, 0.015);
		if (speed > 0) {
			if (room > 0.5) status = Status.ROLLING;
			roll(speed);
			// Keeps the land around the wagon loaded, so it still catches up when the leader is far ahead.
			if (tickCount % 20 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, chunkPosition(), 2);
		}
		if (player != null && tickCount % 40 == 0 && speed == 0) tellWhy(player);
	}

	private double topSpeed(double load) {
		double flat = (isAfloat() ? RAFT_SPEED : SPEED) * (1 - WEIGHT_DRAG * load);
		double climb = Math.max(0, Mth.sin(-getXRot() * Mth.DEG_TO_RAD));
		return flat / (1 + climb * (CLIMB_DRAG + CLIMB_WEIGHT_DRAG * load));
	}

	/** Open water on both sides. Without this the oxen would also refuse natural ground above an underground lake. */
	private static boolean isWalkway(ServerLevel level, Vec3 at, Vec3 way) {
		Vec3 side = new Vec3(-way.z, 0, way.x).normalize();
		return openWater(level, at, side) && openWater(level, at, side.scale(-1));
	}

	private static boolean openWater(ServerLevel level, Vec3 at, Vec3 side) {
		for (int i = 1; i <= WALKWAY_WIDTH; i++) {
			BlockPos.MutableBlockPos pos = BlockPos.containing(at.add(side.scale(i))).mutable();
			for (int down = 0; down < 16 && level.getBlockState(pos).isAir(); down++) pos.move(Direction.DOWN);
			if (level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos.below()).is(FluidTags.WATER)) return true;
		}
		return false;
	}

	/** Three blocks wide and made of something crafted. Loose dirt or a single row of planks won't do. */
	private static boolean properBridge(ServerLevel level, Vec3 at, Vec3 way) {
		Vec3 side = new Vec3(-way.z, 0, way.x).normalize();
		for (int i = -1; i <= 1; i++) {
			BlockPos pos = BlockPos.containing(at.add(side.scale(i)).subtract(0, 0.1, 0));
			BlockState state = level.getBlockState(pos);
			boolean crafted = state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS) || state.is(BlockTags.STAIRS) || state.is(BlockTags.LOGS)
					|| state.is(BlockTags.STONE_BRICKS) || state.is(Blocks.BRICKS);
			boolean bank = !state.getCollisionShape(level, pos).isEmpty() && !Trail.overWater(level, pos);
			if (!crafted && !bank) return false;
		}
		return true;
	}

	/** Finds what stands in a slice across the trail. Leaves and plants don't matter, and the wheels climb over anything one block high. */
	private static void findBlocks(ServerLevel level, Vec3 at, Vec3 way, Set<BlockPos> found) {
		double length = way.horizontalDistance();
		if (length < 0.01) return;
		Vec3 side = new Vec3(-way.z / length, 0, way.x / length);
		for (int i = -2; i <= 2; i++) {
			Vec3 spot = at.add(side.scale(i * HALF_WIDTH / 2));
			for (int y = Mth.floor(at.y); y < at.y + CLEAR_TO; y++) {
				BlockPos pos = BlockPos.containing(spot.x, y, spot.z);
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.is(BlockTags.LEAVES)) continue;
				VoxelShape shape = state.getCollisionShape(level, pos);
				boolean ground = state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE);
				if (shape.isEmpty() || y + shape.max(Direction.Axis.Y) <= at.y + (ground ? CLEAR_FROM_GROUND : CLEAR_FROM) || y + shape.min(Direction.Axis.Y) >= at.y + CLEAR_TO) continue;
				found.add(pos);
			}
		}
	}

	private void light(List<BlockPos> blocks) {
		if (!blocks.equals(inTheWay())) setAttached(Wagons.IN_THE_WAY, blocks);
	}

	public List<BlockPos> inTheWay() {
		return getAttachedOrElse(Wagons.IN_THE_WAY, List.of());
	}

	private void roll(double distance) {
		double left = distance;
		boolean deep = isAfloat();
		while (left > 0 && !trail.steps.isEmpty()) {
			Trail.Step next = trail.steps.getFirst();
			double length = next.pos().subtract(onTrail).horizontalDistance();
			if (length > left) {
				onTrail = onTrail.lerp(next.pos(), left / length);
				break;
			}
			left -= length;
			behind.addFirst(onTrail);
			if (behind.size() > 16) behind.removeLast();
			onTrail = next.pos();
			deep = next.kind() == Trail.Kind.DEEP_WATER;
			trail.steps.removeFirst();
		}
		setAfloat(deep);
		if (deep) {
			raftLeft = RAFT_LASTS;
		} else if (raftLeft > 0) {
			raftLeft = Math.max(0, raftLeft - distance);
		}

		Vec3 front = along(ahead(), HALF_LENGTH);
		Vec3 back = along(behind, HALF_LENGTH);
		Vec3 middle = onTrail.add(along(ahead(), HALF_LENGTH / 2)).add(along(behind, HALF_LENGTH / 2)).add(front).add(back).scale(0.2);
		setPos(middle);
		Vec3 facing = front.subtract(back);
		if (facing.horizontalDistance() > 0.2) {
			float yaw = (float) (Mth.atan2(facing.z, facing.x) * Mth.RAD_TO_DEG) - 90;
			float pitch = (float) (-Mth.atan2(facing.y, facing.horizontalDistance()) * Mth.RAD_TO_DEG);
			setRot(Mth.approachDegrees(getYRot(), yaw, 4), Mth.approach(getXRot(), pitch, 3));
		}

		// The oxen walk their own part of the trail, ahead of the wagon.
		Vec3 oxen = along(ahead(), OXEN);
		if (swimming(OXEN)) oxen = oxen.add(0, -SWIM_DEPTH, 0);
		Vec3 pull = oxen.subtract(middle.add(Vec3.directionFromRotation(0, getYRot()).scale(HITCH)));
		if (pull.horizontalDistance() > 0.2) {
			float yaw = (float) (Mth.atan2(pull.z, pull.x) * Mth.RAD_TO_DEG) - 90;
			float pitch = (float) (-Mth.atan2(pull.y, OXEN - HITCH) * Mth.RAD_TO_DEG);
			entityData.set(OXEN_YAW, Mth.approachDegrees(entityData.get(OXEN_YAW), yaw, 6));
			entityData.set(OXEN_PITCH, Mth.approach(entityData.get(OXEN_PITCH), pitch, 3));
		}

		sinceCreak += distance;
		if (sinceCreak > 2) {
			sinceCreak = 0;
			playSound(deep ? SoundEvents.BOAT_PADDLE_WATER : SoundEvents.HORSE_STEP_WOOD, 0.4F, 0.6F + random.nextFloat() * 0.1F);
		}
	}

	private boolean swimming(double distance) {
		double length = 0;
		Vec3 from = onTrail;
		for (Trail.Step step : trail.steps) {
			length += step.pos().subtract(from).horizontalDistance();
			if (length >= distance) return step.kind() == Trail.Kind.DEEP_WATER;
			from = step.pos();
		}
		return false;
	}

	private List<Vec3> ahead() {
		List<Vec3> points = new ArrayList<>();
		for (int i = 0; i < Math.min(24, trail.steps.size()); i++) points.add(trail.steps.get(i).pos());
		return points;
	}

	/** The point this far along a line that starts at the wagon, or the end of the line if it is shorter. */
	private Vec3 along(Iterable<Vec3> line, double distance) {
		Vec3 from = onTrail;
		for (Vec3 to : line) {
			double length = to.subtract(from).horizontalDistance();
			if (length >= distance) return from.lerp(to, distance / length);
			distance -= length;
			from = to;
		}
		return from;
	}

	private boolean raftReady() {
		return logs >= RAFT_LOGS && string >= RAFT_STRING;
	}

	private void buildRaft() {
		logs = 0;
		string = 0;
		raftLeft = RAFT_LASTS;
		playSound(SoundEvents.ITEM_FRAME_PLACE, 1, 0.8F);
	}

	/** Tells players when they walk into the camp, and when they leave its safety. */
	private void tellCampers(ServerLevel level, WagonData data) {
		if (!data.camped()) {
			inCamp.clear();
			return;
		}
		for (ServerPlayer player : level.players()) {
			boolean inside = Camp.protects(player);
			boolean changed = inside ? inCamp.add(player.getUUID()) : inCamp.remove(player.getUUID());
			if (changed) player.sendOverlayMessage(Component.translatable(inside ? "message.familyworld.camp.enter" : "message.familyworld.camp.leave"));
		}
	}

	private void tellWhy(ServerPlayer player) {
		if (distanceToSqr(player) > 48 * 48) return;
		if (status == Status.OVER_WATER) player.sendOverlayMessage(Component.translatable("message.familyworld.wagon.over_water"));
		if (status == Status.IN_THE_WAY) player.sendOverlayMessage(Component.translatable("message.familyworld.wagon.in_the_way", inTheWay().size()));
		if (status == Status.NO_WAY) player.sendOverlayMessage(Component.translatable("message.familyworld.wagon.no_way"));
		if (status == Status.NEEDS_RAFT) player.sendOverlayMessage(raftProgress());
	}

	private Component raftProgress() {
		return raftReady() ? Component.translatable("message.familyworld.wagon.raft_ready")
				: Component.translatable("message.familyworld.wagon.needs_raft", logs, RAFT_LOGS, string, RAFT_STRING);
	}

	/** Opens the wagon's menu, whatever the player is holding. */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer server && ServerPlayNetworking.canSend(server, OpenWagonPayload.TYPE)) {
			updateView(server.level(), WagonData.get(server.level().getServer()));
			ServerPlayNetworking.send(server, new OpenWagonPayload(getId()));
		}
		return InteractionResult.SUCCESS;
	}

	/** Does what a button in the menu says. */
	public void act(ServerPlayer player, Action action) {
		if (isRemoved() || !player.isAlive() || player.isSpectator() || player.level() != level() || !player.position().closerThan(position(), MENU_DISTANCE)) return;
		ServerLevel level = player.level();
		WagonData data = WagonData.get(level.getServer());
		switch (action) {
			case STORAGE -> Camp.openShared(player);
			case RAFT -> addToRaft(player, data);
			case REST -> {
				if (leader == null || isAfloat()) return;
				setLeader(null);
				status = Status.PARKED;
				tellAll(Component.translatable("message.familyworld.wagon.resting", player.getDisplayName()));
			}
			case CAMP -> {
				if (!data.camped()) makeCamp(player, data);
			}
			case MOVE -> {
				if (asker == null) {
					if (player.getUUID().equals(leader)) return;
					asker = player.getUUID();
					voteEnds = level.getGameTime() + VOTE_TIME;
				}
				boolean asks = yes.isEmpty();
				no.remove(player.getUUID());
				yes.add(player.getUUID());
				if (countVotes(level, data) && asks) tellAll(Component.translatable("message.familyworld.wagon.vote", player.getDisplayName(), VOTE_TIME / 20));
			}
			case STAY -> {
				if (asker == null) return;
				yes.remove(player.getUUID());
				no.add(player.getUUID());
				// The one who asked can also take it back.
				if (player.getUUID().equals(asker)) endVote("message.familyworld.wagon.vote_stopped");
				else countVotes(level, data);
			}
		}
		updateView(level, data);
	}

	/** Takes what the raft still needs from the player, and then from the storage. */
	private void addToRaft(ServerPlayer player, WagonData data) {
		int before = logs + string;
		for (Container from : List.of(player.getInventory(), data.shared)) {
			logs += take(from, LOG, RAFT_LOGS - logs);
			string += take(from, STRING, RAFT_STRING - string);
		}
		if (logs + string > before) playSound(SoundEvents.ITEM_FRAME_PLACE, 0.7F, 1);
	}

	private static int take(Container from, Predicate<ItemStack> wanted, int most) {
		int taken = 0;
		for (int slot = 0; slot < from.getContainerSize() && taken < most; slot++) {
			if (wanted.test(from.getItem(slot))) taken += from.removeItem(slot, most - taken).getCount();
		}
		return taken;
	}

	public static int count(Container in, Predicate<ItemStack> wanted) {
		int count = 0;
		for (int slot = 0; slot < in.getContainerSize(); slot++) {
			if (wanted.test(in.getItem(slot))) count += in.getItem(slot).getCount();
		}
		return count;
	}

	/** Keeps what was set aside for a raft when this wagon takes the place of another. */
	void takeRaftFrom(Wagon old) {
		logs = old.logs;
		string = old.string;
	}

	private void makeCamp(ServerPlayer player, WagonData data) {
		data.setPlace(new WagonData.Place(position(), getYRot()));
		if (isAfloat() || !Camp.setUp(player.level(), data)) {
			player.sendOverlayMessage(Component.translatable("message.familyworld.camp.no_room"));
			return;
		}
		setLeader(null);
		clearVote();
		// This message already says the camp is safe.
		for (ServerPlayer other : player.level().players()) if (Camp.protects(other)) inCamp.add(other.getUUID());
		tellAll(Component.translatable("message.familyworld.camp.set_up", player.getDisplayName()));
	}

	/** More than half of the players near the wagon. Leaving camp takes at least two, unless {@code /wagon solo} allows one. */
	private static int votesNeeded(WagonData data, int party) {
		if (data.solo()) return 1;
		return Math.max(data.camped() ? 2 : 1, party / 2 + 1);
	}

	private List<UUID> party(ServerLevel level) {
		return level.getPlayers(p -> p.isAlive() && !p.isSpectator() && p.position().closerThan(position(), PARTY_DISTANCE)).stream().map(Entity::getUUID).toList();
	}

	/** Moves the wagon or ends the vote once it is decided. Returns whether the vote is still going on. */
	private boolean countVotes(ServerLevel level, WagonData data) {
		if (asker == null) return false;
		List<UUID> party = party(level);
		int needed = votesNeeded(data, party.size());
		long agree = yes.stream().filter(party::contains).count();
		long against = no.stream().filter(party::contains).count();
		if (!party.contains(asker)) {
			endVote("message.familyworld.wagon.vote_stopped");
		} else if (agree >= needed) {
			ServerPlayer leads = (ServerPlayer) level.getPlayerByUUID(asker);
			boolean camped = data.camped();
			clearVote();
			if (camped) Camp.packUp(level, data);
			setLeader(leads);
			playSound(SoundEvents.ITEM_FRAME_PLACE, 1, 0.8F);
			tellAll(Component.translatable(camped ? "message.familyworld.camp.packed_up" : "message.familyworld.wagon.follows", leads.getDisplayName()));
		} else if (against > 0 && Math.max(party.size(), needed) - against < needed || level.getGameTime() >= voteEnds) {
			endVote("message.familyworld.wagon.vote_failed");
		}
		return asker != null;
	}

	private void endVote(String message) {
		clearVote();
		tellAll(Component.translatable(message));
	}

	private void clearVote() {
		asker = null;
		yes.clear();
		no.clear();
	}

	private void updateView(ServerLevel level, WagonData data) {
		ServerPlayer leads = leader != null && level.getPlayerByUUID(leader) instanceof ServerPlayer found ? found : null;
		ServerPlayer asks = asker != null && level.getPlayerByUUID(asker) instanceof ServerPlayer found ? found : null;
		Optional<WagonView.Vote> vote = asks == null ? Optional.empty()
				: Optional.of(new WagonView.Vote(asks.getPlainTextName(), List.copyOf(yes), List.copyOf(no), votesNeeded(data, party(level).size()), voteEnds));
		WagonView view = new WagonView(status, data.camped(), Optional.ofNullable(leader), leads == null ? "" : leads.getPlainTextName(), (int) Math.round(data.load() * 100),
				logs, string, count(data.shared, LOG), count(data.shared, STRING), vote);
		if (!view.equals(view())) setAttached(Wagons.VIEW, view);
	}

	/** What the menu shows, which players near the wagon also know. */
	public WagonView view() {
		return getAttachedOrElse(Wagons.VIEW, WagonView.EMPTY);
	}

	private void tellAll(Component message) {
		if (level() instanceof ServerLevel level) level.getServer().getPlayerList().broadcastSystemMessage(message, false);
	}

	public void setLeader(@Nullable ServerPlayer player) {
		leader = player == null ? null : player.getUUID();
		trail.restart(false);
		behind.clear();
		behind.add((onTrail == null ? position() : onTrail).subtract(Vec3.directionFromRotation(0, getYRot()).scale(HALF_LENGTH * 2)));
	}

	public Status status() {
		return status;
	}

	public boolean isAfloat() {
		return entityData.get(AFLOAT);
	}

	private void setAfloat(boolean afloat) {
		entityData.set(AFLOAT, afloat);
	}

	public float wheels(float partialTicks) {
		return Mth.lerp(partialTicks, oldWheels, wheels);
	}

	/** Which way the oxen face and how far they are up or down from the wagon, in degrees. */
	public float oxenYaw(float partialTicks) {
		return Mth.rotLerp(partialTicks, oldOxenYaw, oxenYaw);
	}

	public float oxenPitch(float partialTicks) {
		return Mth.lerp(partialTicks, oldOxenPitch, oxenPitch);
	}

	/** Puts the wagon down facing this way, with the oxen straight ahead. */
	void place(Vec3 at, float yaw) {
		snapTo(at, yaw, 0);
		entityData.set(OXEN_YAW, yaw);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(AFLOAT, false);
		builder.define(OXEN_YAW, 0F);
		builder.define(OXEN_PITCH, 0F);
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** The wagon and its camp stay in the overworld. */
	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	/** Nothing breaks the wagon. {@code /wagon remove} takes it away. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.storeNullable("leader", UUIDUtil.CODEC, leader);
		output.storeNullable("on_trail", Vec3.CODEC, onTrail);
		output.store("trail", Trail.Step.CODEC.listOf(), trail.steps);
		output.putBoolean("trail_broken", trail.broken());
		output.putBoolean("afloat", isAfloat());
		output.putDouble("raft_left", raftLeft);
		output.putFloat("oxen_yaw", entityData.get(OXEN_YAW));
		output.putFloat("oxen_pitch", entityData.get(OXEN_PITCH));
		output.putInt("logs", logs);
		output.putInt("string", string);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		leader = input.read("leader", UUIDUtil.CODEC).orElse(null);
		onTrail = input.read("on_trail", Vec3.CODEC).orElse(null);
		trail.load(input.read("trail", Trail.Step.CODEC.listOf()).orElse(List.of()), input.getBooleanOr("trail_broken", false));
		setAfloat(input.getBooleanOr("afloat", false));
		raftLeft = input.getDoubleOr("raft_left", 0);
		entityData.set(OXEN_YAW, input.getFloatOr("oxen_yaw", getYRot()));
		entityData.set(OXEN_PITCH, input.getFloatOr("oxen_pitch", 0));
		logs = input.getIntOr("logs", 0);
		string = input.getIntOr("string", 0);
	}
}
