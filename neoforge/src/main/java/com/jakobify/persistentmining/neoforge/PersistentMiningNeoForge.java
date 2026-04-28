package com.jakobify.persistentmining.neoforge;

import com.jakobify.persistentmining.PersistentMining;
import com.jakobify.persistentmining.neoforge.client.PersistentMiningNeoForgeClient;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(PersistentMining.MOD_ID)
public final class PersistentMiningNeoForge {
    public PersistentMiningNeoForge() {
        PersistentMining.init();

        if (FMLEnvironment.dist.isClient()) {
            PersistentMiningNeoForgeClient.registerConfigScreen();
        }
    }
}
