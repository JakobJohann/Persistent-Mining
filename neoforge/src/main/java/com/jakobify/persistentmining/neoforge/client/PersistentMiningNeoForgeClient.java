package com.jakobify.persistentmining.neoforge.client;

import com.jakobify.persistentmining.client.PersistentMiningConfigScreen;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

public final class PersistentMiningNeoForgeClient {
    private PersistentMiningNeoForgeClient() {
    }

    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                IConfigScreenFactory.class,
                () -> (client, parent) -> PersistentMiningConfigScreen.create(parent)
        );
    }
}
