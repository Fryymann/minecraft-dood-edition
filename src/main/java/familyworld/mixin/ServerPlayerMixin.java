package familyworld.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import familyworld.wagon.Camp;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** Everyone comes back at the wagon, not at their bed. A world without a wagon works as usual. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
	private void familyworld$respawnAtWagon(boolean consumeSpawnBlock, TeleportTransition.PostTeleportTransition after,
			CallbackInfoReturnable<TeleportTransition> info) {
		MinecraftServer server = ((ServerPlayer) (Object) this).level().getServer();
		Vec3 spot = Camp.respawnSpot(server);
		if (spot != null) info.setReturnValue(new TeleportTransition(server.overworld(), spot, Vec3.ZERO, 0, 0, after));
	}
}
