package familyworld.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import familyworld.skill.Wayfaring;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Wayfaring makes players less hungry on long walks. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float familyworld$wayfaring(float amount) {
		return (Object) this instanceof ServerPlayer player ? amount * Wayfaring.hungerShare(player) : amount;
	}
}
