package familyworld;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Carries worlds and profiles saved by versions before 0.4.0 over to super mode's names.
 * This is the only place the old name may appear. Delete this class once everyone has played on 0.4.0 or newer.
 */
public final class OldSaves {
	private static final String FORM_NAME = "Super Saiyan";

	/** Whether the player could transform, before unlocks had tiers. */
	public static final AttachmentType<Boolean> UNLOCKED = AttachmentRegistry.create(FamilyWorld.id("saiyan_unlocked"),
			b -> b.persistent(Codec.BOOL).copyOnDeath());

	private OldSaves() { }

	static void initialize() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> upgrade(handler.getPlayer()));
	}

	public static void upgrade(ServerPlayer player) {
		Boolean unlocked = player.removeAttached(UNLOCKED);
		if (Boolean.TRUE.equals(unlocked) && !player.hasAttached(SuperMode.UNLOCKED_TIER)) {
			player.setAttached(SuperMode.UNLOCKED_TIER, 1);
		}
	}

	/** A form that still has the old starting name gets the new one. Names that players chose are kept. */
	static String formName(String saved) {
		return saved.equals(FORM_NAME) ? PlayerProfile.DEFAULT_NAME : saved;
	}
}
