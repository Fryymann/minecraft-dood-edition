package familyworld.client;

import familyworld.FamilyWorld;
import familyworld.PlayerProfile;
import familyworld.SuperMode;
import familyworld.skill.Energy;
import familyworld.skill.Wayfaring;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The energy bar above the food bar, in the player's aura colour, and a small boot while the trail bonus is on. */
final class EnergyBar implements HudElement {
	private static final Identifier ID = FamilyWorld.id("energy");
	private static final int WIDTH = 81;
	private static final int HEIGHT = 7;
	private static final int ROW = 10;

	static void register() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, ID, new EnergyBar());
		HudStatusBarHeightRegistry.addRight(ID, player -> ROW);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || player.isSpectator()) return;

		int right = graphics.guiWidth() / 2 + 91;
		int x = right - WIDTH;
		int y = graphics.guiHeight() - HudStatusBarHeightRegistry.getHeight(ID);
		float energy = Energy.get(player);
		boolean low = energy < SuperMode.ENERGY_TO_START;
		boolean blink = low && SuperMode.form(player) == SuperMode.SUPER && player.tickCount / 4 % 2 == 0;
		int color = ARGB.opaque(PlayerProfile.of(player).auraColor());
		int filled = Math.round((WIDTH - 2) * energy / Energy.MAX);

		graphics.fill(x, y, right, y + HEIGHT, blink ? 0xFFFF4040 : 0xFF000000);
		graphics.fill(x + 1, y + 1, right - 1, y + HEIGHT - 1, 0xFF2A2A32);
		graphics.fill(x + 1, y + 1, x + 1 + filled, y + HEIGHT - 1, low ? ARGB.scaleRGB(color, 0.6F) : color);
		graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x80FFFFFF);
		// Marks how much is needed to transform.
		int mark = x + 1 + Math.round((WIDTH - 2) * SuperMode.ENERGY_TO_START / Energy.MAX);
		graphics.fill(mark, y + 1, mark + 1, y + HEIGHT - 1, 0xA0000000);

		if (Wayfaring.onTrail(player)) graphics.fakeItem(new ItemStack(Items.LEATHER_BOOTS), right + 3, y - 5);
	}
}
