package familyworld.client;

import com.mojang.blaze3d.vertex.PoseStack;

import familyworld.FamilyWorld;
import familyworld.Saiyan;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** Draws the hair (Super Saiyan only) and the aura (while charging too). */
public class SaiyanLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier HAIR = FamilyWorld.id("textures/entity/saiyan_hair.png");
	private static final Identifier AURA = FamilyWorld.id("textures/entity/saiyan_aura.png");
	private static final int FULL_BRIGHT = 0xF000F0;

	private final HairModel hair;
	private final AuraModel aura;

	public SaiyanLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
		super(parent);
		this.hair = new HairModel(models.bakeLayer(HairModel.LAYER));
		this.aura = new AuraModel(models.bakeLayer(AuraModel.LAYER));
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		Integer form = state.getData(FamilyWorldClient.FORM);
		if (form == null || form == Saiyan.BASE || state.isInvisible) return;

		float scroll = state.ageInTicks * 0.03F;
		collector.submitModel(aura, state, poseStack, RenderTypes.energySwirl(AURA, 0, scroll % 1.0F),
				FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);

		if (form == Saiyan.SUPER) {
			poseStack.pushPose();
			getParentModel().head.translateAndRotate(poseStack);
			collector.submitModel(hair, state, poseStack, RenderTypes.entityCutout(HAIR),
					FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
		}
	}
}
