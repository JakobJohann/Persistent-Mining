package com.jakobify.persistentmining;

import dev.isxander.yacl3.config.v2.api.ConfigClassHandler;
import dev.isxander.yacl3.config.v2.api.SerialEntry;
import dev.isxander.yacl3.config.v2.api.serializer.GsonConfigSerializerBuilder;
import dev.isxander.yacl3.platform.YACLPlatform;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PersistentMiningConfig {
    private static final Pattern LEGACY_PERSISTENCE_TICKS_PATTERN = Pattern.compile("\\bpersistenceTicks\\b\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");

    public static final ConfigClassHandler<PersistentMiningConfig> HANDLER = ConfigClassHandler
            .createBuilder(PersistentMiningConfig.class)
            .id(ResourceLocation.fromNamespaceAndPath(PersistentMining.MOD_ID, "config"))
            .serializer(config -> GsonConfigSerializerBuilder.create(config)
                    .setPath(configPath())
                    .setJson5(true)
                    .build())
            .build();

    @SerialEntry(comment = "Whether Persistent Mining features are enabled.")
    public boolean enabled = true;

    @SerialEntry(comment = "Maximum lifetime of stored mining progress when progress decay is disabled, in seconds.")
    public double persistenceSeconds = 5.0D;

    @SerialEntry(comment = "When enabled, stored mining progress decays until it reaches zero instead of expiring by persistence time.")
    public boolean enableProgressDecay = true;

    @SerialEntry(comment = "How many seconds to wait after mining stops before progress decay begins.")
    public double decayStartDelaySeconds = 4.0D;

    @SerialEntry(comment = "How many seconds it takes to lose one visual crack stage of stored progress.")
    public double decaySecondsPerCrackStage = 0.5D;

    @SerialEntry(comment = "Maximum number of partially mined blocks stored per player before the oldest entries are discarded.")
    public int maxStoredBlocksPerPlayer = 16;

    @SerialEntry(comment = "Whether stored mining progress can only be restored when the player uses the same tool again.")
    public boolean requireSameTool = true;

    @SerialEntry(comment = "Whether stored mining progress should be reset when the player moves too far away from the block.")
    public boolean resetOnMoveAway = true;

    @SerialEntry(comment = "Maximum distance in blocks from a stored mining position before it is considered too far away.")
    public double maxDistance = 6.0D;

    @SerialEntry(comment = "Enables additional debug logging for future development.")
    public boolean debugLogging = false;

    public static PersistentMiningConfig get() {
        return HANDLER.instance();
    }

    public static boolean isEnabled() {
        return get().enabled;
    }

    public int getPersistenceTicks() {
        return secondsToTicks(this.persistenceSeconds, 1);
    }

    public int getDecayStartDelayTicks() {
        return secondsToTicks(this.decayStartDelaySeconds, 0);
    }

    public int getDecayTicksPerCrackStage() {
        return secondsToTicks(this.decaySecondsPerCrackStage, 1);
    }

    public static void load() {
        HANDLER.load();

        boolean changed = migrateLegacyPersistenceTicksIfNeeded() | sanitize(get());
        if (changed) {
            HANDLER.save();
        }
    }

    private static boolean migrateLegacyPersistenceTicksIfNeeded() {
        Path path = configPath();
        if (!Files.exists(path)) {
            return false;
        }

        try {
            String rawConfig = Files.readString(path);
            if (rawConfig.contains("persistenceSeconds")) {
                return false;
            }

            Matcher matcher = LEGACY_PERSISTENCE_TICKS_PATTERN.matcher(rawConfig);
            if (!matcher.find()) {
                return false;
            }

            double legacyTicks = Double.parseDouble(matcher.group(1));
            get().persistenceSeconds = legacyTicks / 20.0D;
            return true;
        } catch (IOException | NumberFormatException ignored) {
            return false;
        }
    }

    private static boolean sanitize(PersistentMiningConfig config) {
        boolean changed = false;

        double clampedPersistenceSeconds = clampDouble(config.persistenceSeconds, 1.0D, 30.0D);
        if (clampedPersistenceSeconds != config.persistenceSeconds) {
            config.persistenceSeconds = clampedPersistenceSeconds;
            changed = true;
        }

        double clampedDecayStartDelaySeconds = clampDouble(config.decayStartDelaySeconds, 0.0D, 30.0D);
        if (clampedDecayStartDelaySeconds != config.decayStartDelaySeconds) {
            config.decayStartDelaySeconds = clampedDecayStartDelaySeconds;
            changed = true;
        }

        double clampedDecaySecondsPerCrackStage = clampDouble(config.decaySecondsPerCrackStage, 0.1D, 10.0D);
        if (clampedDecaySecondsPerCrackStage != config.decaySecondsPerCrackStage) {
            config.decaySecondsPerCrackStage = clampedDecaySecondsPerCrackStage;
            changed = true;
        }

        int clampedMaxStoredBlocks = Mth.clamp(config.maxStoredBlocksPerPlayer, 1, 128);
        if (clampedMaxStoredBlocks != config.maxStoredBlocksPerPlayer) {
            config.maxStoredBlocksPerPlayer = clampedMaxStoredBlocks;
            changed = true;
        }

        double clampedMaxDistance = clampDouble(config.maxDistance, 1.0D, 64.0D);
        if (clampedMaxDistance != config.maxDistance) {
            config.maxDistance = clampedMaxDistance;
            changed = true;
        }

        return changed;
    }

    private static int secondsToTicks(double seconds, int minimumTicks) {
        return Math.max(minimumTicks, Mth.ceil((float) (seconds * 20.0D)));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Path configPath() {
        return YACLPlatform.getConfigDir().resolve(PersistentMining.MOD_ID + ".json5");
    }
}
