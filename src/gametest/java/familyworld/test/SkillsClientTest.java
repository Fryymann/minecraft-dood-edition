package familyworld.test;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.SuperMode;
import familyworld.client.SkillsScreen;
import familyworld.skill.Energy;
import familyworld.skill.RareFinds;
import familyworld.skill.Skill;
import familyworld.skill.SkillProgress;
import familyworld.skill.Skills;
import familyworld.skill.Wayfaring;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Levels skills by playing, ranks them up from the screen, and checks saving and energy. */
public class SkillsClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival @a");
			world.getServer().runCommand("difficulty peaceful");
			context.waitTicks(20);
			superMode(context, world);
			energy(context, world);
			rankUp(context, world);
			looks(context, world);
			wayfaring(context, world);
			world.getServer().runOnServer(server -> Energy.set(player(server), 42));
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksDownload();
			expect(world, Skills.SUPER_MODE, new SkillProgress(5, 1, 0));
			SkillProgress wayfaring = progress(world, Skills.WAYFARING);
			check(wayfaring.level() > 1, "wayfaring was not saved: " + wayfaring);
			float energy = world.getServer().computeOnServer(server -> Energy.get(player(server)));
			check(energy >= 42 && energy < 70, "energy was not saved: " + energy);
			// Reopening the world doesn't make known places new again.
			context.waitTicks(45);
			expect(world, Skills.WAYFARING, wayfaring);
		}
	}

	private static void superMode(ClientGameTestContext context, TestSingleplayerContext world) {
		expect(world, Skills.SUPER_MODE, SkillProgress.START);
		double base = attack(world);
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(SuperMode.CHARGE_TICKS + 5);
		check(form(world) == SuperMode.SUPER, "did not transform");
		near(attack(world), base * 1.1, "damage at rank 1 level 1");
		int still = progress(world, Skills.SUPER_MODE).xp();
		context.waitTicks(60);
		check(progress(world, Skills.SUPER_MODE).xp() == still, "standing still gave points");
		context.getInput().holdKeyFor(InputConstants.KEY_W, 80);
		int moving = progress(world, Skills.SUPER_MODE).xp();
		check(moving >= still + 2 && moving <= still + 5, "walking for 4 seconds gave " + (moving - still) + " points");
		context.takeScreenshot("skills-1-energy-bar");

		// 20 points are needed for level 2, which must raise the damage while still transformed.
		world.getServer().runOnServer(server -> Skills.addXp(player(server), Skills.SUPER_MODE, 20));
		check(progress(world, Skills.SUPER_MODE).level() == 2, "no level up");
		near(attack(world), base * (1.1 + 0.1 / 9), "damage at rank 1 level 2");

		// Only a share of damage gets through, but falling out of the world is never softened.
		float[] taken = world.getServer().computeOnServer(server -> {
			ServerPlayer player = player(server);
			float[] result = new float[2];
			player.setHealth(20);
			player.damageCooldownTime = 0;
			player.hurtServer(player.level(), player.damageSources().magic(), 10);
			result[0] = 20 - player.getHealth();
			player.setHealth(20);
			player.damageCooldownTime = 0;
			player.hurtServer(player.level(), player.damageSources().fellOutOfWorld(), 10);
			result[1] = 20 - player.getHealth();
			player.setHealth(20);
			return result;
		});
		near(taken[0], 9.5, "damage taken");
		near(taken[1], 10, "void damage taken");
	}

	private static void energy(ClientGameTestContext context, TestSingleplayerContext world) {
		double[] energy = {energy(world), 0};
		check(energy[0] < 75, "super mode used no energy: " + energy[0]);
		near(context.computeOnClient(client -> Energy.get(client.player)), energy[0], "energy on the client");
		world.getServer().runOnServer(server -> Energy.set(player(server), 1));
		context.waitTicks(20);
		check(form(world) == SuperMode.BASE, "the form did not drop at zero energy");
		near(attack(world), 1, "damage after dropping");
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(5);
		check(form(world) == SuperMode.BASE, "transformed without energy");
		context.takeScreenshot("skills-2-no-energy");
		energy[0] = energy(world);
		context.waitTicks(40);
		near(energy(world), energy[0] + 2, "energy after two seconds");
	}

	private static void rankUp(ClientGameTestContext context, TestSingleplayerContext world) {
		openSkills(context);
		context.takeScreenshot("skills-3-screen");
		world.getServer().runOnServer(server -> Skills.addXp(player(server), Skills.SUPER_MODE, 5000));
		expect(world, Skills.SUPER_MODE, new SkillProgress(1, 10, 0));
		context.waitTicks(5);
		click(context, "Rank up!");
		context.waitTicks(5);
		expect(world, Skills.SUPER_MODE, new SkillProgress(1, 10, 0));
		// The wrong crystal doesn't work, and the right one is used up.
		world.getServer().runCommand("give @a familyworld:frost_crystal");
		check(!world.getServer().computeOnServer(server -> Skills.rankUp(player(server), Skills.SUPER_MODE)), "ranked up with the wrong crystal");
		world.getServer().runCommand("give @a familyworld:sun_crystal 2");
		context.waitTicks(5);
		context.takeScreenshot("skills-4-ready");
		click(context, "Rank up!");
		context.waitTicks(5);
		expect(world, Skills.SUPER_MODE, new SkillProgress(2, 1, 0));
		int left = world.getServer().computeOnServer(server -> player(server).getInventory().countItem(RareFinds.SUN_CRYSTAL));
		check(left == 1, "sun crystals left: " + left);

		world.getServer().runCommand("skills rank @a super_mode 3 10");
		context.waitTicks(5);
		context.takeScreenshot("skills-5-top-rank");
		check(!world.getServer().computeOnServer(server -> Skills.rankUp(player(server), Skills.SUPER_MODE)), "reached rank 4 by playing");
		click(context, "Wayfaring");
		context.waitTicks(5);
		context.takeScreenshot("skills-6-wayfaring");
		context.setScreen(() -> null);
	}

	/** One picture of super mode for each rank. */
	private static void looks(ClientGameTestContext context, TestSingleplayerContext world) {
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		world.getServer().runOnServer(server -> Energy.set(player(server), Energy.MAX));
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(SuperMode.CHARGE_TICKS + 10);
		for (int rank = 1; rank <= SkillProgress.MAX_RANK; rank++) {
			world.getServer().runCommand("skills rank @a super_mode " + rank);
			context.waitTicks(12);
			expect(world, Skills.SUPER_MODE, new SkillProgress(rank, 1, 0));
			context.takeScreenshot("skills-7-rank-" + rank);
		}
		near(attack(world), 2.6, "damage at rank 5");
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(5);
		near(attack(world), 1, "damage after powering down");
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private static void wayfaring(ClientGameTestContext context, TestSingleplayerContext world) {
		SkillProgress before = progress(world, Skills.WAYFARING);
		double speed = speed(world);
		// Eight blocks a tenth of a second, so each second is fast travel but not a teleport.
		for (int i = 0; i < 40; i++) {
			world.getServer().runCommand("execute as @a at @s run tp @s ~ ~ ~4");
			context.waitTicks(2);
		}
		check(world.getServer().computeOnServer(server -> Wayfaring.onTrail(player(server))), "no trail bonus after 160 blocks");
		context.waitTicks(3);
		check(speed(world) > speed * 1.02, "the trail bonus is not faster");
		context.takeScreenshot("skills-8-on-trail");
		SkillProgress after = progress(world, Skills.WAYFARING);
		check(after.level() > before.level() || after.xp() >= before.xp() + 2, "exploring gave nothing: " + before + " to " + after);
		float share = world.getServer().computeOnServer(server -> Wayfaring.hungerShare(player(server)));
		check(share < 0.91F, "hunger share on the trail is " + share);

		context.waitTicks(230);
		check(!world.getServer().computeOnServer(server -> Wayfaring.onTrail(player(server))), "the trail bonus never ended");
		near(speed(world), speed, "speed after resting");
		world.getServer().runOnServer(server -> Skills.addXp(player(server), Skills.WAYFARING, 10));
	}

	private static void openSkills(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(SkillsScreen.class);
		context.waitTicks(5);
	}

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

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static SkillProgress progress(TestSingleplayerContext world, Skill skill) {
		return world.getServer().computeOnServer(server -> Skills.progress(player(server), skill));
	}

	private static int form(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> SuperMode.form(player(server)));
	}

	private static double energy(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> (double) Energy.get(player(server)));
	}

	private static double attack(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> player(server).getAttributeValue(Attributes.ATTACK_DAMAGE));
	}

	private static double speed(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> player(server).getAttributeValue(Attributes.MOVEMENT_SPEED));
	}

	private static void expect(TestSingleplayerContext world, Skill skill, SkillProgress expected) {
		SkillProgress actual = progress(world, skill);
		check(actual.equals(expected), skill.id() + " is " + actual + ", expected " + expected);
	}

	private static void near(double actual, double expected, String what) {
		check(Math.abs(actual - expected) < 0.6 * (what.startsWith("energy") ? 1 : 0.02), what + " is " + actual + ", expected " + expected);
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
