package familyworld.client;

import com.mojang.blaze3d.platform.InputConstants;

import familyworld.FamilyWorld;
import familyworld.TogglePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public class FamilyWorldClient implements ClientModInitializer {
	public static final RenderStateDataKey<Integer> FORM = RenderStateDataKey.create(() -> "familyworld saiyan form");

	private static final KeyMapping TRANSFORM = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.familyworld.transform", InputConstants.Type.KEYBOARD, InputConstants.KEY_G,
			KeyMapping.Category.register(FamilyWorld.id("main"))));

	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(HairModel.LAYER, HairModel::createLayer);
		ModelLayerRegistry.registerModelLayer(AuraModel.LAYER, AuraModel::createLayer);

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new SaiyanLayer(avatar, context.getModelSet()));
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (TRANSFORM.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(TogglePayload.TYPE)) {
					ClientPlayNetworking.send(TogglePayload.INSTANCE);
				}
			}
		});
	}
}
