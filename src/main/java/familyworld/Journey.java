package familyworld;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.level.Level;

/** Tells every player's game that this is the journey's world. Only the server knows the seed. */
public final class Journey {
	private static final long SEED = 159;

	/** On the journey's overworld only. */
	private static final AttachmentType<Boolean> HERE = AttachmentRegistry.create(FamilyWorld.id("journey"),
			b -> b.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

	private Journey() { }

	static void initialize() {
		ServerLevelEvents.LOAD.register((server, level) -> {
			if (level.dimension() == Level.OVERWORLD && level.getSeed() == SEED) level.setAttached(HERE, true);
		});
	}

	public static boolean isHere(Level level) {
		return level.hasAttached(HERE);
	}
}
