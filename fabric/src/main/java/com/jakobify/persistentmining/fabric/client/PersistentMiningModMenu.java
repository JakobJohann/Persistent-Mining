package com.jakobify.persistentmining.fabric.client;

import com.jakobify.persistentmining.client.PersistentMiningConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public final class PersistentMiningModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return PersistentMiningConfigScreen::create;
    }
}
