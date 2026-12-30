package familyworld.client;

import java.io.IOException;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

import com.mojang.logging.LogUtils;

import familyworld.HairStyle;
import familyworld.PlayerProfile;
import familyworld.SuperMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Where a player designs their super mode. Nothing changes for anyone until they press Save. */
public class ProfileScreen extends MenuScreen {
	private static final int[] SWATCHES = {
			0xFFDD40, 0xFF8A1F, 0xE8283C, 0xFF6FB5, 0xA04DFF, 0x2F6BFF, 0x18C8B8, 0x3CD848, 0xF4F4F4, 0x2A2A32};
	private static final int PANEL = 214;
	private static final int ROW = 24;
	private static final int SWATCH = 14;

	private final AbstractClientPlayer player;
	private PlayerProfile profile;
	private int panelX;
	private int panelY;

	public ProfileScreen(AbstractClientPlayer player) {
		super(Component.translatable("screen.familyworld.profile"));
		this.player = player;
		this.profile = ProfileStore.load(net.minecraft.client.Minecraft.getInstance()).orElseGet(() -> PlayerProfile.of(player));
	}

	@Override
	protected void init() {
		super.init();
		panelX = width - PANEL - Math.max(8, (width - 2 * PANEL) / 4);
		panelY = Math.max(CONTENT_TOP, (height - 192) / 2);
		int half = PANEL / 2 - 2;
		int right = panelX + PANEL - half;
		int y = panelY;

		EditBox name = new EditBox(font, panelX, y, PANEL, 18, Component.translatable("screen.familyworld.form_name"));
		name.setMaxLength(PlayerProfile.MAX_NAME);
		name.setHint(Component.translatable("screen.familyworld.form_name"));
		name.setValue(profile.formName());
		name.setResponder(value -> profile = profile.withFormName(value));
		addRenderableWidget(name);

		y += ROW - 2;
		NumberSlider size = new NumberSlider(right, y, half, PlayerProfile.MIN_HAIR_SIZE, PlayerProfile.MAX_HAIR_SIZE, profile.hairSize(),
				value -> Component.translatable("screen.familyworld.hair_size", value), value -> profile = profile.withHairSize(value));
		size.active = profile.hairStyle().hasSize();
		addRenderableWidget(CycleButton.builder(HairStyle::label, profile.hairStyle()).withValues(HairStyle.values())
				.create(panelX, y, half, 20, Component.translatable("screen.familyworld.hair_style"),
						(button, value) -> {
							profile = profile.withHairStyle(value);
							size.active = value.hasSize();
						}));
		addRenderableWidget(size);

		y += ROW;
		addColorRow(y, "hair_color", () -> profile.hairColor(), value -> profile = profile.withHairColor(value));
		addColorRow(y + 32, "eye_color", () -> profile.eyeColor(), value -> profile = profile.withEyeColor(value));
		addColorRow(y + 64, "aura_color", () -> profile.auraColor(), value -> profile = profile.withAuraColor(value));

		y += 98;
		addRenderableWidget(new NumberSlider(panelX, y, half, -PlayerProfile.MAX_EYE_HEIGHT, PlayerProfile.MAX_EYE_HEIGHT, profile.eyeHeight(),
				value -> Component.translatable("screen.familyworld.eye_height", (value > 0 ? "+" : "") + value),
				value -> profile = profile.withEyeHeight(value)));
		addRenderableWidget(CycleButton.onOffBuilder(profile.lightning())
				.create(right, y, half, 20, Component.translatable("screen.familyworld.lightning"),
						(button, value) -> profile = profile.withLightning(value)));

		y += ROW + 4;
		int third = (PANEL - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("screen.familyworld.save"), button -> save())
				.bounds(panelX, y, third, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("screen.familyworld.reset"), button -> {
			profile = PlayerProfile.DEFAULT;
			rebuildWidgets();
		}).bounds(panelX + third + 4, y, third, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
				.bounds(panelX + 2 * (third + 4), y, third, 20).build());
	}

	/** A label, ten colours to click, and a box for typing any other colour as a web code such as #FF8800. */
	private void addColorRow(int y, String key, IntSupplier get, IntConsumer set) {
		Component label = Component.translatable("screen.familyworld." + key);
		int boxY = y + 10;
		int boxX = panelX + SWATCHES.length * (SWATCH + 1) + 4;
		EditBox code = new EditBox(font, boxX, boxY - 1, panelX + PANEL - boxX, SWATCH + 2, label);
		code.setMaxLength(7);
		code.setValue(String.format("#%06X", get.getAsInt()));
		code.setResponder(value -> {
			boolean valid = value.matches("#?[0-9a-fA-F]{6}");
			code.setTextColor(valid ? EditBox.DEFAULT_TEXT_COLOR : 0xFFFF5555);
			if (valid) set.accept(Integer.parseInt(value.replace("#", ""), 16));
		});
		for (int i = 0; i < SWATCHES.length; i++) {
			int color = SWATCHES[i];
			addRenderableWidget(new Swatch(panelX + i * (SWATCH + 1), boxY, color, label, get,
					() -> code.setValue(String.format("#%06X", color))));
		}
		addRenderableWidget(code);
	}

	private void save() {
		try {
			ProfileStore.save(minecraft, profile);
		} catch (IOException e) {
			LogUtils.getLogger().error("Could not save the profile", e);
			player.sendSystemMessage(Component.translatable("message.familyworld.profile_not_saved"));
		}
		ProfileStore.send(profile);
		onClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int y = panelY + 2 * ROW - 2;
		for (String key : new String[] {"hair_color", "eye_color", "aura_color"}) {
			graphics.text(font, Component.translatable("screen.familyworld." + key), panelX, y, 0xFFC8C8C8);
			y += 32;
		}

		int bottom = height - 8;
		float size = Math.min((bottom - CONTENT_TOP) / 3.6F, panelX / 2.2F);
		// Sits below the middle, because the hair and aura reach well above the head.
		EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, 4, CONTENT_TOP, panelX - 4, bottom, size, 0.35F, 0.025F, preview());
	}

	/** The player as they are now, but transformed and wearing the look being edited. */
	private EntityRenderState preview() {
		AvatarRenderState state = (AvatarRenderState) minecraft.getEntityRenderDispatcher().getRenderer(player).createRenderState(player, 1.0F);
		state.setData(FamilyWorldClient.FORM, SuperMode.SUPER);
		state.setData(FamilyWorldClient.PROFILE, profile);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
		return state;
	}

	private static final class Swatch extends AbstractButton {
		private final int color;
		private final IntSupplier selected;
		private final Runnable pick;

		Swatch(int x, int y, int color, Component label, IntSupplier selected, Runnable pick) {
			super(x, y, SWATCH, SWATCH, Component.translatable("screen.familyworld.swatch", label, String.format("#%06X", color)));
			this.color = color;
			this.selected = selected;
			this.pick = pick;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			pick.run();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics) {
			int edge = selected.getAsInt() == color ? 0xFFFFFFFF : isHighlighted() ? 0xFFA0A0A0 : 0xFF000000;
			graphics.fill(getX(), getY(), getX() + width, getY() + height, edge);
			graphics.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, ARGB.opaque(color));
		}

		@Override
		public void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A slider over whole numbers. */
	private static final class NumberSlider extends AbstractSliderButton {
		private final int min;
		private final int max;
		private final IntFunction<Component> label;
		private final IntConsumer set;

		NumberSlider(int x, int y, int width, int min, int max, int value, IntFunction<Component> label, IntConsumer set) {
			super(x, y, width, 20, label.apply(value), (double) (value - min) / (max - min));
			this.min = min;
			this.max = max;
			this.label = label;
			this.set = set;
		}

		private int number() {
			return Mth.floor(Mth.lerp(value, min, max) + 0.5);
		}

		@Override
		protected void updateMessage() {
			setMessage(label.apply(number()));
		}

		@Override
		protected void applyValue() {
			set.accept(number());
		}
	}
}
