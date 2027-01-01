package familyworld.wagon;

import familyworld.FamilyWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by the server to open the wagon's menu for a player who right-clicked it. */
public record OpenWagonPayload(int wagon) implements CustomPacketPayload {
	public static final Type<OpenWagonPayload> TYPE = new Type<>(FamilyWorld.id("open_wagon"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenWagonPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, OpenWagonPayload::wagon, OpenWagonPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
