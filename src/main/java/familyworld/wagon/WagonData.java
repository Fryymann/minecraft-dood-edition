package familyworld.wagon;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * Everything the world remembers about its one wagon, so it can be found, and nothing in it is lost, while the wagon itself
 * is far away and not loaded.
 */
final class WagonData extends SavedData {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Six rows shared by everyone, and one row for each player. */
	static final int SHARED_SLOTS = 54;
	static final int OWN_SLOTS = 9;
	/** How far away players can still use the storage, from the middle of the wagon. */
	private static final double REACH = 14;

	/** Where the wagon is and which way it faces. */
	record Place(Vec3 pos, float yaw) {
		static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
				Vec3.CODEC.fieldOf("pos").forGetter(Place::pos),
				Codec.FLOAT.fieldOf("yaw").forGetter(Place::yaw)).apply(i, Place::new));
	}

	private static final Codec<WagonData> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.optionalFieldOf("wagon").forGetter(d -> Optional.ofNullable(d.wagon)),
			Place.CODEC.optionalFieldOf("place").forGetter(d -> Optional.ofNullable(d.place)),
			BlockPos.CODEC.listOf().optionalFieldOf("camp", List.of()).forGetter(d -> d.camp),
			Codec.BOOL.optionalFieldOf("solo", false).forGetter(d -> d.solo),
			ItemStackWithSlot.CODEC.listOf().optionalFieldOf("shared", List.of()).forGetter(d -> d.shared.save()),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemStackWithSlot.CODEC.listOf()).optionalFieldOf("own", Map.of()).forGetter(WagonData::saveOwn)
	).apply(i, WagonData::new));
	private static final SavedDataType<WagonData> TYPE = new SavedDataType<>(FamilyWorld.id("wagon"), WagonData::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** The one real wagon. Any other removes itself. */
	private @Nullable UUID wagon;
	private @Nullable Place place;
	/** The blocks of the camp: the campfire, the barrel, and then the bedrolls. Empty while the wagon is on the road. */
	private List<BlockPos> camp = List.of();
	private boolean solo;
	final Storage shared = new Storage(SHARED_SLOTS, false);
	private final Map<UUID, Storage> own = new HashMap<>();

	private WagonData() { }

	private WagonData(Optional<UUID> wagon, Optional<Place> place, List<BlockPos> camp, boolean solo, List<ItemStackWithSlot> shared,
			Map<UUID, List<ItemStackWithSlot>> own) {
		this.wagon = wagon.orElse(null);
		this.place = place.orElse(null);
		this.camp = List.copyOf(camp);
		this.solo = solo;
		this.shared.load(shared);
		own.forEach((player, items) -> own(player).load(items));
	}

	static void initialize() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> recover(file(server)));
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> keepCopy(file(server)));
	}

	private static Path file(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATA).resolve(TYPE.id().getNamespace()).resolve(TYPE.id().getPath() + ".dat");
	}

	/**
	 * The game writes straight over the old file, so a power cut at that moment damages it. The game would then start with an
	 * empty wagon and save that over everyone's things. This brings back the copy from the save before instead.
	 */
	static void recover(Path file) {
		if (!Files.exists(file) || isWhole(file)) return;
		try {
			Files.move(file, file.resolveSibling(file.getFileName() + "_damaged"), StandardCopyOption.REPLACE_EXISTING);
			Path copy = copyOf(file);
			if (Files.exists(copy)) {
				Files.copy(copy, file);
				LOGGER.warn("The wagon's file {} was damaged, so the wagon is back to how it was one save earlier.", file);
			} else {
				LOGGER.error("The wagon's file {} was damaged and there is no copy, so the wagon starts out empty.", file);
			}
		} catch (IOException e) {
			// Better not to start than to save an empty wagon over the damaged one.
			throw new UncheckedIOException("Could not recover the wagon's file " + file, e);
		}
	}

	/** Called before each save, when the file still holds the last one. */
	static void keepCopy(Path file) {
		if (!Files.exists(file) || !isWhole(file)) return;
		try {
			Path part = file.resolveSibling(file.getFileName() + "_part");
			Files.copy(file, part, StandardCopyOption.REPLACE_EXISTING);
			Files.move(part, copyOf(file), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.warn("Could not copy the wagon's file {}", file, e);
		}
	}

	private static Path copyOf(Path file) {
		return file.resolveSibling(file.getFileName() + "_old");
	}

	private static boolean isWhole(Path file) {
		try {
			return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).contains("data");
		} catch (IOException | RuntimeException e) {
			return false;
		}
	}

	static WagonData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	private Map<UUID, List<ItemStackWithSlot>> saveOwn() {
		Map<UUID, List<ItemStackWithSlot>> saved = new HashMap<>();
		own.forEach((player, storage) -> {
			if (!storage.isEmpty()) saved.put(player, storage.save());
		});
		return saved;
	}

	@Nullable UUID wagon() {
		return wagon;
	}

	void setWagon(UUID wagon) {
		this.wagon = wagon;
		setDirty();
	}

	/** Where the wagon was last seen, or null if the world has none. */
	@Nullable Place place() {
		return place;
	}

	void setPlace(@Nullable Place place) {
		if (place == null ? this.place == null : place.equals(this.place)) return;
		this.place = place;
		setDirty();
	}

	List<BlockPos> camp() {
		return camp;
	}

	boolean camped() {
		return !camp.isEmpty();
	}

	void setCamp(List<BlockPos> camp) {
		this.camp = List.copyOf(camp);
		setDirty();
	}

	/** Whether one player may break camp without a second one. */
	boolean solo() {
		return solo;
	}

	void setSolo(boolean solo) {
		this.solo = solo;
		setDirty();
	}

	Storage own(UUID player) {
		return own.computeIfAbsent(player, p -> new Storage(OWN_SLOTS, true));
	}

	/** How full the shared storage is, from 0 to 1. This is what makes the wagon heavy. */
	double load() {
		double full = 0;
		for (ItemStack stack : shared.items) {
			if (!stack.isEmpty()) full += (double) stack.getCount() / stack.getMaxStackSize();
		}
		return Math.min(1, full / SHARED_SLOTS);
	}

	final class Storage extends SimpleContainer {
		private final boolean campOnly;

		private Storage(int slots, boolean campOnly) {
			super(slots);
			this.campOnly = campOnly;
		}

		private List<ItemStackWithSlot> save() {
			List<ItemStackWithSlot> saved = new ArrayList<>();
			for (int slot = 0; slot < items.size(); slot++) {
				if (!items.get(slot).isEmpty()) saved.add(new ItemStackWithSlot(slot, items.get(slot)));
			}
			return saved;
		}

		private void load(List<ItemStackWithSlot> saved) {
			for (ItemStackWithSlot item : saved) {
				if (item.isValidInContainer(items.size())) items.set(item.slot(), item.stack());
			}
		}

		@Override
		public void setChanged() {
			setDirty();
		}

		/** The fuller the wagon, the slower it is, so tell the player who just packed it. */
		@Override
		public void stopOpen(ContainerUser user) {
			if (this == shared && user instanceof ServerPlayer player) {
				player.sendOverlayMessage(Component.translatable("message.familyworld.wagon.load", Math.round(WagonData.this.load() * 100)));
			}
		}

		@Override
		public boolean stillValid(Player player) {
			return place != null && (camped() || !campOnly) && player.level().dimension() == Level.OVERWORLD
					&& player.position().closerThan(place.pos, REACH);
		}
	}
}
