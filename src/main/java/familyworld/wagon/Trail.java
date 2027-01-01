package familyworld.wagon;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The ground the leader walked over that the wagon still has to cover, nearest first. The wagon never looks for its own
 * way: where a player could walk, it can roll. When the leader goes somewhere a wagon can't, such as down a cliff or up a
 * ladder, the trail ends there until they come back to it.
 */
final class Trail {
	/** The highest step the wagon climbs, and the longest drop it rolls down, in blocks. */
	static final double MAX_CLIMB = 2.1;
	static final double MAX_DROP = 3.1;
	/** Water deeper than this needs a raft. */
	static final double WADING_DEPTH = 1.2;

	private static final double SPACING = 0.5;
	/** The widest hole the wagon bumps across, in blocks. */
	private static final double MAX_GAP = 2.5;
	/** How close the leader has to come to lead again: to the middle of the wagon, or to the trail ahead of it. */
	private static final double REJOIN_WAGON = 9;
	private static final double REJOIN_TRAIL = 4;
	private static final double PASS_WAGON = 3.5;
	/** A walkway this thin with water below it doesn't hold the wagon. */
	private static final int THIN = 3;
	private static final int LOOK_FOR_WATER = 16;
	/** Half a kilometre. Past this the leader has left the wagon behind. */
	private static final int MAX_STEPS = 1000;
	private static final int LOOK_DOWN = 5;
	private static final double HALF_PLAYER = 0.29;

	enum Kind {
		LAND, DEEP_WATER,
		/** Thin ground with deep water under it. The oxen only step on it if it is a proper bridge. */
		OVER_WATER
	}

	/** A place on the ground, or on the surface of deep water. */
	record Step(Vec3 pos, Kind kind) {
		static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
				Vec3.CODEC.fieldOf("pos").forGetter(Step::pos),
				Codec.intRange(0, Kind.values().length - 1).xmap(k -> Kind.values()[k], Kind::ordinal).fieldOf("kind").forGetter(Step::kind)).apply(i, Step::new));
	}

	final List<Step> steps = new ArrayList<>();
	private boolean broken;

	void restart(boolean broken) {
		steps.clear();
		this.broken = broken;
	}

	void load(List<Step> saved, boolean broken) {
		restart(broken);
		steps.addAll(saved);
	}

	/** Whether the leader went somewhere the wagon can't follow. */
	boolean broken() {
		return broken;
	}

	/**
	 * Called every tick with where the wagon is and who it follows.
	 * While the leader is clearing blocks, the trail past those blocks is kept, so they stay lit up.
	 */
	void follow(Vec3 wagon, Entity leader, boolean clearing) {
		Step here = ground(leader.level(), leader.position());
		if (broken) {
			if (here != null) rejoin(leader.level(), wagon, here);
			return;
		}
		Vec3 last = steps.isEmpty() ? wagon : steps.getLast().pos;
		if (here == null) {
			// Up in the air. That is fine for a jump, but not for flying off.
			broken = last.subtract(leader.position()).horizontalDistance() > MAX_GAP;
			return;
		}
		double moved = here.pos.subtract(last).horizontalDistance();
		if (steps.isEmpty()) {
			// The leader starts from beside the wagon, so the first stretch is a straight line.
			if (moved >= SPACING) broken = moved > REJOIN_WAGON || !connect(leader.level(), wagon, here);
			return;
		}
		if (moved < SPACING) return;
		if (moved > MAX_GAP || !passable(last, here.pos) || steps.size() >= MAX_STEPS) {
			broken = true;
			return;
		}
		if (!clearing && steps.size() > 5) {
			// Walking back past the wagon starts a new way from there.
			if (near(wagon, here.pos, PASS_WAGON, 1.5)) {
				List<Step> old = List.copyOf(steps);
				steps.clear();
				if (connect(leader.level(), wagon, here)) return;
				steps.addAll(old);
			}
			cutLoop(here);
		}
		steps.add(here);
	}

	private static boolean passable(Vec3 from, Vec3 to) {
		double climb = to.y - from.y;
		return climb <= MAX_CLIMB && climb >= -MAX_DROP;
	}

	/** Adds steps over the ground in a straight line, or adds nothing if a wagon can't go there. */
	private boolean connect(Level level, Vec3 from, Step to) {
		List<Step> line = new ArrayList<>();
		int count = Math.max(1, (int) (to.pos.subtract(from).horizontalDistance() / SPACING));
		Vec3 last = from;
		for (int i = 1; i <= count; i++) {
			Vec3 flat = from.lerp(to.pos, (double) i / count);
			Step step = i == count ? to : ground(level, new Vec3(flat.x, last.y + 1, flat.z));
			if (step == null || !passable(last, step.pos)) return false;
			line.add(step);
			last = step.pos;
		}
		return steps.addAll(line);
	}

	/** When the leader crosses their own path, the wagon skips the detour. */
	private void cutLoop(Step here) {
		for (int i = 0; i < steps.size() - 5; i++) {
			if (near(steps.get(i).pos, here.pos, 1, 1.2)) {
				steps.subList(i + 1, steps.size()).clear();
				return;
			}
		}
	}

	private void rejoin(Level level, Vec3 wagon, Step here) {
		for (int i = steps.size() - 1; i >= -1; i--) {
			Vec3 from = i < 0 ? wagon : steps.get(i).pos;
			if (!near(from, here.pos, i < 0 ? REJOIN_WAGON : REJOIN_TRAIL, 2.5)) continue;
			List<Step> before = new ArrayList<>(steps.subList(0, i + 1));
			steps.clear();
			boolean joined = connect(level, from, here);
			if (joined) {
				steps.addAll(0, before);
				broken = false;
				return;
			}
			steps.addAll(before);
			return;
		}
	}

	private static boolean near(Vec3 a, Vec3 b, double distance, double height) {
		return Math.abs(a.y - b.y) <= height && a.subtract(b).horizontalDistanceSqr() <= distance * distance;
	}

	/** The highest ground under a player at this spot, or null if there is none close below. Checks the corners too, for a player standing on an edge. */
	static @Nullable Step ground(Level level, Vec3 feet) {
		Step best = null;
		for (int corner = 0; corner < 5; corner++) {
			double x = feet.x + (corner == 0 ? 0 : (corner & 1) == 0 ? HALF_PLAYER : -HALF_PLAYER);
			double z = feet.z + (corner == 0 ? 0 : corner <= 2 ? HALF_PLAYER : -HALF_PLAYER);
			Step step = column(level, x, feet.y, z);
			if (step != null && (best == null || step.pos.y > best.pos.y)) best = step;
		}
		return best == null ? null : new Step(new Vec3(feet.x, best.pos.y, feet.z), best.kind);
	}

	private static @Nullable Step column(Level level, double x, double feetY, double z) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(x, feetY + 0.5, z).mutable();
		for (int i = 0; i <= LOOK_DOWN; i++, pos.move(Direction.DOWN)) {
			if (level.getFluidState(pos).is(FluidTags.WATER)) return water(level, x, z, pos);
			if (level.getFluidState(pos).is(FluidTags.LAVA)) return null;
			double top = top(level, pos);
			if (top <= feetY + 0.5) return new Step(new Vec3(x, top, z), overWater(level, pos) ? Kind.OVER_WATER : Kind.LAND);
		}
		return null;
	}

	private static Step water(Level level, double x, double z, BlockPos.MutableBlockPos pos) {
		BlockPos.MutableBlockPos above = pos.mutable().move(Direction.UP);
		while (level.getFluidState(above).is(FluidTags.WATER)) above.move(Direction.UP);
		above.move(Direction.DOWN);
		FluidState surface = level.getFluidState(above);
		double top = above.getY() + surface.getHeight(level, above);
		BlockPos.MutableBlockPos below = above.mutable();
		while (top - below.getY() < WADING_DEPTH + 1) {
			double bottom = top(level, below);
			if (bottom < Double.MAX_VALUE) {
				if (top - bottom <= WADING_DEPTH) return new Step(new Vec3(x, bottom, z), Kind.LAND);
				break;
			}
			below.move(Direction.DOWN);
		}
		return new Step(new Vec3(x, top, z), Kind.DEEP_WATER);
	}

	/** Whether this block is thin ground with deep water under it. Natural ice is fine, or frozen rivers would have no way across. */
	static boolean overWater(Level level, BlockPos top) {
		if (level.getBlockState(top).is(BlockTags.ICE)) return false;
		BlockPos.MutableBlockPos pos = top.mutable();
		int solid = 0;
		for (int i = 0; i < LOOK_FOR_WATER; i++, pos.move(Direction.DOWN)) {
			if (level.getFluidState(pos).is(FluidTags.WATER)) return level.getFluidState(pos.below()).is(FluidTags.WATER);
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && ++solid > THIN) return false;
		}
		return false;
	}

	/** The top of the solid part of a block, or a huge number if there is nothing to stand on. */
	private static double top(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(Blocks.LILY_PAD)) return Double.MAX_VALUE;
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() ? Double.MAX_VALUE : pos.getY() + shape.max(Direction.Axis.Y);
	}
}
