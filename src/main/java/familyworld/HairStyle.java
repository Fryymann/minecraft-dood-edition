package familyworld;

import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/** The hair a player can pick for their super mode. Each shape is built in {@code HairModel}. */
public enum HairStyle implements StringRepresentable {
	SPIKY("spiky"),
	FLAME("flame"),
	LONG("long"),
	SHORT("short"),
	MOHAWK("mohawk"),
	/** Keeps the hair on the player's own skin. */
	NONE("none");

	public static final Codec<HairStyle> CODEC = StringRepresentable.fromEnum(HairStyle::values);

	private final String name;

	HairStyle(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public Component label() {
		return Component.translatable("hair.familyworld." + name);
	}

	/** An unknown number, such as one from a newer version of the mod, becomes the first style. */
	static HairStyle byNumber(int number) {
		return number >= 0 && number < values().length ? values()[number] : SPIKY;
	}
}
