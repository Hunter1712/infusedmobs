package io.github.hunter1712.infusedmobs;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.trigger.MobDeathTrigger;
import io.github.hunter1712.infusedmobs.ability.trigger.MobHurtTrigger;
import io.github.hunter1712.infusedmobs.ability.trigger.MobTickTrigger;
import io.github.hunter1712.infusedmobs.command.InfusedMobsCommand;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.gamerules.ModGameRules;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.VersionPlatform;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.NametagPresentation;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.entity.Mob;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InfusedMobsMod implements ModInitializer {
    public static final String MOD_ID = "infusedmobs";

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("InfusedMobs initializing...");

        Platform.setProvider(new VersionPlatform());
        Platform.hooks().registerAttachments();
        // One-way wiring: presentation reads roll state through this binding.
        NametagPresentation.bind(MobTierManager::trackedSnapshot, MobTierManager::findMob);
        // Registration precedes config load: per-Tier ability counts clamp
        // against the live Ability pool size and the Ability Blacklist is
        // validated against its ids, so the pool must exist first and its ids
        // are passed in — config never pulls the pool itself.
        // Effect lambdas read config lazily at fire time, so order is safe.
        AbilityRegistry.registerAll();
        ModConfig.ConfigOutcome configOutcome = ModConfig.load(AbilityRegistry.getAllAbilityIds());
        if (!configOutcome.success()) LOGGER.warn("Config load: {}", configOutcome.message());
        ModGameRules.register();
        ModGameRules.onEnabledTurnedOn(InfusionGate::refreshOnUngate);
        MobTickTrigger.register();
        MobHurtTrigger.register();
        MobDeathTrigger.register();
        // Deferred death dispatches (over the per-dispatch budget) drain here.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                .register(server -> InfusionGate.drainQueuedDeaths());
        InfusedMobsCommand.register();

        // Tier assignment entry point (replaces the MobSpawnMixin): fires for
        // every entity that enters a server level, including chunk reloads —
        // assignTier is idempotent thanks to TierSavedData + its own guards.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mob mob) {
                MobTierManager.assignTier(mob);
            }
        });

        // Live state dies with the level; persisted rolls live on the mob
        // itself and stay for reload (and travel with dimension changes).
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof Mob mob) {
                MobTierManager.applyRemoval(mob, mob.getRemovalReason(), level);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            MobTierManager.clearLiveState();
            InfusionGate.clearDeferredDeaths();
            MobTickTrigger.resetForTests();
        });
    }
}
