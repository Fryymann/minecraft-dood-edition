package familyworld.client.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.platform.NativeImage;

import familyworld.client.SkinHair;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;

/** Lets {@code SkinHair} see each downloaded skin before the game moves it to the graphics card. */
@Mixin(SkinTextureDownloader.class)
abstract class SkinTextureDownloaderMixin {
	@Inject(method = "registerTextureInManager", at = @At("HEAD"))
	private void familyworld$rememberSkin(ClientAsset.Texture skin, NativeImage image, CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> cir) {
		SkinHair.remember(skin.texturePath(), image);
	}
}
