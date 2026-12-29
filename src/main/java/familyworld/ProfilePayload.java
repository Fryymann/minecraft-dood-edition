package familyworld;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by a client when it joins a world and when its player saves their profile. */
public record ProfilePayload(PlayerProfile profile) implements CustomPacketPayload {
	public static final Type<ProfilePayload> TYPE = new Type<>(FamilyWorld.id("profile"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ProfilePayload> CODEC =
			StreamCodec.composite(PlayerProfile.STREAM_CODEC, ProfilePayload::profile, ProfilePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
