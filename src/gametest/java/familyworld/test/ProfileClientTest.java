package familyworld.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.HairStyle;
import familyworld.PlayerProfile;
import familyworld.SuperMode;
import familyworld.client.ProfileScreen;
import familyworld.client.ProfileStore;
import familyworld.client.SkillsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;

/** Designs a look with the real mouse and keyboard, then checks that it is saved, shown and carried between worlds. */
public class ProfileClientTest implements FabricClientGameTest {
	private static final PlayerProfile DESIGNED =
			new PlayerProfile("Ultra Dood", HairStyle.FLAME, 100, 0x2F6BFF, 0xE8283C, 0, 0x12AB34, true);

	@Override
	public void runTest(ClientGameTestContext context) {
		try {
			run(context);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void run(ClientGameTestContext context) throws IOException {
		context.runOnClient(client -> Files.deleteIfExists(ProfileStore.file(client)));
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			world.getConnection().waitForChunksRender();
			expect(world, context, PlayerProfile.DEFAULT);

			// The menu key closes the menu, but not while typing a name. H no longer does anything.
			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitTicks(3);
			context.runOnClient(client -> {
				if (client.gui.screen() != null) throw new AssertionError("H opened " + client.gui.screen());
			});
			openEditor(context);
			click(context, "Name of your super mode");
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitTicks(3);
			context.waitForScreen(ProfileScreen.class);
			click(context, "My Look");
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitTicks(3);
			context.runOnClient(client -> {
				if (client.gui.screen() != null) throw new AssertionError("the menu key left open " + client.gui.screen());
			});

			// Cancelling must change nothing.
			openEditor(context);
			context.takeScreenshot("profile-1-editor-default");
			click(context, "Hair color #E8283C");
			click(context, "Cancel");
			context.waitTicks(5);
			expect(world, context, PlayerProfile.DEFAULT);

			openEditor(context);
			retype(context, "Name of your super mode", "Ultra Dood");
			click(context, "Hair: Spiky");
			click(context, "Hair color #2F6BFF");
			click(context, "Eye color #E8283C");
			retype(context, "Aura color", "#12ab34");
			click(context, "Lightning: OFF");

			// Visiting another tab keeps the changes, and the save below must include them.
			click(context, "Skills");
			context.waitForScreen(SkillsScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("menu-skills-tab");
			click(context, "My Look");
			context.waitForScreen(ProfileScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("profile-2-editor-designed");
			click(context, "Save");
			context.waitTicks(5);
			expect(world, context, DESIGNED);
			if (!context.computeOnClient(ProfileStore::load).equals(java.util.Optional.of(DESIGNED))) {
				throw new AssertionError("the profile was not written to this computer");
			}

			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.getInput().pressKey(InputConstants.KEY_G);
			context.waitTicks(SuperMode.CHARGE_TICKS + 10);
			context.takeScreenshot("profile-3-transformed");
			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			gallery(context, world);
		}

		// The world remembers the look even if the file on the computer is gone.
		context.runOnClient(client -> Files.delete(ProfileStore.file(client)));
		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksDownload();
			expect(world, context, DESIGNED);
		}

		// The file carries the look into a brand new world.
		context.runOnClient(client -> ProfileStore.save(client, DESIGNED));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			context.waitTicks(5);
			expect(world, context, DESIGNED);
		}

		// Damaged files fall back to defaults, one setting at a time where possible.
		context.runOnClient(client -> {
			Files.writeString(ProfileStore.file(client), "{not json");
			if (ProfileStore.load(client).isPresent()) throw new AssertionError("a damaged file was accepted");
			Files.writeString(ProfileStore.file(client), "{\"form_name\": \"Kid\", \"hair_style\": \"from_the_future\", \"hair_size\": 9000}");
			PlayerProfile loaded = ProfileStore.load(client).orElseThrow();
			if (!loaded.equals(PlayerProfile.DEFAULT.withFormName("Kid").withHairSize(PlayerProfile.MAX_HAIR_SIZE))) {
				throw new AssertionError("unexpected profile " + loaded);
			}

			// Looks saved before 0.4.0 keep everything except the old starting name.
			Files.writeString(ProfileStore.file(client), "{\"form_name\": \"Super Saiyan\", \"hair_color\": 3107839}");
			loaded = ProfileStore.load(client).orElseThrow();
			if (!loaded.equals(PlayerProfile.DEFAULT.withFormName("Super Mode").withHairColor(3107839))) {
				throw new AssertionError("unexpected profile " + loaded);
			}
			Files.delete(ProfileStore.file(client));
		});
	}

	/** One mannequin per hair style, from the front and from behind. */
	private static void gallery(ClientGameTestContext context, TestSingleplayerContext world) {
		int[] colors = {0xFFDD40, 0xE8283C, 0xF4F4F4, 0x3CD848, 0xFF6FB5, 0x2F6BFF};
		for (boolean back : List.of(false, true)) {
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				SuperMode.powerDown(player);
				BlockPos floor = player.blockPosition();
				for (HairStyle style : HairStyle.values()) {
					int i = style.ordinal();
					var mannequin = EntityTypes.MANNEQUIN.create(player.level(), EntitySpawnReason.COMMAND);
					mannequin.snapTo(floor.getX() + 0.5 + (i - 2.5) * 2.2, floor.getY(), floor.getZ() + (back ? -7 : 7), 180, 0);
					mannequin.setYHeadRot(180);
					mannequin.setAttached(SuperMode.FORM, SuperMode.SUPER);
					mannequin.setAttached(PlayerProfile.ATTACHMENT, PlayerProfile.DEFAULT.withHairStyle(style)
							.withHairColor(colors[i]).withAuraColor(colors[i]).withEyeColor(colors[(i + 3) % 6]));
					player.level().addFreshEntity(mannequin);
				}
			});
			context.runOnClient(client -> {
				client.player.setYRot(back ? 180 : 0);
				client.player.setXRot(-5);
			});
			context.waitTicks(20);
			context.takeScreenshot("profile-4-styles-" + (back ? "back" : "front"));
		}
	}

	private static void openEditor(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(SkillsScreen.class);
		context.waitTick();
		click(context, "My Look");
		context.waitForScreen(ProfileScreen.class);
		context.waitTicks(5);
	}

	/** Moves the mouse to the widget with this text and clicks it, as a player would. */
	private static void click(ClientGameTestContext context, String text) {
		double[] at = context.computeOnClient(client -> client.gui.screen().children().stream()
				.filter(child -> child instanceof AbstractWidget widget && widget.getMessage().getString().equals(text))
				.map(child -> (AbstractWidget) child)
				.map(widget -> new double[] {(widget.getX() + widget.getWidth() / 2.0) * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
						(widget.getY() + widget.getHeight() / 2.0) * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()})
				.findFirst().orElseThrow(() -> new AssertionError("no widget says " + text)));
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
	}

	private static void retype(ClientGameTestContext context, String box, String text) {
		click(context, box);
		context.getInput().pressKey(InputConstants.KEY_END);
		for (int i = 0; i < PlayerProfile.MAX_NAME; i++) context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
		context.getInput().typeChars(text);
	}

	private static void expect(TestSingleplayerContext world, ClientGameTestContext context, PlayerProfile expected) {
		PlayerProfile onServer = world.getServer().computeOnServer(server -> PlayerProfile.of(server.getPlayerList().getPlayers().getFirst()));
		PlayerProfile onClient = context.computeOnClient(client -> PlayerProfile.of(client.player));
		if (!expected.equals(onServer)) throw new AssertionError("server has " + onServer + ", expected " + expected);
		if (!expected.equals(onClient)) throw new AssertionError("client has " + onClient + ", expected " + expected);
	}
}
