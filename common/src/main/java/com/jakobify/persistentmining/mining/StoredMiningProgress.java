package com.jakobify.persistentmining.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Mutable stored mining snapshot for a single player and block target.
 */
public final class StoredMiningProgress {
    private final BlockPos blockPos;
    private final ResourceLocation dimensionId;
    private final ResourceLocation blockId;
    private final float originalProgress;
    private final long storedTick;
    private final StoredToolIdentity toolIdentity;

    private float currentProgress;
    private long nextDecayTick;

    public StoredMiningProgress(
            BlockPos blockPos,
            ResourceLocation dimensionId,
            ResourceLocation blockId,
            float originalProgress,
            float currentProgress,
            long storedTick,
            long nextDecayTick,
            StoredToolIdentity toolIdentity
    ) {
        this.blockPos = blockPos.immutable();
        this.dimensionId = dimensionId;
        this.blockId = blockId;
        this.originalProgress = Mth.clamp(originalProgress, 0.0F, 1.0F);
        this.currentProgress = Mth.clamp(currentProgress, 0.0F, 1.0F);
        this.storedTick = storedTick;
        this.nextDecayTick = nextDecayTick;
        this.toolIdentity = toolIdentity;
    }

    public BlockPos blockPos() {
        return this.blockPos;
    }

    public ResourceLocation dimensionId() {
        return this.dimensionId;
    }

    public ResourceLocation blockId() {
        return this.blockId;
    }

    public float originalProgress() {
        return this.originalProgress;
    }

    public float currentProgress() {
        return this.currentProgress;
    }

    public long storedTick() {
        return this.storedTick;
    }

    public long nextDecayTick() {
        return this.nextDecayTick;
    }

    public StoredToolIdentity toolIdentity() {
        return this.toolIdentity;
    }

    public void setCurrentProgress(float currentProgress) {
        this.currentProgress = Mth.clamp(currentProgress, 0.0F, 1.0F);
    }

    public void setNextDecayTick(long nextDecayTick) {
        this.nextDecayTick = nextDecayTick;
    }

    public MiningTargetKey targetKey() {
        return new MiningTargetKey(this.dimensionId, this.blockPos);
    }
}
