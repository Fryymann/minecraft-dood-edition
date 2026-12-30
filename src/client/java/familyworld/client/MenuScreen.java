package familyworld.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * One tab of the menu. The title is the text on the tab.
 *
 * <p>To add a tab, extend this and add it to the list in {@link #open}. Call {@code super.init()} first in
 * {@code init()}, and keep everything below {@link #CONTENT_TOP}.
 */
public abstract class MenuScreen extends Screen {
	/** The first free line under the tabs. */
	protected static final int CONTENT_TOP = 30;

	protected static final int PANEL_COLOR = 0xD0101018;
	protected static final int EDGE_COLOR = 0xFF50505C;
	protected static final int TEXT = 0xFFFFFFFF;
	protected static final int SOFT_TEXT = 0xFFB8B8C4;
	protected static final int READY_COLOR = 0xFFFFC93C;

	private static final int TAB_WIDTH = 90;
	private static final int TAB_HEIGHT = 20;
	private static final int TAB_GAP = 4;

	/** All tabs live as long as the menu is open, so switching between them keeps unsaved changes. */
	private List<MenuScreen> tabs = List.of(this);

	protected MenuScreen(Component title) {
		super(title);
	}

	/** Opens the menu on its first tab. */
	public static void open(Minecraft client, LocalPlayer player) {
		List<MenuScreen> tabs = List.of(new SkillsScreen(player), new ProfileScreen(player));
		for (MenuScreen tab : tabs) tab.tabs = tabs;
		client.gui.setScreen(tabs.getFirst());
	}

	@Override
	protected void init() {
		int x = (width - tabs.size() * (TAB_WIDTH + TAB_GAP) + TAB_GAP) / 2;
		for (MenuScreen tab : tabs) {
			addRenderableWidget(new TabButton(x, tab));
			x += TAB_WIDTH + TAB_GAP;
		}
	}

	/** The menu key also closes the menu, unless the player is typing. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean typing = getFocused() instanceof EditBox box && box.canConsumeInput();
		if (!typing && FamilyWorldClient.MENU.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private final class TabButton extends AbstractButton {
		private final MenuScreen tab;

		TabButton(int x, MenuScreen tab) {
			super(x, 5, TAB_WIDTH, TAB_HEIGHT, tab.getTitle());
			this.tab = tab;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (tab != MenuScreen.this) minecraft.gui.setScreen(tab);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics) {
			boolean open = tab == MenuScreen.this;
			graphics.fill(getX(), getY(), getX() + width, getY() + height, PANEL_COLOR);
			graphics.outline(getX(), getY(), width, height, open ? TEXT : isHighlighted() ? SOFT_TEXT : EDGE_COLOR);
			if (open) graphics.fill(getX() + 1, getY() + height - 3, getX() + width - 1, getY() + height - 1, READY_COLOR);
			graphics.centeredText(MenuScreen.this.font, getMessage(), getX() + width / 2, getY() + 6, open ? TEXT : SOFT_TEXT);
		}

		@Override
		public void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
