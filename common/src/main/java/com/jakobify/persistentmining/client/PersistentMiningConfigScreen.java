package com.jakobify.persistentmining.client;

import com.jakobify.persistentmining.PersistentMiningConfig;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionEventListener;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PersistentMiningConfigScreen {
    private PersistentMiningConfigScreen() {
    }

    public static Screen create(Screen parent) {
        PersistentMiningConfig defaults = PersistentMiningConfig.HANDLER.defaults();
        PersistentMiningConfig config = PersistentMiningConfig.get();

        Option<Integer> persistenceSecondsOption = Option.<Integer>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.persistence_seconds"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.persistence_seconds.description")))
                .binding((int) defaults.persistenceSeconds, () -> (int) Math.round(config.persistenceSeconds), value -> config.persistenceSeconds = clampDouble(value, 1.0D, 30.0D))
                .available(!config.enableProgressDecay)
                .controller(option -> IntegerSliderControllerBuilder.create(option)
                        .range(1, 30)
                        .step(1))
                .build();
        Option<Double> decayStartDelayOption = Option.<Double>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.decay_start_delay_seconds"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.decay_start_delay_seconds.description")))
                .binding(defaults.decayStartDelaySeconds, () -> config.decayStartDelaySeconds, value -> config.decayStartDelaySeconds = clampDouble(value, 0.0D, 30.0D))
                .available(config.enableProgressDecay)
                .controller(option -> DoubleSliderControllerBuilder.create(option)
                        .range(0.0D, 30.0D)
                        .step(1.0D))
                .build();
        Option<Double> decaySecondsPerCrackStageOption = Option.<Double>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.decay_seconds_per_crack_stage"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.decay_seconds_per_crack_stage.description")))
                .binding(defaults.decaySecondsPerCrackStage, () -> config.decaySecondsPerCrackStage, value -> config.decaySecondsPerCrackStage = clampDouble(value, 0.1D, 10.0D))
                .available(config.enableProgressDecay)
                .controller(option -> DoubleSliderControllerBuilder.create(option)
                        .range(0.1D, 10.0D)
                        .step(0.1D))
                .build();
        Option<Boolean> enableProgressDecayOption = Option.<Boolean>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.enable_progress_decay"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.enable_progress_decay.description")))
                .binding(defaults.enableProgressDecay, () -> config.enableProgressDecay, value -> config.enableProgressDecay = value)
                .controller(TickBoxControllerBuilder::create)
                .addListener((option, event) -> {
                    if (event == OptionEventListener.Event.INITIAL || event == OptionEventListener.Event.STATE_CHANGE) {
                        boolean decayEnabled = option.pendingValue();
                        persistenceSecondsOption.setAvailable(!decayEnabled);
                        decayStartDelayOption.setAvailable(decayEnabled);
                        decaySecondsPerCrackStageOption.setAvailable(decayEnabled);
                    }
                })
                .build();
        Option<Double> maxDistanceOption = Option.<Double>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.max_distance"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.max_distance.description")))
                .binding(defaults.maxDistance, () -> config.maxDistance, value -> config.maxDistance = clampDouble(value, 1.0D, 64.0D))
                .available(config.resetOnMoveAway)
                .controller(option -> DoubleSliderControllerBuilder.create(option)
                        .range(1.0D, 64.0D)
                        .step(0.5D))
                .build();
        Option<Boolean> resetOnMoveAwayOption = Option.<Boolean>createBuilder()
                .name(Component.translatable("yacl3.config.persistent_mining.option.reset_on_move_away"))
                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.reset_on_move_away.description")))
                .binding(defaults.resetOnMoveAway, () -> config.resetOnMoveAway, value -> config.resetOnMoveAway = value)
                .controller(TickBoxControllerBuilder::create)
                .addListener((option, event) -> {
                    if (event == OptionEventListener.Event.INITIAL || event == OptionEventListener.Event.STATE_CHANGE) {
                        maxDistanceOption.setAvailable(option.pendingValue());
                    }
                })
                .build();

        return YetAnotherConfigLib.createBuilder()
                .title(Component.translatable("yacl3.config.persistent_mining.title"))
                .category(ConfigCategory.createBuilder()
                        .name(Component.translatable("yacl3.config.persistent_mining.category.general"))
                        .tooltip(Component.translatable("yacl3.config.persistent_mining.category.general.tooltip"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.translatable("yacl3.config.persistent_mining.group.persistence"))
                                .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.group.persistence.description")))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.translatable("yacl3.config.persistent_mining.option.enabled"))
                                        .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.enabled.description")))
                                        .binding(defaults.enabled, () -> config.enabled, value -> config.enabled = value)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(persistenceSecondsOption)
                                .option(enableProgressDecayOption)
                                .option(decayStartDelayOption)
                                .option(decaySecondsPerCrackStageOption)
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.translatable("yacl3.config.persistent_mining.option.max_stored_blocks_per_player"))
                                        .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.max_stored_blocks_per_player.description")))
                                        .binding(defaults.maxStoredBlocksPerPlayer, () -> config.maxStoredBlocksPerPlayer, value -> config.maxStoredBlocksPerPlayer = clampInt(value, 1, 128))
                                        .controller(option -> IntegerSliderControllerBuilder.create(option)
                                                .range(1, 128)
                                                .step(1))
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.translatable("yacl3.config.persistent_mining.option.require_same_tool"))
                                        .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.require_same_tool.description")))
                                        .binding(defaults.requireSameTool, () -> config.requireSameTool, value -> config.requireSameTool = value)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(resetOnMoveAwayOption)
                                .option(maxDistanceOption)
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.translatable("yacl3.config.persistent_mining.option.debug_logging"))
                                        .description(OptionDescription.of(Component.translatable("yacl3.config.persistent_mining.option.debug_logging.description")))
                                        .binding(defaults.debugLogging, () -> config.debugLogging, value -> config.debugLogging = value)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .build())
                .save(PersistentMiningConfig.HANDLER::save)
                .build()
                .generateScreen(parent);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
