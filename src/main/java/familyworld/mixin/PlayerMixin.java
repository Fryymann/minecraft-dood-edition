package familyworld.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import familyworld.skill.Wayfaring;
import familyworld.wagon.Camp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Wayfaring makes players less hungry on long walks, and monsters leave players in camp alone. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float familyworld$wayfaring(float amount) {
		return (Object) this instanceof ServerPlayer player ? amount * Wayfaring.hungerShare(player) : amount;
	}

	@ModifyReturnValue(method = "canBeSeenAsEnemy", at = @At("RETURN"))
	private boolean familyworld$safeInCamp(boolean seen) {
		return seen && !Camp.protects((Player) (Object) this);
	}
}
