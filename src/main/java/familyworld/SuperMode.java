package familyworld;

import java.util.List;
import java.util.function.ToDoubleFunction;

import com.mojang.serialization.Codec;

import familyworld.skill.Energy;
import familyworld.skill.SkillProgress;
import familyworld.skill.Skills;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Super mode rules. All of this runs on the server; clients only read {@link #FORM}. */
public final class SuperMode {
	public static final int BASE = 0;
	public static final int CHARGING = 1;
	/** Super mode, the first tier. Higher tiers can take the numbers after it. */
	public static final int SUPER = 2;

	/** How long the power-up lasts before the transformation, in ticks (20 = one second). */
	public static final int CHARGE_TICKS = 40;

	private static final int ANNOUNCE_DISTANCE = 64;

	/** Current form, visible to every player nearby. Resets on death and on leaving the world. */
	public static final AttachmentType<Integer> FORM = AttachmentRegistry.create(FamilyWorld.id("super_mode_form"),
			b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));

	/** The highest super mode tier this player may use: 0 is none, 1 is super mode. Saved with the player. */
	public static final AttachmentType<Integer> UNLOCKED_TIER = AttachmentRegistry.create(FamilyWorld.id("super_mode_tier"),
			b -> b.persistent(Codec.INT).copyOnDeath());

	private static final AttachmentType<Integer> CHARGE = AttachmentRegistry.create(FamilyWorld.id("super_mode_charge"));

	private record Boost(Holder<Attribute> attribute, Operation operation, ToDoubleFunction<SkillProgress> amount) { }

	/** What super mode changes. The numbers for each rank are in {@link SuperModeSkill}. */
	private static final List<Boost> BOOSTS = List.of(
			new Boost(Attributes.ATTACK_DAMAGE, Operation.ADD_MULTIPLIED_TOTAL, progress -> SuperModeSkill.damage(progress) - 1),
			new Boost(Attributes.MOVEMENT_SPEED, Operation.ADD_MULTIPLIED_BASE, SuperModeSkill::speed),
			new Boost(Attributes.JUMP_STRENGTH, Operation.ADD_MULTIPLIED_BASE, SuperModeSkill::jump),
			new Boost(Attributes.SAFE_FALL_DISTANCE, Operation.ADD_VALUE, SuperModeSkill::safeFall),
			new Boost(Attributes.KNOCKBACK_RESISTANCE, Operation.ADD_VALUE, SuperModeSkill::knockback));

	/** Energy needed to start transforming, so the form doesn't drop again right away. */
	public static final float ENERGY_TO_START = 20;

	/** Super mode runs on energy, and drops when it is gone. */
	private static final Energy.User ENERGY_USE = new Energy.User() {
		@Override
		public float usePerSecond(ServerPlayer player) {
			return form(player) == SUPER ? (float) SuperModeSkill.energyPerSecond(Skills.progress(player, Skills.SUPER_MODE)) : 0;
		}

		@Override
		public void ranOut(ServerPlayer player) {
			powerDown(player);
			player.sendOverlayMessage(Component.translatable("message.familyworld.out_of_energy"));
		}
	};

	private SuperMode() { }

	static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(TogglePayload.TYPE, TogglePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TogglePayload.TYPE, (payload, context) -> toggle(context.player()));
		PayloadTypeRegistry.serverboundPlay().register(ProfilePayload.TYPE, ProfilePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ProfilePayload.TYPE,
				(payload, context) -> context.player().setAttached(PlayerProfile.ATTACHMENT, payload.profile()));
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(SuperMode::tick));
		Energy.initialize(ENERGY_USE);
	}

	public static int form(net.minecraft.world.entity.Entity entity) {
		return entity.getAttachedOrElse(FORM, BASE);
	}

	/** The person hosting a single-player or LAN world can always transform. Everyone else needs /supermode grant. */
	public static boolean canTransform(ServerPlayer player) {
		return player.getAttachedOrElse(UNLOCKED_TIER, 0) >= 1
				|| player.level().getServer().isSingleplayerOwner(player.nameAndId());
	}

	public static void toggle(ServerPlayer player) {
		if (form(player) != BASE) {
			powerDown(player);
		} else if (!canTransform(player)) {
			player.sendSystemMessage(Component.translatable("message.familyworld.locked"));
		} else if (Energy.get(player) < ENERGY_TO_START) {
			player.sendOverlayMessage(Component.translatable("message.familyworld.low_energy"));
		} else if (player.isAlive() && !player.isSpectator()) {
			player.setAttached(CHARGE, 0);
			player.setAttached(FORM, CHARGING);
			sound(player, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.4F);
		}
	}

	public static void powerDown(ServerPlayer player) {
		if (form(player) == BASE) return;
		player.removeAttached(FORM);
		player.removeAttached(CHARGE);
		refreshBoosts(player);
		sound(player, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.6F);
	}

	private static void tick(ServerPlayer player) {
		int form = form(player);
		if (form == BASE) return;
		if (!player.isAlive() || player.isSpectator()) {
			powerDown(player);
			return;
		}

		ServerLevel level = player.level();
		PlayerProfile profile = PlayerProfile.of(player);
		if (form == CHARGING) {
			int charge = player.getAttachedOrElse(CHARGE, 0) + 1;
			player.setAttached(CHARGE, charge);
			// A ring of energy that closes in on the player as the charge builds.
			double radius = 2.0 * (1.0 - (double) charge / CHARGE_TICKS) + 0.5;
			for (int i = 0; i < 4; i++) {
				double angle = charge * 0.4 + i * Math.PI / 2;
				level.sendParticles(new DustParticleOptions(profile.auraColor(), 1.4F),
						player.getX() + Math.cos(angle) * radius, player.getY() + 0.1 + charge * 0.045,
						player.getZ() + Math.sin(angle) * radius, 2, 0.05, 0.1, 0.05, 0.0);
			}
			if (charge >= CHARGE_TICKS) {
				player.setAttached(FORM, SUPER);
				refreshBoosts(player);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1, player.getZ(), 80, 0.6, 1.0, 0.6, 0.8);
				level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 1, player.getZ(), 1, 0, 0, 0, 0);
				sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7F, 1.6F);
				announce(player, profile);
			}
		} else {
			if (player.tickCount % 4 == 0) {
				level.sendParticles(new DustParticleOptions(profile.auraColor(), 0.9F),
						player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.4, 0.7, 0.4, 0.0);
			}
			int rank = Skills.progress(player, Skills.SUPER_MODE).rank();
			if (rank >= 2 && player.tickCount % 2 == 0) {
				// From rank 2, sparks race around the player's feet. Higher ranks add more of them.
				for (int i = 0; i < rank - 1; i++) {
					double angle = player.tickCount * 0.35 + i * 2 * Math.PI / (rank - 1);
					level.sendParticles(new DustParticleOptions(profile.auraColor(), 0.8F), player.getX() + Math.cos(angle) * 1.1,
							player.getY() + 0.1, player.getZ() + Math.sin(angle) * 1.1, 1, 0, 0, 0, 0.0);
				}
			}
			if (profile.lightning() && player.tickCount % 5 == 0) {
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1, player.getZ(), 5, 0.5, 0.7, 0.5, 0.3);
			}
		}
	}

	/** Shows the form's name above the hotbar of everyone close enough to see it. */
	private static void announce(ServerPlayer player, PlayerProfile profile) {
		Component message = Component.translatable("message.familyworld.transformed", player.getDisplayName(),
				Component.literal(profile.formName()).withColor(profile.auraColor()));
		for (ServerPlayer other : player.level().players()) {
			if (other.distanceTo(player) <= ANNOUNCE_DISTANCE) other.sendOverlayMessage(message);
		}
	}

	/** How much of the damage that gets past armor this player takes, where 1 is all of it. */
	public static float damageShare(ServerPlayer player) {
		return form(player) == SUPER ? (float) (1 - SuperModeSkill.protection(Skills.progress(player, Skills.SUPER_MODE))) : 1;
	}

	/** Makes the player's strength match their form and rank. Call it whenever either changes. */
	static void refreshBoosts(ServerPlayer player) {
		SkillProgress progress = Skills.progress(player, Skills.SUPER_MODE);
		for (Boost boost : BOOSTS) {
			AttributeInstance attribute = player.getAttribute(boost.attribute());
			if (attribute == null) continue;
			attribute.removeModifier(FamilyWorld.id("super_mode"));
			if (form(player) == SUPER) {
				attribute.addTransientModifier(new AttributeModifier(FamilyWorld.id("super_mode"),
						boost.amount().applyAsDouble(progress), boost.operation()));
			}
		}
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
