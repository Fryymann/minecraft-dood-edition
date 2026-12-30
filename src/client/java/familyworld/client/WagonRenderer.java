package familyworld.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import familyworld.FamilyWorld;
import familyworld.wagon.Wagon;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class WagonRenderer extends EntityRenderer<Wagon, WagonRenderer.State> {
	private static final Identifier TEXTURE = FamilyWorld.id("textures/entity/wagon.png");

	public static class State extends EntityRenderState {
		public float yRot;
		public float xRot;
		public float wheels;
		public boolean afloat;
		/** Compared with the wagon, in degrees. */
		public float oxenYaw;
		public float oxenPitch;
		public List<BlockPos> inTheWay = List.of();
		public Vec3 position = Vec3.ZERO;
	}

	private static final VoxelShape BLOCK = Shapes.create(new AABB(0, 0, 0, 1, 1, 1).inflate(0.01));
	private static final int IN_THE_WAY = 0xFFFFA020;

	private final WagonModel model;

	public WagonRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new WagonModel(context.bakeLayer(WagonModel.LAYER));
		this.shadowRadius = 1.8F;
	}

	/** The oxen and the blocks to clear reach further than the wagon itself. */
	@Override
	protected AABB getBoundingBoxForCulling(Wagon wagon, float partialTicks) {
		return super.getBoundingBoxForCulling(wagon, partialTicks).inflate(16, 6, 16);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Wagon wagon, State state, float partialTicks) {
		super.extractRenderState(wagon, state, partialTicks);
		state.yRot = wagon.getYRot(partialTicks);
		state.xRot = wagon.getXRot(partialTicks);
		state.wheels = wagon.wheels(partialTicks);
		state.afloat = wagon.isAfloat();
		state.oxenYaw = Mth.wrapDegrees(wagon.oxenYaw(partialTicks) - state.yRot);
		state.oxenPitch = wagon.oxenPitch(partialTicks);
		state.inTheWay = wagon.inTheWay();
		state.position = new Vec3(state.x, state.y, state.z);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.YP, 180 - state.yRot);
		poseStack.scale(-1, -1, 1);
		collector.submitModel(model, state, poseStack, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		for (BlockPos pos : state.inTheWay) {
			poseStack.pushPose();
			poseStack.translate(pos.getX() - state.position.x, pos.getY() - state.position.y, pos.getZ() - state.position.z);
			collector.submitShapeOutline(poseStack, BLOCK, RenderTypes.lines(), IN_THE_WAY, 4, false);
			poseStack.popPose();
		}
		super.submit(state, poseStack, collector, camera);
	}
}
