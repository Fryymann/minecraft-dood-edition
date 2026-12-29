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

/**
 * A pair of one-pixel squares on the face, in head space. The whites and the coloured irises are separate layers
 * so that only the irises are tinted. They sit just in front of the face and behind the skin's hat layer.
 */
public class EyesModel extends EntityModel<AvatarRenderState> {
	public static final ModelLayerLocation WHITES = new ModelLayerLocation(FamilyWorld.id("super_mode_eyes"), "whites");
	public static final ModelLayerLocation IRISES = new ModelLayerLocation(FamilyWorld.id("super_mode_eyes"), "irises");

	/** Top of the usual eye row. The face runs from -8 (hairline) to 0 (chin), so -4 is the fifth row down. */
	private static final float EYE_Y = -4;
	private static final float EYE_Z = -4.05F;

	public EyesModel(ModelPart root) {
		super(root);
	}

	/** @param distance how far the inner edge of each square is from the middle of the face, in skin pixels */
	public static LayerDefinition createLayer(int distance) {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("eyes", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-distance - 1, EYE_Y, EYE_Z, 1, 1, 0)
				.texOffs(0, 0).addBox(distance, EYE_Y, EYE_Z, 1, 1, 0), PartPose.ZERO);
		return LayerDefinition.create(mesh, 16, 16);
	}
}
