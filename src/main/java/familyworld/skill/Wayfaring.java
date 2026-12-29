package familyworld.skill;

import java.util.List;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;

/** Levels up by going to places the player has never been, and helps on long walks. */
public final class Wayfaring extends Skill {
	private static final int AREA_XP = 1;
	private static final int BIOME_XP = 10;

	/** How far to walk before the trail bonus starts, in blocks. */
	private static final double TRAIL_DISTANCE = 100;
	/** How long a player can stand still before the walk is over, in seconds. */
	private static final int REST_SECONDS = 10;
	/** Going slower than this, in blocks per second, counts as standing still. */
	private static final double MOVING = 1.5;

	/** Tune the bonuses here, one row per rank. Each pair is the value at level 1 and at level 10. */
	private static final Bonus[] BONUSES = {
			new Bonus(0.03, 0.05, 0.10, 0.15),
			new Bonus(0.08, 0.10, 0.20, 0.25),
			new Bonus(0.13, 0.15, 0.30, 0.35),
			new Bonus(0.18, 0.20, 0.40, 0.45),
			new Bonus(0.23, 0.25, 0.50, 0.55)};

	private record Bonus(double firstSpeed, double lastSpeed, double firstHunger, double lastHunger) { }

	private record Walk(double distance, int restSeconds) { }

	private static final Identifier SPEED = FamilyWorld.id("wayfaring");

	private static final AttachmentType<Explored> EXPLORED = AttachmentRegistry.create(FamilyWorld.id("explored"),
			b -> b.persistent(Explored.CODEC).copyOnDeath());
	private static final AttachmentType<Walk> WALK = AttachmentRegistry.create(FamilyWorld.id("walk"));
	/** Present while the trail bonus is on. */
	private static final AttachmentType<Boolean> ON_TRAIL = AttachmentRegistry.create(FamilyWorld.id("on_trail"),
			b -> b.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));

	Wayfaring() {
		super("wayfaring", () -> Items.COMPASS, 5, 40, 100, 200, 200);
	}

	public static boolean onTrail(Entity entity) {
		return entity.getAttachedOrElse(ON_TRAIL, false);
	}

	private static double speed(SkillProgress progress) {
		Bonus bonus = BONUSES[progress.rank() - 1];
		return progress.between(bonus.firstSpeed, bonus.lastSpeed);
	}

	private static double hunger(SkillProgress progress) {
		Bonus bonus = BONUSES[progress.rank() - 1];
		return progress.between(bonus.firstHunger, bonus.lastHunger);
	}

	/** How much of the usual hunger this player gets, where 1 is all of it. */
	public static float hungerShare(ServerPlayer player) {
		return onTrail(player) ? (float) (1 - hunger(Skills.progress(player, Skills.WAYFARING))) : 1;
	}

	@Override
	public List<Component> perks(SkillProgress progress) {
		return List.of(
				perk("on_trail", Math.round(TRAIL_DISTANCE)),
				percent("speed", speed(progress)),
				percent("hunger", hunger(progress)));
	}

	@Override
	protected void everySecond(ServerPlayer player, double moved) {
		explore(player);
		walk(player, moved);
	}

	private void explore(ServerPlayer player) {
		Explored explored = player.getAttachedOrCreate(EXPLORED, Explored::new);
		// The place where a player starts out isn't a discovery.
		boolean first = explored.isEmpty();
		int points = 0;
		if (explored.addArea(player.level().dimension().identifier().toString(), player.getBlockX(), player.getBlockZ())) points += AREA_XP;
		Identifier biome = player.level().getBiome(player.blockPosition()).unwrapKey().map(key -> key.identifier()).orElse(null);
		boolean newBiome = biome != null && explored.addBiome(biome.toString());
		if (newBiome) points += BIOME_XP;
		if (first || points == 0) return;
		if (newBiome) {
			player.sendOverlayMessage(Component.translatable("message.familyworld.discovered",
					Component.translatable(biome.toLanguageKey("biome"))).withStyle(ChatFormatting.AQUA));
		}
		Skills.addXp(player, this, points);
	}

	private void walk(ServerPlayer player, double moved) {
		// Riding neither helps nor ends a walk.
		if (player.isPassenger()) return;
		Walk walk = player.getAttachedOrElse(WALK, new Walk(0, 0));
		walk = moved >= MOVING ? new Walk(walk.distance + moved, 0)
				: walk.restSeconds + 1 >= REST_SECONDS ? new Walk(0, 0)
				: new Walk(walk.distance, walk.restSeconds + 1);
		player.setAttached(WALK, walk);
		boolean onTrail = walk.distance >= TRAIL_DISTANCE;
		if (onTrail == onTrail(player)) return;
		if (onTrail) player.setAttached(ON_TRAIL, true);
		else player.removeAttached(ON_TRAIL);
		changed(player);
	}

	@Override
	protected void changed(ServerPlayer player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) return;
		speed.removeModifier(SPEED);
		if (onTrail(player)) {
			speed.addTransientModifier(new AttributeModifier(SPEED, speed(Skills.progress(player, this)), Operation.ADD_MULTIPLIED_BASE));
		}
	}
}
