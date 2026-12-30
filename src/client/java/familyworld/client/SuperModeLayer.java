package familyworld.client;

import java.util.EnumMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import familyworld.FamilyWorld;
import familyworld.HairStyle;
import familyworld.PlayerProfile;
import familyworld.SuperMode;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** Draws the hair and eyes (transformed only) and the aura (while charging too), in the player's own style and colours. */
public class SuperModeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier HAIR = FamilyWorld.id("textures/entity/super_mode_hair.png");
	private static final Identifier EYES = FamilyWorld.id("textures/entity/super_mode_eyes.png");
	private static final Identifier AURA = FamilyWorld.id("textures/entity/super_mode_aura.png");
	/** The player again, a hair's breadth larger, for drawing the texture from {@link SkinHair} over the skin. */
	public static final ModelLayerLocation SKIN_HAIR = new ModelLayerLocation(FamilyWorld.id("super_mode_skin_hair"), "main");
	private static final int EYE_WHITE = 0xF5FAFA;
	/** Where the ground is, in blocks below the model's origin. */
	private static final float FEET = 1.5F;
	private static final int FULL_BRIGHT = 0xF000F0;

	private final Map<HairStyle, HairModel> hair = new EnumMap<>(HairStyle.class);
	private final PlayerModel skinHair;
	private final EyesModel whites;
	private final EyesModel irises;
	private final AuraModel aura;
	private final ShardsModel shards;

	public SuperModeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
		super(parent);
		for (HairStyle style : HairStyle.values()) {
			hair.put(style, new HairModel(models.bakeLayer(HairModel.layer(style)), style));
		}
		this.skinHair = new PlayerModel(models.bakeLayer(SKIN_HAIR), false);
		this.whites = new EyesModel(models.bakeLayer(EyesModel.WHITES));
		this.irises = new EyesModel(models.bakeLayer(EyesModel.IRISES));
		this.aura = new AuraModel(models.bakeLayer(AuraModel.LAYER));
		this.shards = new ShardsModel(models.bakeLayer(ShardsModel.LAYER));
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		Integer form = state.getData(FamilyWorldClient.FORM);
		if (form == null || form == SuperMode.BASE || state.isInvisible) return;
		PlayerProfile profile = state.getDataOrDefault(FamilyWorldClient.PROFILE, PlayerProfile.DEFAULT);

		float scroll = state.ageInTicks * 0.03F;
		int rank = form >= SuperMode.SUPER ? state.getDataOrDefault(FamilyWorldClient.RANK, 1) : 1;
		drawAura(collector, state, poseStack, 1 + (rank - 1) * 0.06F, 1 + (rank - 1) * 0.12F, scroll, profile.auraColor());
		// From rank 3 there is a second, paler flame inside the first. From rank 4, crystals circle the player.
		if (rank >= 3) drawAura(collector, state, poseStack, 0.7F, 0.95F, scroll * 1.6F, ARGB.srgbLerp(0.55F, profile.auraColor(), 0xFFFFFF));
		if (rank >= 4) draw(collector, shards, state, poseStack, RenderTypes.entityCutout(HAIR), profile.auraColor(), state.outlineColor);

		if (form >= SuperMode.SUPER) {
			Identifier ownHair = profile.hairStyle().dyesSkin() ? SkinHair.texture(state.skin) : null;
			if (ownHair != null) draw(collector, skinHair, state, poseStack, RenderTypes.entityCutout(ownHair), profile.hairColor(), state.outlineColor);
			poseStack.pushPose();
			getParentModel().head.translateAndRotate(poseStack);
			draw(collector, hair.get(profile.hairStyle()), state, poseStack, RenderTypes.entityCutout(HAIR), profile.hairColor(), state.outlineColor);
			poseStack.translate(0, -profile.eyeHeight() / 16.0F, 0);
			draw(collector, whites, state, poseStack, RenderTypes.entityCutout(EYES), EYE_WHITE, state.outlineColor);
			draw(collector, irises, state, poseStack, RenderTypes.entityCutout(EYES), profile.eyeColor(), state.outlineColor);
			poseStack.popPose();
		}
	}

	/** The aura grows from the ground up, so its size is measured from the feet. */
	private void drawAura(SubmitNodeCollector collector, AvatarRenderState state, PoseStack poseStack, float width, float height, float scroll, int color) {
		poseStack.pushPose();
		poseStack.translate(0, FEET, 0);
		poseStack.scale(width, height, width);
		poseStack.translate(0, -FEET, 0);
		draw(collector, aura, state, poseStack, RenderTypes.energySwirl(AURA, 0, scroll % 1.0F), color, 0);
		poseStack.popPose();
	}

	private static void draw(SubmitNodeCollector collector, EntityModel<AvatarRenderState> model, AvatarRenderState state,
			PoseStack poseStack, RenderType type, int color, int outlineColor) {
		collector.submitModel(model, state, poseStack, type, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ARGB.opaque(color), null, outlineColor);
	}
}
