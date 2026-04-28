package com.jakobify.persistentmining.mining;

import com.jakobify.persistentmining.PersistentMiningConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Common per-player storage for persistent mining progress.
 */
public final class PlayerMiningProgressManager {
    private final Map<UUID, Map<MiningTargetKey, StoredMiningProgress>> progressByPlayer = new HashMap<>();

    public Optional<StoredMiningProgress> getProgress(UUID playerId, MiningTargetKey targetKey) {
        return Optional.ofNullable(progressByPlayer.get(playerId)).map(entries -> entries.get(targetKey));
    }

    public List<StoredMiningProgress> updateProgress(UUID playerId, StoredMiningProgress progress) {
        Map<MiningTargetKey, StoredMiningProgress> playerEntries = progressByPlayer.computeIfAbsent(playerId, ignored -> new HashMap<>());
        playerEntries.put(progress.targetKey(), progress);
        List<StoredMiningProgress> evictedEntries = enforceMaxStoredBlocks(playerEntries, PersistentMiningConfig.get().maxStoredBlocksPerPlayer);

        if (playerEntries.isEmpty()) {
            progressByPlayer.remove(playerId);
        }

        return evictedEntries;
    }

    public Optional<StoredMiningProgress> removeProgress(UUID playerId, MiningTargetKey targetKey) {
        Map<MiningTargetKey, StoredMiningProgress> playerEntries = progressByPlayer.get(playerId);
        if (playerEntries == null) {
            return Optional.empty();
        }

        StoredMiningProgress removed = playerEntries.remove(targetKey);
        if (playerEntries.isEmpty()) {
            progressByPlayer.remove(playerId);
        }

        return Optional.ofNullable(removed);
    }

    public void clearExpiredProgress(long currentTick) {
        if (PersistentMiningConfig.get().enableProgressDecay) {
            return;
        }

        clearExpiredProgress(currentTick, PersistentMiningConfig.get().getPersistenceTicks());
    }

    public void clearExpiredProgress(long currentTick, int persistenceTicks) {
        if (PersistentMiningConfig.get().enableProgressDecay) {
            return;
        }

        long clampedPersistenceTicks = Math.max(0L, persistenceTicks);

        progressByPlayer.entrySet().removeIf(playerEntry -> {
            Map<MiningTargetKey, StoredMiningProgress> entries = playerEntry.getValue();
            entries.entrySet().removeIf(entry -> currentTick - entry.getValue().storedTick() > clampedPersistenceTicks);
            return entries.isEmpty();
        });
    }

    public void clearPlayer(UUID playerId) {
        progressByPlayer.remove(playerId);
    }

    public List<StoredMiningProgress> getPlayerProgress(UUID playerId) {
        Map<MiningTargetKey, StoredMiningProgress> playerEntries = progressByPlayer.get(playerId);
        if (playerEntries == null || playerEntries.isEmpty()) {
            return List.of();
        }

        return List.copyOf(playerEntries.values());
    }

    public void clearAll() {
        progressByPlayer.clear();
    }

    private static List<StoredMiningProgress> enforceMaxStoredBlocks(Map<MiningTargetKey, StoredMiningProgress> playerEntries, int maxStoredBlocksPerPlayer) {
        int clampedMaxEntries = Math.max(0, maxStoredBlocksPerPlayer);
        if (playerEntries.size() <= clampedMaxEntries) {
            return List.of();
        }

        ArrayList<Map.Entry<MiningTargetKey, StoredMiningProgress>> sortedEntries = new ArrayList<>(playerEntries.entrySet());
        sortedEntries.sort(Comparator.comparingLong(entry -> entry.getValue().storedTick()));
        ArrayList<StoredMiningProgress> evictedEntries = new ArrayList<>();

        int entriesToRemove = playerEntries.size() - clampedMaxEntries;
        for (int index = 0; index < entriesToRemove; index++) {
            Map.Entry<MiningTargetKey, StoredMiningProgress> entry = sortedEntries.get(index);
            playerEntries.remove(entry.getKey());
            evictedEntries.add(entry.getValue());
        }

        return List.copyOf(evictedEntries);
    }
}
