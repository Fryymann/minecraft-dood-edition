package familyworld.skill;

import java.util.List;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * The materials that finish a rank. Each grows as a glowing crystal in a few biomes, in land nobody has visited yet.
 * How rare they are is the {@code chance} in {@code data/familyworld/worldgen/placed_feature}: one try in that many chunks.
 */
public final class RareFinds {
	public static final Item SUN_CRYSTAL = item("sun_crystal", Rarity.UNCOMMON);
	public static final Item FROST_CRYSTAL = item("frost_crystal", Rarity.RARE);
	public static final Block SUN_CRYSTAL_CLUSTER = cluster("sun_crystal_cluster", MapColor.GOLD);
	public static final Block FROST_CRYSTAL_CLUSTER = cluster("frost_crystal_cluster", MapColor.DIAMOND);

	/** Before grass and trees, so they never take the crystal's place. */
	private static final GenerationStep.Decoration WHEN = GenerationStep.Decoration.LOCAL_MODIFICATIONS;

	private RareFinds() { }

	public static void initialize() {
		BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.DESERT)
						.or(BiomeSelectors.tag(BiomeTags.IS_SAVANNA)).or(BiomeSelectors.tag(BiomeTags.IS_BADLANDS)),
				WHEN, placed("sun_crystal_cluster"));
		BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.FROZEN_PEAKS, Biomes.JAGGED_PEAKS, Biomes.ICE_SPIKES),
				WHEN, placed("frost_crystal_cluster"));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
				.register(output -> output.insertAfter(Items.AMETHYST_SHARD, SUN_CRYSTAL, FROST_CRYSTAL));
	}

	private static ResourceKey<PlacedFeature> placed(String name) {
		return ResourceKey.create(Registries.PLACED_FEATURE, FamilyWorld.id(name));
	}

	private static Item item(String name, Rarity rarity) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, FamilyWorld.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).rarity(rarity)
				.component(DataComponents.LORE, new ItemLore(List.of(
						Component.translatable("item.familyworld." + name + ".where").withStyle(ChatFormatting.GRAY),
						Component.translatable("item.familyworld." + name + ".use").withStyle(ChatFormatting.GRAY))))));
	}

	/** The crystal in the world has no item of its own, so it can't be placed again to make more. */
	private static Block cluster(String name, MapColor color) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, FamilyWorld.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new RareCrystalBlock(BlockBehaviour.Properties.of().setId(key)
				.mapColor(color).forceSolidOn().noOcclusion().sound(BlockSoundSets.AMETHYST_CLUSTER)
				.strength(1.0F).lightLevel(state -> 12).pushReaction(PushReaction.IMMOVEABLE)));
	}
}
