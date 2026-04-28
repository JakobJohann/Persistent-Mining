package com.jakobify.persistentmining.mixin.client;

import com.jakobify.persistentmining.PersistentMining;
import com.jakobify.persistentmining.PersistentMiningConfig;
import com.jakobify.persistentmining.client.mining.ClientPersistentMiningRuntime;
import com.jakobify.persistentmining.mining.StoredMiningProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Unique
    private final ClientPersistentMiningRuntime persistentMining$runtime = new ClientPersistentMiningRuntime();

    @Unique
    private int persistentMining$lastLoggedStage = Integer.MIN_VALUE;

    @Shadow private Minecraft minecraft;
    @Shadow private BlockPos destroyBlockPos;
    @Shadow private ItemStack destroyingItem;
    @Shadow private float destroyProgress;
    @Shadow private float destroyTicks;
    @Shadow private boolean isDestroying;

    @Shadow
    private boolean sameDestroyTarget(BlockPos blockPos) {
        throw new AssertionError();
    }

    @Shadow public abstract int getDestroyStage();

    @Inject(method = "tick", at = @At("TAIL"))
    private void persistentMining$tickClientRuntime(CallbackInfo callbackInfo) {
        if (this.minecraft.player != null && this.minecraft.level != null) {
            this.persistentMining$runtime.tick(this.minecraft.player, this.minecraft.level);
        }
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void persistentMining$storeBeforeSwitch(BlockPos blockPos, net.minecraft.core.Direction direction, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
        if (!PersistentMiningConfig.isEnabled() || !this.isDestroying || this.sameDestroyTarget(blockPos)) {
            return;
        }

        this.persistentMining$storeCurrentProgress("switch_target");
    }

    @Inject(method = "startDestroyBlock", at = @At("TAIL"))
    private void persistentMining$restoreClientProgress(BlockPos blockPos, net.minecraft.core.Direction direction, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
        if (!callbackInfoReturnable.getReturnValueZ() || !PersistentMiningConfig.isEnabled() || !this.isDestroying || this.minecraft.player == null || this.minecraft.level == null || !blockPos.equals(this.destroyBlockPos)) {
            return;
        }

        LocalPlayer player = this.minecraft.player;
        ClientLevel level = this.minecraft.level;
        BlockState currentState = level.getBlockState(blockPos);
        if (currentState.isAir()) {
            return;
        }

        float currentProgressPerTick = currentState.getDestroyProgress(player, player.level(), blockPos);
        if (currentProgressPerTick <= 0.0F) {
            return;
        }

        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] Client START_DESTROY_BLOCK at {}", blockPos);
        }

        StoredMiningProgress storedProgress = this.persistentMining$runtime
                .consumeMatchingProgress(player, level, blockPos, currentState, player.getMainHandItem())
                .orElse(null);
        if (storedProgress == null || storedProgress.currentProgress() <= currentProgressPerTick) {
            return;
        }

        this.destroyProgress = storedProgress.currentProgress();
        this.destroyTicks = Math.max(1.0F, Mth.ceil(storedProgress.currentProgress() / currentProgressPerTick));
        this.persistentMining$lastLoggedStage = Integer.MIN_VALUE;
        level.destroyBlockProgress(player.getId(), blockPos, this.getDestroyStage());

        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] Client restored progress {} at {} with destroyTicks {}", storedProgress.currentProgress(), blockPos, this.destroyTicks);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("TAIL"))
    private void persistentMining$logClientProgress(BlockPos blockPos, net.minecraft.core.Direction direction, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
        if (!PersistentMiningConfig.get().debugLogging || !this.isDestroying || !blockPos.equals(this.destroyBlockPos)) {
            return;
        }

        int stage = this.getDestroyStage();
        if (stage >= 0 && stage != this.persistentMining$lastLoggedStage && (stage % 2 == 0 || stage >= 9)) {
            this.persistentMining$lastLoggedStage = stage;
            PersistentMining.LOGGER.info("[PersistentMining] Client mining stage {} at {}", stage, blockPos);
        }
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void persistentMining$storeBeforeAbort(CallbackInfo callbackInfo) {
        if (!PersistentMiningConfig.isEnabled()) {
            return;
        }

        this.persistentMining$storeCurrentProgress("abort");
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void persistentMining$clearClientStoredProgress(BlockPos blockPos, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
        if (callbackInfoReturnable.getReturnValueZ() && this.minecraft.player != null && this.minecraft.level != null) {
            this.persistentMining$runtime.clearProgress(this.minecraft.player, this.minecraft.level, blockPos, "block broken");
        }
    }

    @Unique
    private void persistentMining$storeCurrentProgress(String reason) {
        if (!this.isDestroying || this.destroyBlockPos == null || this.destroyProgress <= 0.0F || this.destroyProgress >= 1.0F || this.minecraft.player == null || this.minecraft.level == null) {
            return;
        }

        BlockState currentState = this.minecraft.level.getBlockState(this.destroyBlockPos);
        this.persistentMining$runtime.storeProgress(this.minecraft.player, this.minecraft.level, this.destroyBlockPos, currentState, this.destroyProgress, this.destroyingItem, reason);
    }
}
