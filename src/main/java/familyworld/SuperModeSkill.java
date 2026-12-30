package familyworld;

import java.util.List;
import java.util.Locale;

import familyworld.skill.Energy;
import familyworld.skill.Skill;
import familyworld.skill.SkillProgress;
import familyworld.skill.Skills;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Super mode as a skill: it levels up while the player is transformed and doing something. */
public final class SuperModeSkill extends Skill {
	/**
	 * How strong one rank is. Pairs are the value at level 1 and at level 10.
	 *
	 * @param firstDamage multiplies the damage the player deals, with lastDamage
	 * @param protection share of incoming damage that is ignored
	 * @param speed added to walking speed, where 0.1 is 10% faster
	 * @param jump added to jump strength, like speed
	 * @param safeFall how many more blocks the player can fall without getting hurt
	 * @param knockback share of knockback that is ignored
	 * @param firstEnergy energy used each second out of 100, with lastEnergy
	 */
	private record Power(double firstDamage, double lastDamage, double protection, double speed, double jump,
			double safeFall, double knockback, double firstEnergy, double lastEnergy) { }

	/** Tune super mode here, one row per rank. Ranks 4 and 5 can only be given with /skills rank. */
	private static final Power[] POWERS = {
			new Power(1.1, 1.2, 0.05, 0.10, 0.10, 2, 0.1, 4.0, 3.2),
			new Power(1.4, 1.5, 0.10, 0.17, 0.20, 4, 0.2, 2.5, 2.0),
			new Power(1.8, 1.9, 0.20, 0.24, 0.30, 6, 0.3, 1.4, 1.1),
			new Power(2.2, 2.3, 0.30, 0.30, 0.40, 9, 0.4, 0.8, 0.65),
			new Power(2.6, 2.7, 0.40, 0.35, 0.50, 12, 0.5, 0.45, 0.35)};

	/** Moving at least this many blocks in a second counts as doing something. */
	private static final double MOVING = 1;
	/** A hit counts as doing something for this many ticks. */
	private static final int FIGHTING_TICKS = 60;

	public SuperModeSkill() {
		// One point is one active second, so rank 1 takes 15 minutes, rank 2 two and a half hours, rank 3 five hours.
		super("super_mode", () -> Items.BLAZE_POWDER, 20, 200, 400, 800, 800);
	}

	private static Power power(SkillProgress progress) {
		return POWERS[progress.rank() - 1];
	}

	static double damage(SkillProgress progress) {
		return progress.between(power(progress).firstDamage, power(progress).lastDamage);
	}

	static double protection(SkillProgress progress) {
		return power(progress).protection;
	}

	static double speed(SkillProgress progress) {
		return power(progress).speed;
	}

	static double jump(SkillProgress progress) {
		return power(progress).jump;
	}

	static double safeFall(SkillProgress progress) {
		return power(progress).safeFall;
	}

	static double knockback(SkillProgress progress) {
		return power(progress).knockback;
	}

	static double energyPerSecond(SkillProgress progress) {
		return progress.between(power(progress).firstEnergy, power(progress).lastEnergy);
	}

	@Override
	public List<Component> perks(SkillProgress progress) {
		return List.of(
				perk("damage", String.format(Locale.ROOT, "%.2f", damage(progress))),
				percent("protection", protection(progress)),
				percent("speed", speed(progress)),
				perk("lasts", Math.round(Energy.MAX / energyPerSecond(progress))));
	}

	@Override
	protected void everySecond(ServerPlayer player, double moved) {
		if (SuperMode.form(player) != SuperMode.SUPER) return;
		boolean fighting = player.getLastHurtMobTimestamp() > 0 && player.tickCount - player.getLastHurtMobTimestamp() < FIGHTING_TICKS;
		if (moved >= MOVING && !player.isPassenger() || player.isSwinging() || fighting) {
			Skills.addXp(player, this, 1);
		}
	}

	@Override
	protected void changed(ServerPlayer player) {
		SuperMode.refreshBoosts(player);
	}
}
