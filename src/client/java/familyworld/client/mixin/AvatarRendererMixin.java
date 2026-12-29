package familyworld.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import familyworld.PlayerProfile;
import familyworld.SuperMode;
import familyworld.client.FamilyWorldClient;
import familyworld.skill.Skills;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;

/** Copies the player's form, rank and look into the render state so {@code SuperModeLayer} can draw it. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
	private void familyworld$extractForm(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		state.setData(FamilyWorldClient.FORM, SuperMode.form(entity));
		state.setData(FamilyWorldClient.PROFILE, PlayerProfile.of(entity));
		state.setData(FamilyWorldClient.RANK, Skills.progress(entity, Skills.SUPER_MODE).rank());
	}
}
