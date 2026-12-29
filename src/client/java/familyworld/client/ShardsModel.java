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

/** Slim crystals that circle a player of rank 4 or 5 at chest height. */
public class ShardsModel extends EntityModel<AvatarRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(FamilyWorld.id("super_mode_shards"), "main");
	private static final int MOST = 6;

	private final ModelPart[] shards = new ModelPart[MOST];

	public ShardsModel(ModelPart root) {
		super(root);
		for (int i = 0; i < MOST; i++) shards[i] = root.getChild("shard" + i);
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		for (int i = 0; i < MOST; i++) {
			mesh.getRoot().addOrReplaceChild("shard" + i, CubeListBuilder.create()
					.texOffs(0, 32).addBox(-1, -2, -1, 2, 4, 2)
					.texOffs(0, 32).addBox(-0.5F, -3.5F, -0.5F, 1, 7, 1), PartPose.ZERO);
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		super.setupAnim(state);
		int count = state.getDataOrDefault(FamilyWorldClient.RANK, 1) >= 5 ? MOST : MOST / 2;
		for (int i = 0; i < MOST; i++) {
			ModelPart shard = shards[i];
			shard.visible = i < count;
			float angle = state.ageInTicks * 0.08F + i * Mth.TWO_PI / count;
			shard.setPos(Mth.sin(angle) * 14, 8 + 2 * Mth.sin(state.ageInTicks * 0.12F + i * 1.9F), Mth.cos(angle) * 14);
			shard.yRot = state.ageInTicks * 0.15F;
		}
	}
}
