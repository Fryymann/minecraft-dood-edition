package familyworld.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** How far one player is in one skill. {@code xp} counts from the start of the current level. */
public record SkillProgress(int rank, int level, int xp) {
	public static final int MAX_RANK = 5;
	/** Reaching this level is what makes a player ready for the next rank. */
	public static final int MAX_LEVEL = 10;

	public static final SkillProgress START = new SkillProgress(1, 1, 0);

	public static final Codec<SkillProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("rank", 1).forGetter(SkillProgress::rank),
			Codec.INT.optionalFieldOf("level", 1).forGetter(SkillProgress::level),
			Codec.INT.optionalFieldOf("xp", 0).forGetter(SkillProgress::xp)
	).apply(i, SkillProgress::new));

	public static final StreamCodec<ByteBuf, SkillProgress> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, SkillProgress::rank,
			ByteBufCodecs.VAR_INT, SkillProgress::level,
			ByteBufCodecs.VAR_INT, SkillProgress::xp,
			SkillProgress::new);

	public SkillProgress {
		rank = Math.clamp(rank, 1, MAX_RANK);
		level = Math.clamp(level, 1, MAX_LEVEL);
		xp = level == MAX_LEVEL ? 0 : Math.max(0, xp);
	}

	public boolean isMaxLevel() {
		return level == MAX_LEVEL;
	}

	/** A value that starts at {@code first} on level 1 and moves evenly to {@code last} on level 10. */
	public double between(double first, double last) {
		return first + (last - first) * (level - 1) / (MAX_LEVEL - 1);
	}
}
