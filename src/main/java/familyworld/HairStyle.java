package familyworld;

import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * The hair a player can pick for their super mode. Each shape is built in {@code HairModel}.
 * Add new styles at the end, because they are sent between computers by number.
 */
public enum HairStyle implements StringRepresentable {
	SPIKY("spiky"),
	FLAME("flame"),
	LONG("long"),
	SHORT("short"),
	MOHAWK("mohawk"),
	/** Keeps the hair on the player's own skin. */
	NONE("none"),
	/** The hair on the player's own skin, in their hair colour. */
	DYED("dyed", true),
	CREW_CUT("crew_cut", true),
	SIDE_PART("side_part", true),
	SWEPT_BACK("swept_back", true),
	CURTAINS("curtains", true),
	PONYTAIL("ponytail", true);

	public static final Codec<HairStyle> CODEC = StringRepresentable.fromEnum(HairStyle::values);

	private final String name;
	private final boolean dyesSkin;

	HairStyle(String name) {
		this(name, false);
	}

	HairStyle(String name, boolean dyesSkin) {
		this.name = name;
		this.dyesSkin = dyesSkin;
	}

	/** Whether hair painted on the player's skin takes the hair colour too, so none of the old colour shows around the style. */
	public boolean dyesSkin() {
		return dyesSkin;
	}

	/** Whether the hair size setting does anything. */
	public boolean hasSize() {
		return this != NONE && this != DYED;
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
