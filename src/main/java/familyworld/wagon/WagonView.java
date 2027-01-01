package familyworld.wagon;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What the wagon's menu shows. Sent to every player near the wagon when it changes.
 *
 * @param leaderName who the wagon follows, or empty when they are away or there is nobody
 * @param load how full the storage is, in percent
 * @param logs logs already set aside for the raft
 * @param storedLogs logs in the storage, which the raft can also use
 */
public record WagonView(Wagon.Status status, boolean camped, Optional<UUID> leader, String leaderName, int load,
		int logs, int string, int storedLogs, int storedString, Optional<Vote> vote) {
	static final WagonView EMPTY = new WagonView(Wagon.Status.PARKED, false, Optional.empty(), "", 0, 0, 0, 0, 0, Optional.empty());

	/** A vote to move the wagon, which then follows the player who asked. {@code ends} is in game time. */
	public record Vote(String asker, List<UUID> yes, List<UUID> no, int needed, long ends) {
		private static final StreamCodec<RegistryFriendlyByteBuf, List<UUID>> PLAYERS =
				UUIDUtil.STREAM_CODEC.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());
		static final StreamCodec<RegistryFriendlyByteBuf, Vote> CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, Vote::asker, PLAYERS, Vote::yes, PLAYERS, Vote::no,
				ByteBufCodecs.VAR_INT, Vote::needed, ByteBufCodecs.VAR_LONG, Vote::ends, Vote::new);
	}

	static final StreamCodec<RegistryFriendlyByteBuf, WagonView> CODEC = StreamCodec.composite(
			ByteBufCodecs.idMapper(i -> Wagon.Status.values()[i], Wagon.Status::ordinal), WagonView::status,
			ByteBufCodecs.BOOL, WagonView::camped,
			ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), WagonView::leader,
			ByteBufCodecs.STRING_UTF8, WagonView::leaderName,
			ByteBufCodecs.VAR_INT, WagonView::load,
			ByteBufCodecs.VAR_INT, WagonView::logs,
			ByteBufCodecs.VAR_INT, WagonView::string,
			ByteBufCodecs.VAR_INT, WagonView::storedLogs,
			ByteBufCodecs.VAR_INT, WagonView::storedString,
			ByteBufCodecs.optional(Vote.CODEC), WagonView::vote, WagonView::new);

	public boolean raftReady() {
		return logs >= Wagon.RAFT_LOGS && string >= Wagon.RAFT_STRING;
	}
}
