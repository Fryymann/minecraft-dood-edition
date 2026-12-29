package familyworld.client;

import familyworld.FamilyWorld;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Spiky golden hair and teal eyes, in head space: the head is the box from (-4, -8, -4) to (4, 0, 4) and -y is up. */
public class HairModel extends EntityModel<AvatarRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(FamilyWorld.id("saiyan_hair"), "main");

	/** Top of the eye row. The face runs from -8 (hairline) to 0 (chin), so -4 is the fifth row down. */
	private static final float EYE_Y = -4;
	private static final float EYE_Z = -4.05F;

	public HairModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		// Scalp and back of the head. The 0.7 inflation covers the skin's own hat layer (0.5).
		root.addOrReplaceChild("scalp", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4, -8, -4, 8, 2, 8, new CubeDeformation(0.7F))
				.texOffs(0, 0).addBox(-4, -6, 0, 8, 5, 4, new CubeDeformation(0.7F)), PartPose.ZERO);

		// x, y, z of the root, width, segment length, pitch (negative leans back), roll (positive leans to +x),
		// then how much each segment bends back towards upright.
		spike(root, "crown_mid", 0, -7.5F, -1.5F, 6, 3.6F, 6, 0, -6, 0);
		spike(root, "crown_left", 2.6F, -7.5F, -0.5F, 5, 3.3F, 0, 30, -4, -8);
		spike(root, "crown_right", -2.6F, -7.5F, -0.5F, 5, 3.3F, 0, -30, -4, 8);
		spike(root, "top_back", 0, -7.5F, 2, 6, 3.4F, -32, 0, 5, 0);
		spike(root, "back_left", 2.4F, -6, 2.6F, 5, 3.0F, -48, 36, 8, -8);
		spike(root, "back_right", -2.4F, -6, 2.6F, 5, 3.0F, -48, -36, 8, 8);
		spike(root, "side_left", 3.4F, -5.5F, 1, 4.5F, 2.6F, -14, 66, 0, -12);
		spike(root, "side_right", -3.4F, -5.5F, 1, 4.5F, 2.6F, -14, -66, 0, 12);
		spike(root, "low_back", 0, -3.5F, 3, 6, 2.6F, -78, 0, 12, 0);
		// Bangs start at the hairline and fall over the forehead.
		spike(root, "bang_left", 3, -7.6F, -4.2F, 2.6F, 1.4F, 8, 165, 0, 6);
		spike(root, "bang_mid", -0.6F, -7.6F, -4.3F, 2.6F, 1.15F, 8, -172, 0, -8);
		spike(root, "bang_right", -3.2F, -7.6F, -4.2F, 2.4F, 1.3F, 8, -165, 0, -6);

		// Eyes, one skin pixel each, where most skins have them: whites on the outside, teal on the inside.
		// They sit just in front of the face and behind the skin's hat layer.
		root.addOrReplaceChild("eyes", CubeListBuilder.create()
				.texOffs(48, 0).addBox(-3, EYE_Y, EYE_Z, 1, 1, 0)
				.texOffs(48, 8).addBox(-2, EYE_Y, EYE_Z, 1, 1, 0)
				.texOffs(48, 8).addBox(1, EYE_Y, EYE_Z, 1, 1, 0)
				.texOffs(48, 0).addBox(2, EYE_Y, EYE_Z, 1, 1, 0), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Four chained boxes, each narrower than the last and bent a little further, so the spike curves to a point. */
	private static void spike(PartDefinition root, String name, float x, float y, float z, float width, float length,
			float pitch, float roll, float bendPitch, float bendRoll) {
		float[] taper = {1.0F, 0.8F, 0.55F, 0.28F};
		PartDefinition parent = root;
		for (int i = 0; i < taper.length; i++) {
			float w = width * taper[i];
			PartPose pose = i == 0
					? PartPose.offsetAndRotation(x, y, z, radians(pitch), 0, radians(roll))
					: PartPose.offsetAndRotation(0, -length + 0.5F, 0, radians(bendPitch), 0, radians(bendRoll));
			parent = parent.addOrReplaceChild(name + i, CubeListBuilder.create()
					.texOffs(0, 32).addBox(-w / 2, -length, -w / 2, w, length, w), pose);
		}
	}

	private static float radians(float degrees) {
		return (float) Math.toRadians(degrees);
	}
}
