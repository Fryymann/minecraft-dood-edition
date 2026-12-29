package familyworld.client;

import familyworld.FamilyWorld;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

/** A ring of flame tongues that flicker around the whole body. Feet are at y = 24. */
public class AuraModel extends EntityModel<AvatarRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(FamilyWorld.id("super_mode_aura"), "main");
	private static final int FLAMES = 9;

	private final ModelPart[] flames = new ModelPart[FLAMES];

	public AuraModel(ModelPart root) {
		super(root);
		for (int i = 0; i < FLAMES; i++) flames[i] = root.getChild("flame" + i);
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		for (int i = 0; i < FLAMES; i++) {
			float angle = Mth.TWO_PI * i / FLAMES;
			// Every third tongue is tall, the others are shorter, so the outline looks like fire.
			float h = i % 3 == 0 ? 1.0F : i % 3 == 1 ? 0.7F : 0.85F;
			mesh.getRoot().addOrReplaceChild("flame" + i, CubeListBuilder.create()
					.texOffs(0, 0).addBox(-1.5F, -8 * h, 0, 3, 8 * h, 0)
					.texOffs(0, 0).addBox(-3, -20 * h, 0, 6, 12 * h, 0)
					.texOffs(0, 0).addBox(-2, -30 * h, 0, 4, 10 * h, 0)
					.texOffs(0, 0).addBox(-0.8F, -39 * h, 0, 1.6F, 9 * h, 0),
					PartPose.offsetAndRotation(Mth.sin(angle) * 11, 24, Mth.cos(angle) * 11, 0.1F, angle, 0));
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		super.setupAnim(state);
		for (int i = 0; i < FLAMES; i++) {
			flames[i].yScale = 1.0F + 0.25F * Mth.sin(state.ageInTicks * 0.7F + i * 2.4F);
			flames[i].zRot = 0.08F * Mth.sin(state.ageInTicks * 0.45F + i * 1.7F);
		}
	}
}
