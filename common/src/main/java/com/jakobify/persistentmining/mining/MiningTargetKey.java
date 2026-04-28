package com.jakobify.persistentmining.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Identifies a stored mining target across dimensions.
 */
public record MiningTargetKey(ResourceLocation dimensionId, BlockPos blockPos) {
    public MiningTargetKey {
        blockPos = blockPos.immutable();
    }
}
