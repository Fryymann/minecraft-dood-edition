package familyworld.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import familyworld.FamilyWorld;
import familyworld.Journey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Shows the way in the journey's world: an arrow that follows the trail around water and forest, and a beam of light at every stop.
 */
public final class TrailGuide {
	private static final String FILE = "/assets/familyworld/trails/159.txt";
	/** Further than this from the trail, in blocks, counts as off it. */
	private static final double ON_TRAIL = 16;
	/** How far along the trail the arrow points. Further cuts corners, closer makes it jumpy. */
	private static final double LOOK_AHEAD = 30;
	/** This close to the town, the journey is over and the arrow goes away. */
	private static final double ARRIVED = 48;
	private static final double BEAM_DISTANCE = 512;

	private static final Identifier ARROW = FamilyWorld.id("textures/gui/trail_arrow.png");
	private static final int ARROW_SIZE = 16;
	private static final int ON_COLOR = 0xFF7CE06A;
	private static final int OFF_COLOR = 0xFFFFA020;
	private static final int BEAM_COLOR = 0xFFFFD060;

	/** One step of the trail. {@code along} is its distance from the start. */
	private record Point(double x, double y, double z, double along, boolean stop) {
		double distance(Vec3 from) {
			return Math.hypot(x - from.x, z - from.z);
		}
	}

	/** Which way to go from where the player stands. {@code stop} counts from 1, and the last one is the town. */
	public record Guidance(double x, double z, double offTrail, int stop, int stops, double toStop) {
		public boolean onTrail() {
			return offTrail <= ON_TRAIL;
		}
	}

	private static final List<Point> TRAIL = load();
	private static final List<Point> STOPS = TRAIL.stream().filter(Point::stop).toList();

	/** Null when there is nothing to show. */
	private static Guidance guidance;

	private TrailGuide() {}

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> guidance = client.player != null && Journey.isHere(client.level) ? guide(client.player.position()) : null);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, FamilyWorld.id("trail"), TrailGuide::drawArrow);
		LevelRenderEvents.COLLECT_SUBMITS.register(TrailGuide::drawBeams);
	}

	public static Guidance guidance() {
		return guidance;
	}

	private static Guidance guide(Vec3 player) {
		int nearest = 0;
		for (int i = 1; i < TRAIL.size(); i++) {
			if (TRAIL.get(i).distance(player) < TRAIL.get(nearest).distance(player)) nearest = i;
		}
		Point here = TRAIL.get(nearest);
		if (TRAIL.getLast().along - here.along < ARRIVED) return null;

		int ahead = nearest;
		while (ahead < TRAIL.size() - 1 && TRAIL.get(ahead).along < here.along + LOOK_AHEAD) ahead++;
		int stop = 0;
		while (STOPS.get(stop).along <= here.along) stop++;
		Point target = TRAIL.get(ahead);
		return new Guidance(target.x, target.z, here.distance(player), stop + 1, STOPS.size(), STOPS.get(stop).along - here.along);
	}

	private static void drawArrow(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		Guidance way = guidance;
		if (way == null || client.player == null) return;

		Component where = way.onTrail() ? Component.translatable("hud.familyworld.trail.on")
				: Component.translatable("hud.familyworld.trail.off", Math.round(way.offTrail));
		Component next = way.stop == way.stops ? Component.translatable("hud.familyworld.trail.town", Math.round(way.toStop))
				: Component.translatable("hud.familyworld.trail.stop", way.stop, Math.round(way.toStop));
		int color = way.onTrail() ? ON_COLOR : OFF_COLOR;
		int width = Math.max(client.font.width(where), client.font.width(next));
		graphics.fill(4, 4, 46 + width, 38, 0x90000000);

		Vec3 eyes = client.player.getEyePosition(graphics.partialTicks());
		double direction = Math.atan2(-(way.x - eyes.x), way.z - eyes.z);
		float turn = (float) direction - client.player.getViewYRot(graphics.partialTicks()) * Mth.DEG_TO_RAD;
		graphics.pose().pushMatrix();
		graphics.pose().translate(21, 21);
		graphics.pose().rotate(turn);
		graphics.pose().scale(1.75F, 1.75F);
		graphics.blit(GuiPipeline.TEXTURED, ARROW, -ARROW_SIZE / 2, -ARROW_SIZE / 2, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, color);
		graphics.pose().popMatrix();

		graphics.text(client.font, where, 40, 11, color);
		graphics.text(client.font, next, 40, 23, 0xFFFFFFFF);
	}

	private static void drawBeams(LevelSubmitContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || !Journey.isHere(client.level)) return;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float time = Math.floorMod(client.level.getGameTime(), 40) + context.levelState().worldPartialTicks;
		PoseStack pose = context.poseStack();
		for (Point stop : STOPS) {
			double distance = stop.distance(camera);
			if (distance > BEAM_DISTANCE) continue;
			// Twice as wide as a beacon, and wider from far away, so that it is easy to see.
			float scale = (float) Math.max(2, distance / 48);
			pose.pushPose();
			pose.translate(stop.x - 0.5 - camera.x, stop.y - camera.y, stop.z - 0.5 - camera.z);
			BeaconRenderer.submitBeaconBeam(pose, context.submitNodeCollector(), BeaconRenderer.BEAM_LOCATION, 1, time, 0, BeaconRenderer.MAX_RENDER_Y, BEAM_COLOR, 0.2F * scale, 0.25F * scale);
			pose.popPose();
		}
	}

	private static List<Point> load() {
		List<Point> points = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(TrailGuide.class.getResourceAsStream(FILE), StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null; ) {
				if (line.startsWith("#")) continue;
				String[] parts = line.split(" ");
				double x = Integer.parseInt(parts[0]) + 0.5;
				double z = Integer.parseInt(parts[1]) + 0.5;
				Point last = points.isEmpty() ? null : points.getLast();
				double along = last == null ? 0 : last.along + Math.hypot(x - last.x, z - last.z);
				points.add(new Point(x, Integer.parseInt(parts[2]), z, along, parts.length > 3));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return List.copyOf(points);
	}
}
