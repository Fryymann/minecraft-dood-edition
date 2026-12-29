package familyworld.skill;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;

/** Everywhere one player has been: areas of 64 by 64 blocks in each dimension, and kinds of biome. Changed in place. */
final class Explored {
	private static final int AREA_BITS = 6;

	static final Codec<Explored> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Codec.LONG_STREAM).optionalFieldOf("areas", Map.of()).forGetter(Explored::saveAreas),
			Codec.STRING.listOf().optionalFieldOf("biomes", List.of()).forGetter(e -> List.copyOf(e.biomes))
	).apply(i, Explored::new));

	private final Map<String, LongOpenHashSet> areas = new HashMap<>();
	private final Set<String> biomes;

	Explored() {
		this.biomes = new HashSet<>();
	}

	private Explored(Map<String, LongStream> areas, List<String> biomes) {
		areas.forEach((dimension, set) -> this.areas.put(dimension, new LongOpenHashSet(set.toArray())));
		this.biomes = new HashSet<>(biomes);
	}

	private Map<String, LongStream> saveAreas() {
		Map<String, LongStream> saved = new HashMap<>();
		areas.forEach((dimension, set) -> saved.put(dimension, Arrays.stream(set.toLongArray())));
		return saved;
	}

	boolean isEmpty() {
		return areas.isEmpty();
	}

	/** Returns whether this is the player's first time there. */
	boolean addArea(String dimension, int blockX, int blockZ) {
		return areas.computeIfAbsent(dimension, d -> new LongOpenHashSet()).add(ChunkPos.pack(blockX >> AREA_BITS, blockZ >> AREA_BITS));
	}

	boolean addBiome(String biome) {
		return biomes.add(biome);
	}
}
