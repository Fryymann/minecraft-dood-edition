package familyworld.wagon;

import familyworld.FamilyWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by a client when its player presses a button in the wagon's menu. The server checks that they are close enough. */
public record WagonActionPayload(int wagon, Wagon.Action action) implements CustomPacketPayload {
	public static final Type<WagonActionPayload> TYPE = new Type<>(FamilyWorld.id("wagon_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WagonActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, WagonActionPayload::wagon,
			ByteBufCodecs.idMapper(i -> Wagon.Action.values()[i], Wagon.Action::ordinal), WagonActionPayload::action,
			WagonActionPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
