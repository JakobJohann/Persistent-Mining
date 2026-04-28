package com.jakobify.persistentmining.mixin;

import com.jakobify.persistentmining.PersistentMining;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow public ServerPlayer player;

    /**
     * Stored progress is intentionally memory-only for now, so disconnect is the
     * point where per-player state must be released on both dedicated servers
     * and integrated servers.
     */
    @Inject(method = "onDisconnect", at = @At("TAIL"))
    private void persistentMining$clearPlayerProgress(DisconnectionDetails disconnectionDetails, CallbackInfo callbackInfo) {
        PersistentMining.runtime().clearPlayer(this.player, "logout");
    }
}
