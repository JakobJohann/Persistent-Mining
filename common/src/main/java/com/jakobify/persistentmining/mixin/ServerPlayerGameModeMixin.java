package com.jakobify.persistentmining.mixin;

import com.jakobify.persistentmining.PersistentMining;
import com.jakobify.persistentmining.PersistentMiningConfig;
import com.jakobify.persistentmining.mining.StoredMiningProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @org.spongepowered.asm.mixin.Unique
    private int persistentMining$lastLoggedStage = Integer.MIN_VALUE;

    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;
    @Shadow private boolean isDestroyingBlock;
    @Shadow private boolean hasDelayedDestroy;
    @Shadow private int destroyProgressStart;
    @Shadow private int delayedTickStart;
    @Shadow private BlockPos destroyPos;
    @Shadow private BlockPos delayedDestroyPos;
    @Shadow private int gameTicks;
    @Shadow private int lastSentState;

    /**
     * Vanilla server block breaking state lives in ServerPlayerGameMode. Public
     * loader events do not expose enough detail to capture current destroy
     * progress or to suppress vanilla's delayed-destroy continuation path, so
     * this shared mixin bridges that server-only state into the common runtime.
     */
    @Inject(method = "tick", at = @At("TAIL"))
    private void persistentMining$tickPlayer(CallbackInfo callbackInfo) {
        PersistentMining.runtime().tickPlayer(this.player);
        if (!PersistentMiningConfig.get().debugLogging || !this.isDestroyingBlock || this.destroyPos == null) {
            return;
        }

        if (this.lastSentState >= 0 && this.lastSentState != this.persistentMining$lastLoggedStage && (this.lastSentState % 2 == 0 || this.lastSentState >= 9)) {
            this.persistentMining$lastLoggedStage = this.lastSentState;
            PersistentMining.LOGGER.info("[PersistentMining] Server mining stage {} for player {} at {}", this.lastSentState, this.player.getScoreboardName(), this.destroyPos);
        }
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"))
    private void persistentMining$captureProgressBeforeAction(BlockPos blockPos, ServerboundPlayerActionPacket.Action action, net.minecraft.core.Direction direction, int worldHeight, int sequence, CallbackInfo callbackInfo) {
        if (!PersistentMiningConfig.isEnabled()) {
            return;
        }

        if (PersistentMiningConfig.get().debugLogging && action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            PersistentMining.LOGGER.info("[PersistentMining] START_DESTROY_BLOCK received for player {} at {}", this.player.getScoreboardName(), blockPos);
        }

        if (action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK && this.isDestroyingBlock) {
            this.persistentMining$storeActiveProgress("abort");
            return;
        }

        if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK && this.isDestroyingBlock && !Objects.equals(this.destroyPos, blockPos)) {
            this.persistentMining$storeActiveProgress("switch_target");
        }
    }

    @Inject(method = "handleBlockBreakAction", at = @At("TAIL"))
    private void persistentMining$restoreProgressAfterStart(BlockPos blockPos, ServerboundPlayerActionPacket.Action action, net.minecraft.core.Direction direction, int worldHeight, int sequence, CallbackInfo callbackInfo) {
        if (!PersistentMiningConfig.isEnabled() || action != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            return;
        }

        if (!this.isDestroyingBlock || !Objects.equals(this.destroyPos, blockPos)) {
            return;
        }

        BlockState currentState = this.level.getBlockState(blockPos);
        if (currentState.isAir()) {
            return;
        }

        ItemStack currentTool = this.player.getMainHandItem();
        float currentProgressPerTick = currentState.getDestroyProgress(this.player, this.player.level(), blockPos);
        if (currentProgressPerTick <= 0.0F) {
            return;
        }

        StoredMiningProgress storedProgress = PersistentMining.runtime()
                .consumeMatchingProgress(this.player, this.level, blockPos, currentState, currentTool)
                .orElse(null);
        if (storedProgress == null) {
            return;
        }

        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] Stored progress {} found for player {} at {}", storedProgress.currentProgress(), this.player.getScoreboardName(), blockPos);
        }

        if (storedProgress.currentProgress() <= currentProgressPerTick) {
            return;
        }

        int effectiveTicks = Math.max(1, Mth.ceil(storedProgress.currentProgress() / currentProgressPerTick));
        this.destroyProgressStart = this.gameTicks - effectiveTicks + 1;
        this.persistentMining$lastLoggedStage = Integer.MIN_VALUE;

        int restoredStage = Mth.clamp((int) (storedProgress.currentProgress() * 10.0F), 0, 9);
        this.level.destroyBlockProgress(this.player.getId(), blockPos, restoredStage);
        this.lastSentState = restoredStage;

        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] Restored destroyProgressStart={} for player {} at {} using progress {}", this.destroyProgressStart, this.player.getScoreboardName(), blockPos, storedProgress.currentProgress());
        }
    }

    @Inject(method = "handleBlockBreakAction", at = @At("TAIL"))
    private void persistentMining$storeProgressAfterIncompleteStop(BlockPos blockPos, ServerboundPlayerActionPacket.Action action, net.minecraft.core.Direction direction, int worldHeight, int sequence, CallbackInfo callbackInfo) {
        if (!PersistentMiningConfig.isEnabled() || action != ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK) {
            return;
        }

        if (!this.hasDelayedDestroy || !Objects.equals(this.delayedDestroyPos, blockPos)) {
            return;
        }

        this.persistentMining$storeProgress(blockPos, this.delayedTickStart, "stop");
        this.hasDelayedDestroy = false;
        this.level.destroyBlockProgress(this.player.getId(), blockPos, -1);
        this.lastSentState = -1;
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void persistentMining$clearStoredProgressOnBreak(BlockPos blockPos, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
        if (callbackInfoReturnable.getReturnValue()) {
            if (PersistentMiningConfig.get().debugLogging) {
                PersistentMining.LOGGER.info("[PersistentMining] Vanilla completion reached for player {} at {}", this.player.getScoreboardName(), blockPos);
            }
            PersistentMining.runtime().clearProgress(this.player, this.level, blockPos);
        }
    }

    private void persistentMining$storeActiveProgress(String reason) {
        this.persistentMining$storeProgress(this.destroyPos, this.destroyProgressStart, reason);
    }

    private void persistentMining$storeProgress(BlockPos blockPos, int progressStartTick, String reason) {
        if (blockPos == null) {
            return;
        }

        BlockState currentState = this.level.getBlockState(blockPos);
        if (currentState.isAir()) {
            PersistentMining.runtime().clearProgress(this.player, this.level, blockPos);
            return;
        }

        float progressPerTick = currentState.getDestroyProgress(this.player, this.player.level(), blockPos);
        if (progressPerTick <= 0.0F) {
            return;
        }

        int elapsedTicks = this.gameTicks - progressStartTick + 1;
        if (elapsedTicks <= 0) {
            return;
        }

        float progress = progressPerTick * elapsedTicks;
        if (progress >= 1.0F) {
            PersistentMining.runtime().clearProgress(this.player, this.level, blockPos);
            return;
        }

        PersistentMining.runtime().storeProgress(this.player, this.level, blockPos, currentState, progress, this.player.getMainHandItem(), reason);
    }
}
