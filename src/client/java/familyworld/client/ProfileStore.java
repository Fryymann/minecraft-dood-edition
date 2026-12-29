package familyworld.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;

import org.slf4j.Logger;

import familyworld.PlayerProfile;
import familyworld.ProfilePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** Keeps the player's profile in the game's config folder, one file per Minecraft account, so people can share a computer. */
public final class ProfileStore {
	private static final Logger LOGGER = LogUtils.getLogger();

	private ProfileStore() { }

	public static Path file(Minecraft client) {
		return FabricLoader.getInstance().getConfigDir().resolve("familyworld").resolve("profiles")
				.resolve(client.getUser().getProfileId() + ".json");
	}

	/** Empty if this player has not saved a profile on this computer, or the file is damaged. */
	public static Optional<PlayerProfile> load(Minecraft client) {
		Path file = file(client);
		if (!Files.exists(file)) return Optional.empty();
		try {
			return PlayerProfile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file)))
					.resultOrPartial(error -> LOGGER.warn("Could not read {}: {}", file, error));
		} catch (IOException | JsonParseException e) {
			LOGGER.warn("Could not read {}", file, e);
			return Optional.empty();
		}
	}

	public static void save(Minecraft client, PlayerProfile profile) throws IOException {
		Path file = file(client);
		Files.createDirectories(file.getParent());
		String json = new GsonBuilder().setPrettyPrinting().create()
				.toJson(PlayerProfile.CODEC.encodeStart(JsonOps.INSTANCE, profile).getOrThrow());
		// Write a copy first, so a crash halfway through can't damage the saved profile.
		Path copy = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(copy, json);
		Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Tells the world we are in, which passes the profile on to everyone else there. */
	public static void send(PlayerProfile profile) {
		if (ClientPlayNetworking.canSend(ProfilePayload.TYPE)) ClientPlayNetworking.send(new ProfilePayload(profile));
	}
}
