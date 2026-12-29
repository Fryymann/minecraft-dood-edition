package familyworld.skill;

import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * Something a player gets better at by doing it. Every skill has 5 ranks of 10 levels.
 *
 * <p>To add one, extend this class, add it to {@link Skills#ALL}, and give it a name and descriptions in
 * {@code en_us.json}. Saving, the skills screen, ranking up and the /skills command then work without more code.
 */
public abstract class Skill {
	private final String id;
	private final Supplier<Item> icon;
	private final int[] xpPerRank;

	/**
	 * @param id used in saves, so never change it
	 * @param xpPerRank how hard each rank is: a level costs this many points times the level you are on,
	 *     so filling a whole rank costs 45 times this
	 */
	protected Skill(String id, Supplier<Item> icon, int... xpPerRank) {
		if (xpPerRank.length != SkillProgress.MAX_RANK) throw new IllegalArgumentException(id + " needs a number for every rank");
		this.id = id;
		this.icon = icon;
		this.xpPerRank = xpPerRank;
	}

	public String id() {
		return id;
	}

	public Item icon() {
		return icon.get();
	}

	public Component label() {
		return Component.translatable("skill.familyworld." + id);
	}

	/** One line on how to get better at it. */
	public Component howTo() {
		return Component.translatable("skill.familyworld." + id + ".how");
	}

	/** Points needed to go from this level to the next one. */
	public int xpToNextLevel(SkillProgress progress) {
		return xpPerRank[progress.rank() - 1] * progress.level();
	}

	/** The rare find that takes a player out of this rank, or null if only the /skills command can. */
	public @Nullable Item rankUpItem(int rank) {
		return switch (rank) {
			case 1 -> RareFinds.SUN_CRYSTAL;
			case 2 -> RareFinds.FROST_CRYSTAL;
			default -> null;
		};
	}

	/** What the skill does for the player right now, as short lines for the skills screen. */
	public abstract List<Component> perks(SkillProgress progress);

	/**
	 * Called once a second for every living player. Give points here, and update anything that depends on level.
	 *
	 * @param moved how many blocks the player travelled in the last second, or 0 after a teleport
	 */
	protected abstract void everySecond(ServerPlayer player, double moved);

	/** Called when the player's level or rank changes. */
	protected void changed(ServerPlayer player) { }

	protected static Component perk(String key, Object... values) {
		return Component.translatable("perk.familyworld." + key, values);
	}

	protected static Component percent(String key, double fraction) {
		return perk(key, Math.round(fraction * 100));
	}
}
