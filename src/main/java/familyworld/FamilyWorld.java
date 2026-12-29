package familyworld;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public class FamilyWorld implements ModInitializer {
	public static final String MOD_ID = "familyworld";

	@Override
	public void onInitialize() {
		SuperMode.initialize();
		SuperModeCommand.initialize();
		OldSaves.initialize();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
