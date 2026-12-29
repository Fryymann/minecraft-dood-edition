package familyworld.client;

import java.util.List;

import familyworld.FamilyWorld;
import familyworld.HairStyle;
import familyworld.PlayerProfile;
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

/**
 * The hair styles, in head space: the head is the box from (-4, -8, -4) to (4, 0, 4) and -y is up.
 * The texture is grey, and {@code SuperModeLayer} tints it with the player's colour.
 */
public class HairModel extends EntityModel<AvatarRenderState> {
	/**
	 * Four chained boxes, each narrower than the last and bent a little further, so the spike curves to a point.
	 *
	 * @param x where the spike grows from, with y and z
	 * @param length length of each of the four segments
	 * @param pitch in degrees; 0 is straight up, negative leans back, -180 hangs down
	 * @param roll in degrees; positive leans to +x
	 * @param bendPitch how much each segment bends back towards upright, with bendRoll
	 */
	private record Spike(String name, float x, float y, float z, float width, float length,
			float pitch, float roll, float bendPitch, float bendRoll) {
		/** Bangs keep their length whatever hair size the player picks, so they never cover the eyes. */
		boolean resizable() {
			return !name.startsWith("bang");
		}
	}

	private static final List<Spike> BANGS = List.of(
			new Spike("bang_left", 3, -7.6F, -4.2F, 2.6F, 1.4F, 8, 165, 0, 6),
			new Spike("bang_mid", -0.6F, -7.6F, -4.3F, 2.6F, 1.15F, 8, -172, 0, -8),
			new Spike("bang_right", -3.2F, -7.6F, -4.2F, 2.4F, 1.3F, 8, -165, 0, -6));

	private final List<ModelPart> resizable;

	public HairModel(ModelPart root, HairStyle style) {
		super(root);
		this.resizable = spikes(style).stream().filter(Spike::resizable).map(spike -> root.getChild(spike.name + 0)).toList();
	}

	public static ModelLayerLocation layer(HairStyle style) {
		return new ModelLayerLocation(FamilyWorld.id("super_mode_hair"), style.getSerializedName());
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		super.setupAnim(state);
		float size = state.getDataOrDefault(FamilyWorldClient.PROFILE, PlayerProfile.DEFAULT).hairSize() / 100.0F;
		// The rest of each spike hangs off its first segment, so this resizes the whole spike. It grows more in length than in width.
		for (ModelPart spike : resizable) {
			spike.yScale = size;
			spike.xScale = spike.zScale = 1 + (size - 1) * 0.4F;
		}
	}

	private static List<Spike> spikes(HairStyle style) {
		return switch (style) {
			case SPIKY -> with(BANGS,
					new Spike("crown_mid", 0, -7.5F, -1.5F, 6, 3.6F, 6, 0, -6, 0),
					new Spike("crown_left", 2.6F, -7.5F, -0.5F, 5, 3.3F, 0, 30, -4, -8),
					new Spike("crown_right", -2.6F, -7.5F, -0.5F, 5, 3.3F, 0, -30, -4, 8),
					new Spike("top_back", 0, -7.5F, 2, 6, 3.4F, -32, 0, 5, 0),
					new Spike("back_left", 2.4F, -6, 2.6F, 5, 3.0F, -48, 36, 8, -8),
					new Spike("back_right", -2.4F, -6, 2.6F, 5, 3.0F, -48, -36, 8, 8),
					new Spike("side_left", 3.4F, -5.5F, 1, 4.5F, 2.6F, -14, 66, 0, -12),
					new Spike("side_right", -3.4F, -5.5F, 1, 4.5F, 2.6F, -14, -66, 0, 12),
					new Spike("low_back", 0, -3.5F, 3, 6, 2.6F, -78, 0, 12, 0));
			// One tall flame sweeping straight up, with a bare forehead.
			case FLAME -> List.of(
					new Spike("front", 0, -7.5F, -2, 6.5F, 4.4F, 2, 0, -3, 0),
					new Spike("mid", 0, -7.5F, 0.5F, 7, 5.2F, -4, 0, 0, 0),
					new Spike("back", 0, -7, 2.4F, 6.5F, 4.4F, -14, 0, 4, 0),
					new Spike("left", 2.5F, -7.2F, 0, 5, 4.0F, -2, 16, 0, -6),
					new Spike("right", -2.5F, -7.2F, 0, 5, 4.0F, -2, -16, 0, 6),
					new Spike("low_left", 2.8F, -5.5F, 2.2F, 4.5F, 3.2F, -22, 28, 4, -8),
					new Spike("low_right", -2.8F, -5.5F, 2.2F, 4.5F, 3.2F, -22, -28, 4, 8));
			// Swept up at the front and falling down the back to the waist.
			case LONG -> with(BANGS,
					new Spike("crown_mid", 0, -7.5F, -1, 6, 2.6F, -14, 0, -10, 0),
					new Spike("crown_left", 2.6F, -7.5F, 0, 5, 2.4F, -16, 34, -8, 4),
					new Spike("crown_right", -2.6F, -7.5F, 0, 5, 2.4F, -16, -34, -8, -4),
					new Spike("back_top", 0, -6.5F, 3, 6.5F, 4.6F, -112, 0, -16, 0),
					new Spike("fall_mid", 0, -4, 3.4F, 7, 6.2F, -152, 0, -6, 0),
					new Spike("fall_left", 2.6F, -4, 3.2F, 5.5F, 5.6F, -148, 12, -6, -2),
					new Spike("fall_right", -2.6F, -4, 3.2F, 5.5F, 5.6F, -148, -12, -6, 2),
					new Spike("side_left", 3.6F, -5, 1.5F, 4.5F, 3.6F, -120, 38, -8, -6),
					new Spike("side_right", -3.6F, -5, 1.5F, 4.5F, 3.6F, -120, -38, -8, 6));
			case SHORT -> with(BANGS,
					new Spike("front_left", 2, -7.8F, -2.4F, 4, 1.5F, 14, 14, 0, 0),
					new Spike("front_right", -2, -7.8F, -2.4F, 4, 1.5F, 14, -14, 0, 0),
					new Spike("top_left", 2.4F, -7.8F, 0.6F, 4, 1.7F, -8, 24, 0, 0),
					new Spike("top_right", -2.4F, -7.8F, 0.6F, 4, 1.7F, -8, -24, 0, 0),
					new Spike("top_mid", 0, -7.8F, -0.6F, 4, 1.8F, 0, 0, 0, 0),
					new Spike("back_left", 2.2F, -6.5F, 3, 4, 1.5F, -52, 20, 0, 0),
					new Spike("back_right", -2.2F, -6.5F, 3, 4, 1.5F, -52, -20, 0, 0),
					new Spike("back_mid", 0, -4.5F, 3.4F, 4, 1.4F, -80, 0, 0, 0));
			case MOHAWK -> List.of(
					new Spike("fin1", 0, -7.4F, -3.2F, 3, 2.6F, 26, 0, -6, 0),
					new Spike("fin2", 0, -7.6F, -1.2F, 3.4F, 3.2F, 8, 0, -4, 0),
					new Spike("fin3", 0, -7.6F, 1, 3.4F, 3.3F, -14, 0, -4, 0),
					new Spike("fin4", 0, -7, 3, 3.4F, 3.0F, -42, 0, -4, 0),
					new Spike("fin5", 0, -5, 3.8F, 3.2F, 2.5F, -74, 0, -4, 0),
					new Spike("fin6", 0, -2.8F, 3.8F, 2.8F, 1.9F, -100, 0, -4, 0));
			case NONE -> List.of();
		};
	}

	private static List<Spike> with(List<Spike> shared, Spike... own) {
		return java.util.stream.Stream.concat(shared.stream(), java.util.Arrays.stream(own)).toList();
	}

	public static LayerDefinition createLayer(HairStyle style) {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		if (style == HairStyle.MOHAWK) {
			// A strip down the middle of the head, so the sides stay the player's own.
			root.addOrReplaceChild("strip", CubeListBuilder.create()
					.texOffs(0, 0).addBox(-1.2F, -8, -4, 2.4F, 2, 8, new CubeDeformation(0.7F))
					.texOffs(0, 0).addBox(-1.2F, -6, 2, 2.4F, 5, 2, new CubeDeformation(0.7F)), PartPose.ZERO);
		} else if (style != HairStyle.NONE) {
			// Top and back of the head. The 0.7 inflation covers the skin's own hat layer (0.5).
			root.addOrReplaceChild("scalp", CubeListBuilder.create()
					.texOffs(0, 0).addBox(-4, -8, -4, 8, 2, 8, new CubeDeformation(0.7F))
					.texOffs(0, 0).addBox(-4, -6, 0, 8, 5, 4, new CubeDeformation(0.7F)), PartPose.ZERO);
		}
		for (Spike spike : spikes(style)) {
			float[] taper = {1.0F, 0.8F, 0.55F, 0.28F};
			PartDefinition parent = root;
			for (int i = 0; i < taper.length; i++) {
				float w = spike.width * taper[i];
				PartPose pose = i == 0
						? PartPose.offsetAndRotation(spike.x, spike.y, spike.z, radians(spike.pitch), 0, radians(spike.roll))
						: PartPose.offsetAndRotation(0, -spike.length + 0.5F, 0, radians(spike.bendPitch), 0, radians(spike.bendRoll));
				parent = parent.addOrReplaceChild(spike.name + i, CubeListBuilder.create()
						.texOffs(0, 32).addBox(-w / 2, -spike.length, -w / 2, w, spike.length, w), pose);
			}
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	private static float radians(float degrees) {
		return (float) Math.toRadians(degrees);
	}
}
