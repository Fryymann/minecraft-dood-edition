package familyworld;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by a client when its player presses the transform key. The server decides what happens. */
public record TogglePayload() implements CustomPacketPayload {
	public static final TogglePayload INSTANCE = new TogglePayload();
	public static final Type<TogglePayload> TYPE = new Type<>(FamilyWorld.id("toggle_super_mode"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TogglePayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
