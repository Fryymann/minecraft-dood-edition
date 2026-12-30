package familyworld.skill;

import com.mojang.serialization.Codec;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Fuel for forms and special skills. Everyday skills never use it. */
public final class Energy {
	public static final float MAX = 100;
	/** How much comes back every second while nothing is using it. */
	private static final float REFILL_PER_SECOND = 1;
	/** Changes are sent to the player this often, in ticks. */
	private static final int STEP = 5;

	/** Saved with the player. A player without it is full. */
	public static final AttachmentType<Float> ENERGY = AttachmentRegistry.create(FamilyWorld.id("energy"),
			b -> b.persistent(Codec.FLOAT).copyOnDeath().syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.targetOnly()));

	/** Whatever is using energy asks for it here. */
	public interface User {
		/** Energy per second this player is using, or 0. */
		float usePerSecond(ServerPlayer player);

		void ranOut(ServerPlayer player);
	}

	private Energy() { }

	public static void initialize(User user) {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount % STEP == 0 && player.isAlive() && !player.isSpectator()) step(player, user);
			}
		});
	}

	private static void step(ServerPlayer player, User user) {
		float use = user.usePerSecond(player);
		float energy = get(player);
		set(player, energy + (use > 0 ? -use : refillPerSecond(player)) * STEP / 20);
		if (use > 0 && get(player) <= 0) user.ranOut(player);
	}

	/** Camps can raise this later. */
	private static float refillPerSecond(ServerPlayer player) {
		return REFILL_PER_SECOND;
	}

	public static float get(Entity entity) {
		return entity.getAttachedOrElse(ENERGY, MAX);
	}

	public static void set(ServerPlayer player, float value) {
		value = Math.clamp(value, 0, MAX);
		if (value != get(player)) player.setAttached(ENERGY, value);
	}
}
