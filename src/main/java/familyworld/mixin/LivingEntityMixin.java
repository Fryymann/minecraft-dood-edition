package familyworld.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import familyworld.SuperMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Super mode takes a share off damage, after armor and enchantments. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyReturnValue(method = "getDamageAfterMagicAbsorb", at = @At("RETURN"))
	private float familyworld$protect(float damage, DamageSource source) {
		// Falling out of the world and /kill must still work, and hunger isn't an attack.
		if (!((Object) this instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_RESISTANCE)
				|| source.is(DamageTypeTags.BYPASSES_EFFECTS)) return damage;
		return damage * SuperMode.damageShare(player);
	}
}
