package com.jakobify.persistentmining.mining;

import com.jakobify.persistentmining.PersistentMining;
import com.jakobify.persistentmining.PersistentMiningConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class PersistentMiningRuntime {
    private static final int OVERLAY_REFRESH_INTERVAL_TICKS = 10;
    private static final int OVERLAY_REFRESH_LOG_INTERVAL_TICKS = 100;

    private final PlayerMiningProgressManager progressManager = new PlayerMiningProgressManager();

    public void tickPlayer(ServerPlayer player) {
        if (!PersistentMiningConfig.isEnabled()) {
            return;
        }

        if (!isPlayerEligible(player)) {
            clearPlayer(player, "player became ineligible");
            return;
        }

        long currentTick = currentServerTick(player);
        UUID playerId = player.getUUID();
        ServerLevel currentLevel = player.serverLevel();
        ResourceLocation currentDimension = dimensionId(currentLevel);
        double maxDistanceSqr = PersistentMiningConfig.get().maxDistance * PersistentMiningConfig.get().maxDistance;
        List<StoredMiningProgress> storedEntries = progressManager.getPlayerProgress(playerId);
        for (StoredMiningProgress storedProgress : storedEntries) {
            if (isExpired(storedProgress, currentTick)) {
                removeStoredProgress(player, storedProgress, "expired");
                continue;
            }

            ServerLevel storedLevel = resolveLevel(player, storedProgress.dimensionId());
            if (storedLevel == null) {
                continue;
            }

            if (clearIfBlockStateInvalid(player, storedLevel, storedProgress)) {
                continue;
            }

            int previousStage = toOverlayStage(storedProgress.currentProgress());
            if (MiningProgressDecay.applyDecayIfDue(storedProgress, currentTick)) {
                if (storedProgress.currentProgress() <= 0.0F) {
                    removeStoredProgress(player, storedProgress, "decayed to zero");
                    continue;
                }

                int currentStage = toOverlayStage(storedProgress.currentProgress());
                if (currentStage != previousStage) {
                    showOverlay(player, storedLevel, storedProgress, false, currentTick);
                }
            }

            if (PersistentMiningConfig.get().resetOnMoveAway
                    && storedProgress.dimensionId().equals(currentDimension)
                    && player.position().distanceToSqr(storedProgress.blockPos().getCenter()) > maxDistanceSqr) {
                removeStoredProgress(player, storedProgress, "distance mismatch");
                continue;
            }

            if (currentTick % OVERLAY_REFRESH_INTERVAL_TICKS == 0L) {
                showOverlay(player, storedLevel, storedProgress, true, currentTick);
            }
        }
    }

    public void storeProgress(ServerPlayer player, ServerLevel level, BlockPos blockPos, BlockState blockState, float progress, ItemStack toolStack, String reason) {
        if (!PersistentMiningConfig.isEnabled() || !isPlayerEligible(player)) {
            return;
        }

        if (!isValidStoredBlock(player, level, blockPos, blockState)) {
            return;
        }

        float clampedProgress = Mth.clamp(progress, 0.0F, 0.9999F);
        if (clampedProgress <= 0.0F) {
            return;
        }

        StoredMiningProgress storedProgress = new StoredMiningProgress(
                blockPos,
                dimensionId(level),
                BuiltInRegistries.BLOCK.getKey(blockState.getBlock()),
                clampedProgress,
                clampedProgress,
                currentServerTick(player),
                MiningProgressDecay.initialNextDecayTick(currentServerTick(player)),
                createToolIdentity(toolStack)
        );
        List<StoredMiningProgress> evictedEntries = progressManager.updateProgress(player.getUUID(), storedProgress);
        showOverlay(player, level, storedProgress, false, storedProgress.storedTick());
        for (StoredMiningProgress evictedEntry : evictedEntries) {
            clearOverlay(player, evictedEntry, "max stored limit");
        }

        debug("Stored mining progress {} for player {} at {} ({})", clampedProgress, player.getScoreboardName(), blockPos, reason);
    }

    public Optional<StoredMiningProgress> consumeMatchingProgress(ServerPlayer player, ServerLevel level, BlockPos blockPos, BlockState currentState, ItemStack toolStack) {
        if (!PersistentMiningConfig.isEnabled() || !isPlayerEligible(player)) {
            return Optional.empty();
        }

        UUID playerId = player.getUUID();
        long currentTick = currentServerTick(player);
        progressManager.clearExpiredProgress(currentTick);

        MiningTargetKey targetKey = new MiningTargetKey(dimensionId(level), blockPos);
        Optional<StoredMiningProgress> storedProgressOptional = progressManager.getProgress(playerId, targetKey);
        if (storedProgressOptional.isEmpty()) {
            return Optional.empty();
        }

        StoredMiningProgress storedProgress = storedProgressOptional.get();
        if (MiningProgressDecay.applyDecayIfDue(storedProgress, currentTick) && storedProgress.currentProgress() <= 0.0F) {
            removeStoredProgress(player, storedProgress, "decayed to zero");
            return Optional.empty();
        }

        ResourceLocation currentBlockId = BuiltInRegistries.BLOCK.getKey(currentState.getBlock());
        if (!storedProgress.dimensionId().equals(dimensionId(level)) || !storedProgress.blockId().equals(currentBlockId) || !isValidStoredBlock(player, level, blockPos, currentState)) {
            removeStoredProgress(player, storedProgress, "block mismatch");
            return Optional.empty();
        }

        if (PersistentMiningConfig.get().requireSameTool && !storedProgress.toolIdentity().equals(createToolIdentity(toolStack))) {
            removeStoredProgress(player, storedProgress, "tool mismatch");
            return Optional.empty();
        }

        removeStoredProgress(player, storedProgress, "restored");
        debug("Restoring stored mining progress {} for player {} at {}.", storedProgress.currentProgress(), player.getScoreboardName(), blockPos);
        return Optional.of(storedProgress);
    }

    public void clearProgress(ServerPlayer player, ServerLevel level, BlockPos blockPos) {
        clearProgress(player, level, blockPos, "cleared");
    }

    public void clearPlayer(ServerPlayer player) {
        clearPlayer(player, "cleared");
    }

    public void clearPlayer(ServerPlayer player, String reason) {
        List<StoredMiningProgress> storedEntries = progressManager.getPlayerProgress(player.getUUID());
        if (storedEntries.isEmpty()) {
            return;
        }

        for (StoredMiningProgress storedEntry : storedEntries) {
            clearOverlay(player, storedEntry, reason);
        }

        progressManager.clearPlayer(player.getUUID());
        debug("Cleared {} stored mining entries for player {} ({})", storedEntries.size(), player.getScoreboardName(), reason);
    }

    private static StoredToolIdentity createToolIdentity(ItemStack toolStack) {
        if (toolStack.isEmpty()) {
            return new StoredToolIdentity(ResourceLocation.withDefaultNamespace("air"));
        }

        return new StoredToolIdentity(BuiltInRegistries.ITEM.getKey(toolStack.getItem()));
    }

    private static ResourceLocation dimensionId(ServerLevel level) {
        return level.dimension().location();
    }

    private static long currentServerTick(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private void clearProgress(ServerPlayer player, ServerLevel level, BlockPos blockPos, String reason) {
        Optional<StoredMiningProgress> removedProgress = progressManager.removeProgress(player.getUUID(), new MiningTargetKey(dimensionId(level), blockPos));
        if (removedProgress.isPresent()) {
            clearOverlay(player, removedProgress.get(), reason);
            debug("Removed stored progress for player {} at {} ({})", player.getScoreboardName(), blockPos, reason);
        }
    }

    private boolean clearIfBlockStateInvalid(ServerPlayer player, ServerLevel level, StoredMiningProgress storedProgress) {
        BlockPos blockPos = storedProgress.blockPos();
        if (!level.isLoaded(blockPos)) {
            return false;
        }

        BlockState currentState = level.getBlockState(blockPos);
        if (storedProgress.blockId().equals(BuiltInRegistries.BLOCK.getKey(currentState.getBlock())) && isValidStoredBlock(player, level, blockPos, currentState)) {
            return false;
        }

        removeStoredProgress(player, storedProgress, "block changed");
        return true;
    }

    private static boolean isPlayerEligible(ServerPlayer player) {
        return !player.isCreative() && !player.isSpectator() && player.isAlive();
    }

    private static boolean isValidStoredBlock(ServerPlayer player, ServerLevel level, BlockPos blockPos, BlockState blockState) {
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

    private void removeStoredProgress(ServerPlayer player, StoredMiningProgress storedProgress, String reason) {
        if (progressManager.removeProgress(player.getUUID(), storedProgress.targetKey()).isPresent()) {
            clearOverlay(player, storedProgress, reason);
            debug("Removed stored progress for player {} at {} ({})", player.getScoreboardName(), storedProgress.blockPos(), reason);
        }
    }

    private void showOverlay(ServerPlayer player, ServerLevel level, StoredMiningProgress storedProgress, boolean refresh, long currentTick) {
        if (!level.isLoaded(storedProgress.blockPos())) {
            return;
        }

        int overlayStage = toOverlayStage(storedProgress.currentProgress());
        level.destroyBlockProgress(overlayBreakerId(player, storedProgress), storedProgress.blockPos(), overlayStage);

        if (!refresh) {
            debug("Overlay shown for player {} at {} with stage {}", player.getScoreboardName(), storedProgress.blockPos(), overlayStage);
            return;
        }

        if (PersistentMiningConfig.get().debugLogging && currentTick % OVERLAY_REFRESH_LOG_INTERVAL_TICKS == 0L) {
            PersistentMining.LOGGER.info("[PersistentMining] Overlay refreshed for player {} at {} with stage {}", player.getScoreboardName(), storedProgress.blockPos(), overlayStage);
        }
    }

    private void clearOverlay(ServerPlayer player, StoredMiningProgress storedProgress, String reason) {
        ServerLevel level = resolveLevel(player, storedProgress.dimensionId());
        if (level != null) {
            level.destroyBlockProgress(overlayBreakerId(player, storedProgress), storedProgress.blockPos(), -1);
        }

        debug("Overlay cleared for player {} at {} ({})", player.getScoreboardName(), storedProgress.blockPos(), reason);
    }

    private static int overlayBreakerId(ServerPlayer player, StoredMiningProgress storedProgress) {
        return Objects.hash(player.getUUID(), storedProgress.dimensionId(), storedProgress.blockPos().getX(), storedProgress.blockPos().getY(), storedProgress.blockPos().getZ()) | Integer.MIN_VALUE;
    }

    private static int toOverlayStage(float progress) {
        return Mth.clamp((int) (progress * 10.0F), 0, 9);
    }

    private static ServerLevel resolveLevel(ServerPlayer player, ResourceLocation dimensionId) {
        ResourceKey<Level> levelKey = ResourceKey.create(Registries.DIMENSION, dimensionId);
        return player.server.getLevel(levelKey);
    }

    private static void debug(String message, Object... args) {
        if (PersistentMiningConfig.get().debugLogging) {
            PersistentMining.LOGGER.info("[PersistentMining] " + message, args);
        }
    }
}
