package com.jakobify.persistentmining.client.mining;

import com.jakobify.persistentmining.PersistentMining;
import com.jakobify.persistentmining.PersistentMiningConfig;
import com.jakobify.persistentmining.mining.MiningProgressDecay;
import com.jakobify.persistentmining.mining.MiningTargetKey;
import com.jakobify.persistentmining.mining.PlayerMiningProgressManager;
import com.jakobify.persistentmining.mining.StoredMiningProgress;
import com.jakobify.persistentmining.mining.StoredToolIdentity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ClientPersistentMiningRuntime {
    private final PlayerMiningProgressManager progressManager = new PlayerMiningProgressManager();

    public void tick(LocalPlayer player, ClientLevel level) {
        if (!PersistentMiningConfig.isEnabled() || player == null || level == null) {
            return;
        }

        if (!isPlayerEligible(player)) {
            clearAll("player became ineligible");
            return;
        }

        long currentTick = level.getGameTime();
        progressManager.clearExpiredProgress(currentTick);

        UUID playerId = player.getUUID();
        ResourceLocation currentDimension = level.dimension().location();
        double maxDistanceSqr = PersistentMiningConfig.get().maxDistance * PersistentMiningConfig.get().maxDistance;

        for (StoredMiningProgress storedProgress : progressManager.getPlayerProgress(playerId)) {
            if (isExpired(storedProgress, currentTick)) {
                removeProgress(playerId, storedProgress.targetKey(), "expired");
                continue;
            }

            if (!storedProgress.dimensionId().equals(currentDimension)) {
                continue;
            }

            if (clearIfBlockStateInvalid(player, level, storedProgress)) {
                continue;
            }

            if (MiningProgressDecay.applyDecayIfDue(storedProgress, currentTick) && storedProgress.currentProgress() <= 0.0F) {
                removeProgress(playerId, storedProgress.targetKey(), "decayed to zero");
                continue;
            }

            if (PersistentMiningConfig.get().resetOnMoveAway && player.position().distanceToSqr(storedProgress.blockPos().getCenter()) > maxDistanceSqr) {
                removeProgress(playerId, storedProgress.targetKey(), "distance mismatch");
            }
        }
    }

    public void storeProgress(LocalPlayer player, ClientLevel level, BlockPos blockPos, BlockState blockState, float progress, ItemStack toolStack, String reason) {
        if (!PersistentMiningConfig.isEnabled() || !isPlayerEligible(player) || !isValidStoredBlock(player, level, blockPos, blockState)) {
            return;
        }

        float clampedProgress = Mth.clamp(progress, 0.0F, 0.9999F);
        if (clampedProgress <= 0.0F) {
            return;
        }

        StoredMiningProgress storedProgress = new StoredMiningProgress(
                blockPos,
                level.dimension().location(),
                BuiltInRegistries.BLOCK.getKey(blockState.getBlock()),
                clampedProgress,
                clampedProgress,
                level.getGameTime(),
                MiningProgressDecay.initialNextDecayTick(level.getGameTime()),
                createToolIdentity(toolStack)
        );
        progressManager.updateProgress(player.getUUID(), storedProgress);
        debug("Client stored mining progress {} at {} ({})", clampedProgress, blockPos, reason);
    }

    public Optional<StoredMiningProgress> consumeMatchingProgress(LocalPlayer player, ClientLevel level, BlockPos blockPos, BlockState currentState, ItemStack toolStack) {
        if (!PersistentMiningConfig.isEnabled() || !isPlayerEligible(player)) {
            return Optional.empty();
        }

        long currentTick = level.getGameTime();
        progressManager.clearExpiredProgress(currentTick);

        MiningTargetKey targetKey = new MiningTargetKey(level.dimension().location(), blockPos);
        Optional<StoredMiningProgress> storedProgressOptional = progressManager.getProgress(player.getUUID(), targetKey);
        if (storedProgressOptional.isEmpty()) {
            return Optional.empty();
        }

        StoredMiningProgress storedProgress = storedProgressOptional.get();
        if (MiningProgressDecay.applyDecayIfDue(storedProgress, currentTick) && storedProgress.currentProgress() <= 0.0F) {
            removeProgress(player.getUUID(), targetKey, "decayed to zero");
            return Optional.empty();
        }

        ResourceLocation currentBlockId = BuiltInRegistries.BLOCK.getKey(currentState.getBlock());
        if (!storedProgress.blockId().equals(currentBlockId) || !isValidStoredBlock(player, level, blockPos, currentState)) {
            removeProgress(player.getUUID(), targetKey, "block mismatch");
            return Optional.empty();
        }

        if (PersistentMiningConfig.get().requireSameTool && !storedProgress.toolIdentity().equals(createToolIdentity(toolStack))) {
            removeProgress(player.getUUID(), targetKey, "tool mismatch");
            return Optional.empty();
        }

        progressManager.removeProgress(player.getUUID(), targetKey);
        debug("Client restored mining progress {} at {}", storedProgress.currentProgress(), blockPos);
        return Optional.of(storedProgress);
    }

    public void clearProgress(LocalPlayer player, ClientLevel level, BlockPos blockPos, String reason) {
        if (player == null || level == null) {
            return;
        }

        removeProgress(player.getUUID(), new MiningTargetKey(level.dimension().location(), blockPos), reason);
    }

    public void clearAll(String reason) {
        progressManager.clearAll();
        debug("Client cleared stored mining progress ({})", reason);
    }

    private boolean clearIfBlockStateInvalid(LocalPlayer player, ClientLevel level, StoredMiningProgress storedProgress) {
        BlockPos blockPos = storedProgress.blockPos();
        if (!level.isLoaded(blockPos)) {
            return false;
        }

        BlockState currentState = level.getBlockState(blockPos);
        if (storedProgress.blockId().equals(BuiltInRegistries.BLOCK.getKey(currentState.getBlock())) && isValidStoredBlock(player, level, blockPos, currentState)) {
            return false;
        }

        removeProgress(player.getUUID(), storedProgress.targetKey(), "block changed");
        return true;
    }

    private void removeProgress(UUID playerId, MiningTargetKey targetKey, String reason) {
        if (progressManager.removeProgress(playerId, targetKey).isPresent()) {
            debug("Client removed stored mining progress at {} ({})", targetKey.blockPos(), reason);
        }
    }

    private static boolean isPlayerEligible(LocalPlayer player) {
        return !player.isCreative() && !player.isSpectator() && player.isAlive();
    }

    private static boolean isValidStoredBlock(LocalPlayer player, ClientLevel level, BlockPos blockPos, BlockState blockState) {
        return !blockState.isAir()
                && blockState.getFluidState().isEmpty()
                && blockState.getDestroySpeed(level, blockPos) >= 0.0F
                && blockState.getDestroyProgress(player, level, blockPos) > 0.0F;
    }

    private static boolean isExpired(StoredMiningProgress storedProgress, long currentTick) {
        if (PersistentMiningConfig.get().enableProgressDecay) {
            return false;
        }

        return currentTick - storedProgress.storedTick() > Math.max(0, PersistentMiningConfig.get().getPersistenceTicks());
    }

    private static StoredToolIdentity createToolIdentity(ItemStack toolStack) {
        if (toolStack.isEmpty()) {
            return new StoredToolIdentity(ResourceLocation.withDefaultNamespace("air"));
        }

        return new StoredToolIdentity(BuiltInRegistries.ITEM.getKey(toolStack.getItem()));
    }

    private static void debug(String message, Object... args) {
        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] " + message, args);
        }
    }
}
