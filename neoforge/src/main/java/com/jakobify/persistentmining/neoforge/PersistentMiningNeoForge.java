package com.jakobify.persistentmining.neoforge;

import com.jakobify.persistentmining.PersistentMining;
import net.neoforged.fml.common.Mod;

@Mod(PersistentMining.MOD_ID)
public final class PersistentMiningNeoForge {
    public PersistentMiningNeoForge() {
        PersistentMining.init();
    }
}
