package familyworld.client;

import java.util.ArrayList;
import java.util.List;

import familyworld.FamilyWorld;
import familyworld.wagon.Wagon;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** A covered wagon with the ground at y 0 its front towards negative z and two oxen ahead of it, and the raft it stands on in deep water. */
public class WagonModel extends EntityModel<WagonRenderer.State> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(FamilyWorld.id("wagon"), "main");
	/** Where each material starts in the texture. Each is one repeating pattern, so parts can share it. */
	private static final int PLANKS = 0;
	private static final int LOGS = 90;
	private static final int CANVAS = 180;
	private static final int DARK_WOOD = 260;
	private static final int HIDE = 304;
	private static final int HORN = 370;
	private static final int HOOF = 378;

	private final ModelPart wagon;
	private final ModelPart raft;
	private final ModelPart team;
	private final List<ModelPart> wheels = new ArrayList<>();
	private final List<ModelPart> legs = new ArrayList<>();
	private final List<ModelPart> oxen = new ArrayList<>();

	public WagonModel(ModelPart root) {
		super(root);
		this.wagon = root.getChild("wagon");
		this.raft = root.getChild("raft");
		this.team = root.getChild("team");
		for (int i = 0; i < 4; i++) wheels.add(wagon.getChild("wheel" + i));
		for (int i = 0; i < 2; i++) {
			ModelPart ox = team.getChild("ox" + i);
			oxen.add(ox);
			for (int leg = 0; leg < 4; leg++) legs.add(ox.getChild("leg" + leg));
		}
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition wagon = root.addOrReplaceChild("wagon", CubeListBuilder.create()
				.texOffs(0, PLANKS)
				.addBox(-18, -19, -36, 36, 3, 72)
				.addBox(-20, -30, -36, 2, 12, 72).addBox(18, -30, -36, 2, 12, 72)
				.addBox(-18, -27, -37, 36, 9, 2).addBox(-18, -30, 35, 36, 12, 2)
				.addBox(-16, -32, -33, 32, 2, 8)
				.texOffs(0, DARK_WOOD)
				.addBox(-22, -12, -25, 44, 2, 2).addBox(-22, -12, 23, 44, 2, 2), PartPose.ZERO);

		// The canvas: two sides, two slopes and a flat top, bent over the wagon like an arch.
		wagon.addOrReplaceChild("canvas", CubeListBuilder.create().texOffs(0, CANVAS)
				.addBox(-20, -44, -24, 1, 14, 58).addBox(19, -44, -24, 1, 14, 58)
				.addBox(-10, -54, -24, 20, 1, 58), PartPose.ZERO);
		float slope = (float) Math.atan2(10, 10);
		wagon.addOrReplaceChild("canvas_left", CubeListBuilder.create().texOffs(0, CANVAS).addBox(-14, 0, -24, 14, 1, 58),
				PartPose.offsetAndRotation(-10, -54, 0, 0, 0, -slope));
		wagon.addOrReplaceChild("canvas_right", CubeListBuilder.create().texOffs(0, CANVAS).addBox(0, 0, -24, 14, 1, 58),
				PartPose.offsetAndRotation(10, -54, 0, 0, 0, slope));

		for (int i = 0; i < 4; i++) {
			PartDefinition wheel = wagon.addOrReplaceChild("wheel" + i, CubeListBuilder.create().texOffs(0, DARK_WOOD).addBox(-2, -2, -2, 4, 4, 4),
					PartPose.offset(i % 2 == 0 ? -22 : 22, -11, i < 2 ? -24 : 24));
			for (int k = 0; k < 8; k++) {
				CubeListBuilder part = CubeListBuilder.create().texOffs(0, DARK_WOOD).addBox(-1, -11, -4.4F, 2, 2, 9);
				if (k < 4) part.texOffs(0, PLANKS).addBox(-0.5F, -9.5F, -0.5F, 1, 19, 1);
				wheel.addOrReplaceChild("rim" + k, part, PartPose.rotation(k * Mth.PI / 4, 0, 0));
			}
		}

		CubeListBuilder raft = CubeListBuilder.create().texOffs(0, LOGS);
		for (int x = -27; x < 27; x += 6) raft.addBox(x, 0, -42, 6, 5, 84);
		raft.texOffs(0, PLANKS).addBox(-27, -1, -34, 54, 1, 4).addBox(-27, -1, 30, 54, 1, 4);
		root.addOrReplaceChild("raft", raft, PartPose.ZERO);

		// The shaft turns where it meets the wagon. The yoke lies across the necks of the oxen.
		PartDefinition team = root.addOrReplaceChild("team", CubeListBuilder.create().texOffs(0, DARK_WOOD)
				.addBox(-1, -17, -50, 2, 2, 52).addBox(-17, -28, -51, 34, 3, 3).addBox(-1, -26, -50, 2, 9, 2),
				PartPose.offset(0, 0, (float) (-Wagon.HITCH * 16)));
		for (int i = 0; i < 2; i++) {
			PartDefinition ox = team.addOrReplaceChild("ox" + i, CubeListBuilder.create()
					.texOffs(i * 100, HIDE).addBox(-6, -25, -12, 12, 13, 26)
					.texOffs(i * 100, HIDE).addBox(-4, -27, -11, 8, 3, 9)
					.texOffs(i * 100, HIDE).addBox(-0.5F, -23, 14, 1, 12, 1), PartPose.offset(i == 0 ? -10 : 10, 0, -38));
			ox.addOrReplaceChild("head", CubeListBuilder.create()
					.texOffs(i * 100, HIDE).addBox(-4, -4, -8, 8, 9, 8)
					.texOffs(0, HORN).addBox(-3, 1, -9.5F, 6, 4, 2)
					.texOffs(0, HORN).addBox(-8, -5, -4, 4, 2, 2).addBox(4, -5, -4, 4, 2, 2)
					.texOffs(0, HORN).addBox(-9, -8, -4, 2, 4, 2).addBox(7, -8, -4, 2, 4, 2)
					.texOffs(0, HOOF).addBox(-4.1F, -1.5F, -8.1F, 2, 2, 1).addBox(2.1F, -1.5F, -8.1F, 2, 2, 1), PartPose.offset(0, -22, -12));
			for (int leg = 0; leg < 4; leg++) {
				ox.addOrReplaceChild("leg" + leg, CubeListBuilder.create()
						.texOffs(i * 100, HIDE).addBox(-2, 0, -2, 4, 11, 4)
						.texOffs(0, HOOF).addBox(-2, 11, -2, 4, 2, 4),
						PartPose.offset(leg % 2 == 0 ? -4 : 4, -13, leg < 2 ? -9 : 11));
			}
		}
		return LayerDefinition.create(mesh, 256, 384);
	}

	@Override
	public void setupAnim(WagonRenderer.State state) {
		super.setupAnim(state);
		wagon.xRot = state.xRot * Mth.DEG_TO_RAD;
		raft.xRot = wagon.xRot;
		raft.visible = state.afloat;
		if (state.afloat) wagon.y = -1;
		else for (ModelPart wheel : wheels) wheel.xRot = state.wheels;

		team.yRot = state.oxenYaw * Mth.DEG_TO_RAD;
		team.xRot = state.oxenPitch * Mth.DEG_TO_RAD;
		// The oxen stay level, and their legs swing as far as the wheels turn.
		for (ModelPart ox : oxen) ox.xRot = -team.xRot * 0.6F;
		for (int i = 0; i < legs.size(); i++) legs.get(i).xRot = Mth.sin(state.wheels * 1.6F + (i % 4 == 0 || i % 4 == 3 ? 0 : Mth.PI) + i / 4) * 0.45F;
	}
}
