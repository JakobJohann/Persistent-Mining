package com.jakobify.persistentmining;

import com.mojang.logging.LogUtils;
import com.jakobify.persistentmining.mining.PersistentMiningRuntime;
import org.slf4j.Logger;

public final class PersistentMining {
    public static final String MOD_ID = "persistent_mining";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final PersistentMiningRuntime RUNTIME = new PersistentMiningRuntime();
    private static boolean initialized;

    private PersistentMining() {
    }

    public static void init() {
        if (initialized) {
            return;
        }

        initialized = true;
        PersistentMiningConfig.load();
        LOGGER.info("Persistent Mining initialized");
    }

    public static PersistentMiningRuntime runtime() {
        return RUNTIME;
    }
}
