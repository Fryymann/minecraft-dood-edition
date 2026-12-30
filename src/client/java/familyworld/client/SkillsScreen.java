package familyworld.client;

import familyworld.skill.RankUpPayload;
import familyworld.skill.Skill;
import familyworld.skill.SkillProgress;
import familyworld.skill.Skills;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Every skill in a list on the left, and what the chosen one does on the right. */
public class SkillsScreen extends Screen {
	private static final int LIST = 126;
	private static final int DETAIL = 190;
	private static final int GAP = 6;
	private static final int HEIGHT = 196;
	private static final int PAD = 8;
	private static final int ROW = 40;

	private static final int PANEL_COLOR = 0xD0101018;
	private static final int EDGE_COLOR = 0xFF50505C;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int SOFT_TEXT = 0xFFB8B8C4;
	private static final int BAR_COLOR = 0xFF4CD964;
	private static final int READY_COLOR = 0xFFFFC93C;

	private final LocalPlayer player;
	private Skill selected = Skills.ALL.getFirst();
	private Button rankUp;
	private int listX;
	private int detailX;
	private int top;

	public SkillsScreen(LocalPlayer player) {
		super(Component.translatable("screen.familyworld.skills"));
		this.player = player;
	}

	@Override
	protected void init() {
		listX = (width - LIST - GAP - DETAIL) / 2;
		detailX = listX + LIST + GAP;
		top = Math.max(20, (height - HEIGHT) / 2 + 6);
		int y = top;
		for (Skill skill : Skills.ALL) {
			addRenderableWidget(new Row(listX, y, skill));
			y += ROW + 4;
		}
		rankUp = addRenderableWidget(Button.builder(Component.translatable("screen.familyworld.rank_up"),
				button -> ClientPlayNetworking.send(new RankUpPayload(selected.id())))
				.bounds(detailX + PAD, top + HEIGHT - 26, DETAIL - 2 * PAD, 20).build());
		updateButton();
	}

	@Override
	public void tick() {
		super.tick();
		updateButton();
	}

	private void updateButton() {
		SkillProgress progress = Skills.progress(player, selected);
		Item item = selected.rankUpItem(progress.rank());
		rankUp.setVisible(item != null);
		rankUp.active = item != null && progress.isMaxLevel() && player.getInventory().contains(stack -> stack.is(item));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(detailX, top, detailX + DETAIL, top + HEIGHT, PANEL_COLOR);
		graphics.outline(detailX, top, DETAIL, HEIGHT, EDGE_COLOR);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, top - 14, TEXT);

		SkillProgress progress = Skills.progress(player, selected);
		int x = detailX + PAD;
		int inner = DETAIL - 2 * PAD;
		int y = top + PAD;
		graphics.fakeItem(new ItemStack(selected.icon()), x, y);
		graphics.text(font, selected.label(), x + 21, y, TEXT);
		graphics.text(font, rankAndLevel(progress), x + 21, y + 10, SOFT_TEXT);
		drawRanks(graphics, detailX + DETAIL - PAD, y + 1, progress.rank());

		y += 23;
		drawBar(graphics, x, y, inner, 12, selected, progress);
		graphics.centeredText(font, barLabel(selected, progress), x + inner / 2, y + 2, TEXT);

		y += 17;
		y = graphics.textWithWordWrap(font, selected.howTo(), x, y, inner, SOFT_TEXT) + 4;
		for (Component perk : selected.perks(progress)) {
			y = graphics.textWithWordWrap(font, perk, x, y, inner, TEXT) + 1;
		}

		Item item = selected.rankUpItem(progress.rank());
		if (item == null) {
			graphics.textWithWordWrap(font, Component.translatable("screen.familyworld.top_rank"), x, top + HEIGHT - 26, inner, READY_COLOR);
			return;
		}
		y = top + HEIGHT - 72;
		graphics.fakeItem(new ItemStack(item), x, y);
		y = graphics.textWithWordWrap(font, Component.translatable("screen.familyworld.needs", progress.rank() + 1,
				Component.translatable(item.getDescriptionId())), x + 21, y, inner - 21, READY_COLOR) + 2;
		graphics.textWithWordWrap(font, Component.translatable(item.getDescriptionId() + ".where"), x, y, inner, SOFT_TEXT);
	}

	private static Component rankAndLevel(SkillProgress progress) {
		return Component.translatable("screen.familyworld.rank_level", progress.rank(), progress.level());
	}

	private static Component barLabel(Skill skill, SkillProgress progress) {
		if (!progress.isMaxLevel()) return Component.translatable("screen.familyworld.percent", percent(skill, progress), progress.level() + 1);
		return Component.translatable(skill.rankUpItem(progress.rank()) == null ? "screen.familyworld.mastered" : "screen.familyworld.ready");
	}

	private static int percent(Skill skill, SkillProgress progress) {
		return Math.min(99, 100 * progress.xp() / skill.xpToNextLevel(progress));
	}

	private static void drawBar(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Skill skill, SkillProgress progress) {
		graphics.fill(x, y, x + width, y + height, 0xFF000000);
		boolean full = progress.isMaxLevel();
		int filled = full ? width - 2 : (width - 2) * percent(skill, progress) / 100;
		int color = full ? READY_COLOR : BAR_COLOR;
		graphics.fill(x + 1, y + 1, x + 1 + filled, y + height - 1, 0xFF000000 | (color & 0xFEFEFE) >> 1);
		graphics.fill(x + 1, y + 1, x + 1 + filled, y + 1 + (height - 2) / 3, color);
	}

	/** Five squares ending at {@code right}, one lit for each rank. */
	private static void drawRanks(GuiGraphicsExtractor graphics, int right, int y, int rank) {
		for (int i = 0; i < SkillProgress.MAX_RANK; i++) {
			int x = right - (SkillProgress.MAX_RANK - i) * 8 + 2;
			graphics.fill(x, y, x + 6, y + 6, 0xFF000000);
			graphics.fill(x + 1, y + 1, x + 5, y + 5, i < rank ? READY_COLOR : 0xFF3A3A44);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private final class Row extends AbstractButton {
		private final Skill skill;

		Row(int x, int y, Skill skill) {
			super(x, y, LIST, ROW, skill.label());
			this.skill = skill;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			selected = skill;
			updateButton();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics) {
			Font font = SkillsScreen.this.font;
			SkillProgress progress = Skills.progress(player, skill);
			graphics.fill(getX(), getY(), getX() + width, getY() + height, PANEL_COLOR);
			graphics.outline(getX(), getY(), width, height, selected == skill ? TEXT : isHighlighted() ? SOFT_TEXT : EDGE_COLOR);
			graphics.fakeItem(new ItemStack(skill.icon()), getX() + 5, getY() + 6);
			graphics.text(font, skill.label(), getX() + 26, getY() + 6, TEXT);
			graphics.text(font, rankAndLevel(progress), getX() + 26, getY() + 16, SOFT_TEXT);
			drawBar(graphics, getX() + 6, getY() + ROW - 11, width - 12, 6, skill, progress);
		}

		@Override
		public void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
