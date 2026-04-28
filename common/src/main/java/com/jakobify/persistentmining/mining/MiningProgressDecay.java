package com.jakobify.persistentmining.mining;

import com.jakobify.persistentmining.PersistentMiningConfig;
import net.minecraft.util.Mth;

public final class MiningProgressDecay {
    private static final float PROGRESS_PER_CRACK_STAGE = 0.1F;

    private MiningProgressDecay() {
    }

    public static boolean applyDecayIfDue(StoredMiningProgress storedProgress, long currentTick) {
        if (!PersistentMiningConfig.get().enableProgressDecay || currentTick < storedProgress.nextDecayTick()) {
            return false;
        }

        int decayTicksPerStage = PersistentMiningConfig.get().getDecayTicksPerCrackStage();
        long elapsedTicks = currentTick - storedProgress.nextDecayTick();
        int decaySteps = 1 + (int) (elapsedTicks / Math.max(1, decayTicksPerStage));
        float newProgress = Mth.clamp(storedProgress.currentProgress() - decaySteps * PROGRESS_PER_CRACK_STAGE, 0.0F, 1.0F);

        storedProgress.setCurrentProgress(newProgress);
        storedProgress.setNextDecayTick(storedProgress.nextDecayTick() + (long) decaySteps * decayTicksPerStage);
        return true;
    }

    public static long initialNextDecayTick(long storedTick) {
        return storedTick + PersistentMiningConfig.get().getDecayStartDelayTicks();
    }
}
