package familyworld;

import familyworld.skill.RareFinds;
import familyworld.skill.SkillCommand;
import familyworld.skill.Skills;
import familyworld.wagon.Wagons;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public class FamilyWorld implements ModInitializer {
	public static final String MOD_ID = "familyworld";

	@Override
	public void onInitialize() {
		RareFinds.initialize();
		Skills.initialize();
		SkillCommand.initialize();
		SuperMode.initialize();
		SuperModeCommand.initialize();
		OldSaves.initialize();
		Wagons.initialize();
		Journey.initialize();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
