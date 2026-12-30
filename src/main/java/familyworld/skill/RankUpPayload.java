package familyworld.skill;

import familyworld.FamilyWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by a client when its player presses a rank up button. The server checks that they are ready. */
public record RankUpPayload(String skill) implements CustomPacketPayload {
	public static final Type<RankUpPayload> TYPE = new Type<>(FamilyWorld.id("rank_up"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RankUpPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(64), RankUpPayload::skill, RankUpPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
