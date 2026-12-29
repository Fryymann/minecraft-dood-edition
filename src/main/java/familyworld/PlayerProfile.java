package familyworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One player's personal settings: what their super mode is called and how it looks.
 * It only changes looks. Strength and speed come from skill ranks, see {@link SuperModeSkill}.
 *
 * <p>To add a setting, add it here, to both codecs, and to {@code ProfileScreen}.
 */
public record PlayerProfile(String formName, HairStyle hairStyle, int hairSize, int hairColor, int eyeColor, int eyeHeight,
		int auraColor, boolean lightning) {
	public static final int MAX_NAME = 24;
	static final String DEFAULT_NAME = "Super Mode";
	/** Spike length, in percent. */
	public static final int MIN_HAIR_SIZE = 50;
	public static final int MAX_HAIR_SIZE = 150;
	/** How many skin pixels the eyes can move up or down from their usual row. */
	public static final int MAX_EYE_HEIGHT = 2;

	public static final PlayerProfile DEFAULT =
			new PlayerProfile(DEFAULT_NAME, HairStyle.SPIKY, 100, 0xFFDD40, 0x18C8B8, 0, 0xFFB928, false);

	/** For the file on the player's computer and for the world save. A missing or unreadable setting gets its default. */
	public static final Codec<PlayerProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.xmap(OldSaves::formName, name -> name).lenientOptionalFieldOf("form_name", DEFAULT.formName).forGetter(PlayerProfile::formName),
			HairStyle.CODEC.lenientOptionalFieldOf("hair_style", DEFAULT.hairStyle).forGetter(PlayerProfile::hairStyle),
			Codec.INT.lenientOptionalFieldOf("hair_size", DEFAULT.hairSize).forGetter(PlayerProfile::hairSize),
			Codec.INT.lenientOptionalFieldOf("hair_color", DEFAULT.hairColor).forGetter(PlayerProfile::hairColor),
			Codec.INT.lenientOptionalFieldOf("eye_color", DEFAULT.eyeColor).forGetter(PlayerProfile::eyeColor),
			Codec.INT.lenientOptionalFieldOf("eye_height", DEFAULT.eyeHeight).forGetter(PlayerProfile::eyeHeight),
			Codec.INT.lenientOptionalFieldOf("aura_color", DEFAULT.auraColor).forGetter(PlayerProfile::auraColor),
			Codec.BOOL.lenientOptionalFieldOf("lightning", DEFAULT.lightning).forGetter(PlayerProfile::lightning)
	).apply(i, PlayerProfile::new));

	/** For sending between computers. */
	public static final StreamCodec<ByteBuf, PlayerProfile> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_NAME), PlayerProfile::formName,
			ByteBufCodecs.VAR_INT.map(HairStyle::byNumber, HairStyle::ordinal), PlayerProfile::hairStyle,
			ByteBufCodecs.VAR_INT, PlayerProfile::hairSize,
			ByteBufCodecs.INT, PlayerProfile::hairColor,
			ByteBufCodecs.INT, PlayerProfile::eyeColor,
			ByteBufCodecs.INT, PlayerProfile::eyeHeight,
			ByteBufCodecs.INT, PlayerProfile::auraColor,
			ByteBufCodecs.BOOL, PlayerProfile::lightning,
			PlayerProfile::new);

	/** Saved with the player in the world, and visible to every player so they all see the same look. */
	public static final AttachmentType<PlayerProfile> ATTACHMENT = AttachmentRegistry.create(FamilyWorld.id("profile"),
			b -> b.persistent(CODEC).copyOnDeath().syncWith(STREAM_CODEC, AttachmentSyncPredicate.all()));

	/** Profiles come from files and from other computers, so every value is forced into its allowed range here. */
	public PlayerProfile {
		formName = cleanName(formName);
		hairSize = Math.clamp(hairSize, MIN_HAIR_SIZE, MAX_HAIR_SIZE);
		hairColor &= 0xFFFFFF;
		eyeColor &= 0xFFFFFF;
		eyeHeight = Math.clamp(eyeHeight, -MAX_EYE_HEIGHT, MAX_EYE_HEIGHT);
		auraColor &= 0xFFFFFF;
	}

	public static PlayerProfile of(net.minecraft.world.entity.Entity entity) {
		return entity.getAttachedOrElse(ATTACHMENT, DEFAULT);
	}

	private static String cleanName(String name) {
		StringBuilder clean = new StringBuilder();
		name.strip().codePoints()
				.filter(c -> c != '\u00A7' && !Character.isISOControl(c))
				.forEach(c -> {
					if (clean.length() + Character.charCount(c) <= MAX_NAME) clean.appendCodePoint(c);
				});
		return clean.isEmpty() ? DEFAULT_NAME : clean.toString();
	}

	public PlayerProfile withFormName(String value) {
		return new PlayerProfile(value, hairStyle, hairSize, hairColor, eyeColor, eyeHeight, auraColor, lightning);
	}

	public PlayerProfile withHairStyle(HairStyle value) {
		return new PlayerProfile(formName, value, hairSize, hairColor, eyeColor, eyeHeight, auraColor, lightning);
	}

	public PlayerProfile withHairSize(int value) {
		return new PlayerProfile(formName, hairStyle, value, hairColor, eyeColor, eyeHeight, auraColor, lightning);
	}

	public PlayerProfile withHairColor(int value) {
		return new PlayerProfile(formName, hairStyle, hairSize, value, eyeColor, eyeHeight, auraColor, lightning);
	}

	public PlayerProfile withEyeColor(int value) {
		return new PlayerProfile(formName, hairStyle, hairSize, hairColor, value, eyeHeight, auraColor, lightning);
	}

	public PlayerProfile withEyeHeight(int value) {
		return new PlayerProfile(formName, hairStyle, hairSize, hairColor, eyeColor, value, auraColor, lightning);
	}

	public PlayerProfile withAuraColor(int value) {
		return new PlayerProfile(formName, hairStyle, hairSize, hairColor, eyeColor, eyeHeight, value, lightning);
	}

	public PlayerProfile withLightning(boolean value) {
		return new PlayerProfile(formName, hairStyle, hairSize, hairColor, eyeColor, eyeHeight, auraColor, value);
	}
}
