package familyworld.client;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.FamilyWorld;
import familyworld.HairStyle;
import familyworld.PlayerProfile;
import familyworld.TogglePayload;
import familyworld.wagon.OpenWagonPayload;
import familyworld.wagon.Wagon;
import familyworld.wagon.Wagons;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public class FamilyWorldClient implements ClientModInitializer {
	public static final RenderStateDataKey<Integer> FORM = RenderStateDataKey.create(() -> "familyworld super mode form");
	public static final RenderStateDataKey<PlayerProfile> PROFILE = RenderStateDataKey.create(() -> "familyworld profile");

	/** Super mode rank, which adds to the look. */
	public static final RenderStateDataKey<Integer> RANK = RenderStateDataKey.create(() -> "familyworld super mode rank");

	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(FamilyWorld.id("main"));

	private static final KeyMapping TRANSFORM = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.familyworld.transform", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, KEYS));
	static final KeyMapping MENU = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.familyworld.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, KEYS));

	@Override
	public void onInitializeClient() {
		for (HairStyle style : HairStyle.values()) {
			ModelLayerRegistry.registerModelLayer(HairModel.layer(style), () -> HairModel.createLayer(style));
		}
		ModelLayerRegistry.registerModelLayer(SuperModeLayer.SKIN_HAIR,
				() -> LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(0.02F), false), 64, 64));
		ModelLayerRegistry.registerModelLayer(EyesModel.WHITES, () -> EyesModel.createLayer(2));
		ModelLayerRegistry.registerModelLayer(EyesModel.IRISES, () -> EyesModel.createLayer(1));
		ModelLayerRegistry.registerModelLayer(AuraModel.LAYER, AuraModel::createLayer);
		ModelLayerRegistry.registerModelLayer(ShardsModel.LAYER, ShardsModel::createLayer);
		ModelLayerRegistry.registerModelLayer(WagonModel.LAYER, WagonModel::createLayer);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Wagons.WAGON, WagonRenderer::new);
		EnergyBar.register();
		TrailGuide.register();
		ClientPlayNetworking.registerGlobalReceiver(OpenWagonPayload.TYPE, (payload, context) -> {
			if (context.player().level().getEntity(payload.wagon()) instanceof Wagon wagon) context.client().gui.setScreen(new WagonScreen(context.player(), wagon));
		});

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new SuperModeLayer(avatar, context.getModelSet()));
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (TRANSFORM.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(TogglePayload.TYPE)) {
					ClientPlayNetworking.send(TogglePayload.INSTANCE);
				}
			}
			while (MENU.consumeClick()) {
				if (client.player != null) MenuScreen.open(client, client.player);
			}
		});

		// The file on this computer follows the player into every world they join.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ProfileStore.load(client).ifPresent(ProfileStore::send));
	}
}
