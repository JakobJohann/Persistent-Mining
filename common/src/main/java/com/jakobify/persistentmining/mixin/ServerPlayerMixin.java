package com.jakobify.persistentmining.mixin;

import com.jakobify.persistentmining.PersistentMining;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    /**
     * Stored progress should not survive player death. Hooking the server-side
     * death path keeps this behavior identical on Fabric and NeoForge without
     * introducing loader-specific event code.
     */
    @Inject(method = "die", at = @At("HEAD"))
    private void persistentMining$clearProgressOnDeath(DamageSource damageSource, CallbackInfo callbackInfo) {
        PersistentMining.runtime().clearPlayer((ServerPlayer) (Object) this, "death");
    }
}
