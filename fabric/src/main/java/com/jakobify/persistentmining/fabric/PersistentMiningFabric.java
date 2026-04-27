package com.jakobify.persistentmining.fabric;

import com.jakobify.persistentmining.PersistentMining;
import net.fabricmc.api.ModInitializer;

public final class PersistentMiningFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        PersistentMining.init();
    }
}
