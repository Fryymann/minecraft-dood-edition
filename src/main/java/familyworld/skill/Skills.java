package familyworld.skill;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;

import familyworld.FamilyWorld;
import familyworld.SuperModeSkill;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/** The list of skills, and the rules they all share: levelling, ranking up and saving. */
public final class Skills {
	public static final SuperModeSkill SUPER_MODE = new SuperModeSkill();
	public static final Wayfaring WAYFARING = new Wayfaring();

	/** In the order the skills screen shows them. */
	public static final List<Skill> ALL = List.of(SUPER_MODE, WAYFARING);

	/** Moving further than this in one second means a teleport, not travel. */
	private static final double TELEPORT_DISTANCE = 100;

	/**
	 * Progress by skill id, saved with the player. Everyone can see it, because ranks change how players look.
	 * The map is never changed in place, and skills this version doesn't know are kept.
	 */
	public static final AttachmentType<Map<String, SkillProgress>> PROGRESS = AttachmentRegistry.create(FamilyWorld.id("skills"),
			b -> b.persistent(Codec.unboundedMap(Codec.STRING, SkillProgress.CODEC)).copyOnDeath()
					.syncWith(ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, SkillProgress.STREAM_CODEC), AttachmentSyncPredicate.all()));

	private static final AttachmentType<Vec3> LAST_POSITION = AttachmentRegistry.create(FamilyWorld.id("last_position"));

	private Skills() { }

	public static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(RankUpPayload.TYPE, RankUpPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RankUpPayload.TYPE,
				(payload, context) -> byId(payload.skill()).ifPresent(skill -> rankUp(context.player(), skill)));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount % 20 == 0 && player.isAlive() && !player.isSpectator()) everySecond(player);
			}
		});
		// Coming back from the End makes a new player. Fabric moves the form over to it first, but nothing moves the boosts.
		Identifier afterCopying = FamilyWorld.id("after_copying");
		ServerPlayerEvents.AFTER_RESPAWN.addPhaseOrdering(Event.DEFAULT_PHASE, afterCopying);
		ServerPlayerEvents.AFTER_RESPAWN.register(afterCopying, (before, player, alive) -> ALL.forEach(skill -> skill.changed(player)));
	}

	public static Optional<Skill> byId(String id) {
		return ALL.stream().filter(skill -> skill.id().equals(id)).findFirst();
	}

	public static SkillProgress progress(Entity entity, Skill skill) {
		return entity.getAttachedOrElse(PROGRESS, Map.of()).getOrDefault(skill.id(), SkillProgress.START);
	}

	private static void everySecond(ServerPlayer player) {
		Vec3 now = player.position();
		Vec3 before = player.setAttached(LAST_POSITION, now);
		double moved = before == null ? 0 : before.subtract(now).horizontalDistance();
		if (moved > TELEPORT_DISTANCE) moved = 0;
		for (Skill skill : ALL) skill.everySecond(player, moved);
	}

	/** Gives points, and moves the player up as many levels as they are worth. Points stop at level 10. */
	public static void addXp(ServerPlayer player, Skill skill, int points) {
		SkillProgress before = progress(player, skill);
		if (before.isMaxLevel() || points <= 0) return;
		SkillProgress now = before;
		int xp = before.xp() + points;
		while (!now.isMaxLevel() && xp >= skill.xpToNextLevel(now)) {
			xp -= skill.xpToNextLevel(now);
			now = new SkillProgress(now.rank(), now.level() + 1, 0);
		}
		set(player, skill, new SkillProgress(now.rank(), now.level(), xp));
		if (now.level() == before.level()) return;

		sound(player, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.5F);
		player.sendOverlayMessage(Component.translatable("message.familyworld.level_up", skill.label(), now.level()).withStyle(ChatFormatting.GREEN));
		if (now.isMaxLevel()) {
			Item item = skill.rankUpItem(now.rank());
			player.sendSystemMessage((item == null
					? Component.translatable("message.familyworld.mastered", skill.label(), now.rank())
					: Component.translatable("message.familyworld.ready", skill.label(), now.rank() + 1, Component.translatable(item.getDescriptionId())))
					.withStyle(ChatFormatting.GOLD));
		}
	}

	/** Spends the rare find. Does nothing unless the player is ready and is carrying it. */
	public static boolean rankUp(ServerPlayer player, Skill skill) {
		SkillProgress progress = progress(player, skill);
		Item item = skill.rankUpItem(progress.rank());
		if (!player.isAlive() || player.isSpectator() || !progress.isMaxLevel() || item == null) return false;
		if (player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), false, 1, player.inventoryMenu.getCraftSlots()) == 0) return false;

		int rank = progress.rank() + 1;
		set(player, skill, new SkillProgress(rank, 1, 0));
		player.level().sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 1, player.getZ(), 60, 0.4, 0.8, 0.4, 0.15);
		sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 0.8F, 1.0F);
		// Everyone hears about it, so the whole team can celebrate.
		player.level().getServer().getPlayerList().broadcastSystemMessage(
				Component.translatable("message.familyworld.rank_up", player.getDisplayName(), rank, skill.label()).withStyle(ChatFormatting.GOLD), false);
		return true;
	}

	public static void set(ServerPlayer player, Skill skill, SkillProgress progress) {
		Map<String, SkillProgress> all = new HashMap<>(player.getAttachedOrElse(PROGRESS, Map.of()));
		SkillProgress before = all.put(skill.id(), progress);
		player.setAttached(PROGRESS, Map.copyOf(all));
		if (before == null || before.rank() != progress.rank() || before.level() != progress.level()) skill.changed(player);
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
