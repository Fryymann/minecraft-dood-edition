package familyworld.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;

import familyworld.FamilyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Finds the hair painted on a player's skin and makes a grey copy of only that hair, which {@code SuperModeLayer} tints.
 *
 * <p>A skin doesn't say which pixels are hair, so this goes by colour. The top of the head shows the hair colours and the
 * lower face shows the skin colours. Hair is whatever is closer to the first, and connected to the top of the head, or to the
 * neck for long hair painted on the body.
 */
public final class SkinHair {
	private static final int WIDTH = 64;
	/** The rows of a skin that hold the head, the body and their outer layers. */
	private static final int HEIGHT = 48;
	/** How far the outer layer of the head and of the body is from the layer below it. */
	private static final int HAT = 32;
	private static final int JACKET = 16 * WIDTH;
	/** If more of the body than this matches the hair, it is a shirt in the same colour. */
	private static final double MAX_BODY = 0.4;
	/** The largest difference from a hair colour that still counts as hair. Black to white is about 765. */
	private static final double MAX_DIFFERENCE = 60;

	/** The pixels of skins from the internet, which are gone from memory once they are on the graphics card. */
	private static final Map<Identifier, int[]> DOWNLOADED = new ConcurrentHashMap<>();
	private static final Map<Identifier, Optional<Identifier>> TEXTURES = new HashMap<>();

	private SkinHair() { }

	/** Called with every skin the game downloads, from any thread. */
	public static void remember(Identifier skin, NativeImage image) {
		int[] pixels = pixels(image);
		if (pixels != null) DOWNLOADED.put(skin, pixels);
	}

	/** The grey hair of this skin, or null if it has none that we can find. Only for the render thread. */
	public static Identifier texture(PlayerSkin skin) {
		return TEXTURES.computeIfAbsent(skin.body().texturePath(), SkinHair::create).orElse(null);
	}

	private static Optional<Identifier> create(Identifier skin) {
		int[] pixels = DOWNLOADED.containsKey(skin) ? DOWNLOADED.get(skin) : readBuiltIn(skin);
		if (pixels == null) return Optional.empty();
		BitSet hair = find(pixels);
		if (hair.isEmpty()) return Optional.empty();

		// Dark hair must come out as bright as fair hair, so only the differences within the hair are kept.
		double average = hair.stream().mapToDouble(i -> brightness(pixels[i])).average().orElseThrow();
		Identifier id = FamilyWorld.id("skin_hair/" + skin.getNamespace() + "/" + skin.getPath());
		try (NativeImage image = new NativeImage(WIDTH, WIDTH, true)) {
			hair.stream().forEach(i -> {
				int grey = (int) Math.clamp(225 + (brightness(pixels[i]) - average) * 1.6, 110, 255);
				image.setPixel(i % WIDTH, i / WIDTH, ARGB.color(grey, grey, grey));
			});
			Minecraft.getInstance().getTextureManager().registerProvider(id,
					new ExternalTextureProvider(TextureResources.from2dImage(id::toString, image)));
		}
		return Optional.of(id);
	}

	private static int[] readBuiltIn(Identifier skin) {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(skin); NativeImage image = NativeImage.read(in)) {
			return pixels(image);
		} catch (IOException e) {
			LogUtils.getLogger().warn("Could not read the skin {}", skin, e);
			return null;
		}
	}

	private static int[] pixels(NativeImage image) {
		if (image.getWidth() != WIDTH || image.getHeight() != WIDTH) return null;
		int[] pixels = new int[WIDTH * HEIGHT];
		for (int i = 0; i < pixels.length; i++) pixels[i] = image.getPixel(i % WIDTH, i / WIDTH);
		return pixels;
	}

	/** @param pixels the top 48 rows of a skin; the result uses the same indexes */
	public static BitSet find(int[] pixels) {
		int[] hairColors = new int[64];
		for (int i = 0; i < 64; i++) {
			int at = 8 + i % 8 + i / 8 * WIDTH;
			hairColors[i] = visible(pixels[at + HAT]) ? pixels[at + HAT] : pixels[at];
		}
		int[] skinColors = new int[8];
		for (int i = 0; i < 8; i++) skinColors[i] = pixels[10 + i % 4 + (13 + i / 4) * WIDTH];

		BitSet matches = new BitSet();
		for (int i = 0; i < pixels.length; i++) {
			if (!visible(pixels[i])) continue;
			double toHair = closest(pixels[i], hairColors);
			if (toHair < MAX_DIFFERENCE && toHair < closest(pixels[i], skinColors)) matches.set(i);
		}

		BitSet hair = new BitSet();
		// The top of the head.
		for (int y = 0; y < 8; y++) {
			for (int x = 8; x < 16; x++) {
				for (int i : new int[] {x + y * WIDTH, x + HAT + y * WIDTH}) hair.set(i, matches.get(i));
			}
		}
		followDown(matches, hair, 0, 32, 8, 16, HAT);
		if (hair.isEmpty()) return hair;
		BitSet body = new BitSet();
		if (followDown(matches, body, 16, 24, 20, 32, JACKET) <= MAX_BODY * 24 * 12) hair.or(body);
		return hair;
	}

	/**
	 * Adds the matching pixels that are connected to the top row of the head or body, so dark eyes, beards and belts are left out.
	 * The four sides are next to each other on the skin, as one strip that wraps around.
	 *
	 * @param outer how far the outer layer is from this one
	 * @return how many places on the strip have hair, on either layer
	 */
	private static int followDown(BitSet matches, BitSet hair, int left, int width, int top, int bottom, int outer) {
		BitSet seen = new BitSet();
		ArrayDeque<Integer> next = new ArrayDeque<>();
		for (int x = 0; x < width; x++) next.add(left + x + top * WIDTH);
		while (!next.isEmpty()) {
			int i = next.pop();
			if (seen.get(i) || !matches.get(i) && !matches.get(i + outer)) continue;
			seen.set(i);
			if (matches.get(i)) hair.set(i);
			if (matches.get(i + outer)) hair.set(i + outer);
			int x = i % WIDTH - left;
			int row = i - x;
			next.add(row + (x + 1) % width);
			next.add(row + (x + width - 1) % width);
			if (i / WIDTH > top) next.add(i - WIDTH);
			if (i / WIDTH < bottom - 1) next.add(i + WIDTH);
		}
		return seen.cardinality();
	}

	private static boolean visible(int color) {
		return ARGB.alpha(color) > 127;
	}

	private static double brightness(int color) {
		return 0.3 * ARGB.red(color) + 0.59 * ARGB.green(color) + 0.11 * ARGB.blue(color);
	}

	private static double closest(int color, int[] others) {
		double closest = Double.MAX_VALUE;
		for (int other : others) closest = Math.min(closest, difference(color, other));
		return closest;
	}

	/** Roughly how different two colours look, by weighting red, green and blue the way eyes do. */
	private static double difference(int a, int b) {
		double red = (ARGB.red(a) + ARGB.red(b)) / 2.0;
		int dr = ARGB.red(a) - ARGB.red(b);
		int dg = ARGB.green(a) - ARGB.green(b);
		int db = ARGB.blue(a) - ARGB.blue(b);
		return Math.sqrt((2 + red / 256) * dr * dr + 4 * dg * dg + (2 + (255 - red) / 256) * db * db);
	}
}
