package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;

import java.util.List;
import java.util.UUID;

/**
 * Handles the {@link TriggerType#TICK} trigger.
 * <p>
 * Every second, looks up each tick-capable mob by UUID across server levels
 * and applies its TICK abilities (Resistance, Strength, Speed, Regen).
 * Production callers cross one seam — {@link #tickServer(MinecraftServer)} —
 * which owns the UUID scan, mob lookup, ability filter, gate and fire steps.
 */
public final class MobTickTrigger {

    private static int tickCounter = 0;

    private MobTickTrigger() {}

    /** Resets the per-second schedule counter (test isolation and server stop). */
    public static void resetForTests() {
        tickCounter = 0;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Shared-clock interval is a config number, read per tick so a
            // reload retunes the cadence without a restart (default 20 = 1s).
            tickCounter = advance(tickCounter, ModConfig.get().tickIntervalTicks());
            if (!shouldFire(tickCounter)) return;

            tickServer(server);
        });
    }

    /**
     * Pure counter step behind {@link #register}: advances the shared-clock
     * schedule without touching the event bus, so tests pin the cadence.
     */
    static int advance(int counter, int interval) {
        return (counter + 1) % interval;
    }

    /** Pure fire decision: the pass runs when the counter wraps to zero. */
    static boolean shouldFire(int counter) {
        return counter == 0;
    }

    /**
     * Runs one per-second TICK pass. The only production entry: the scan,
     * lookup, ability filter and fire facts are composed here, not by
     * callers. The gate is computed once per level per pass (a mob's own
     * level is what matters — mobs in a gated dimension never fire).
     */
    public static void tickServer(MinecraftServer server) {
        java.util.Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Boolean> gateByLevel =
                new java.util.HashMap<>();
        for (UUID uuid : MobTierManager.tickCapableMobUUIDs()) {
            Mob mob = MobTierManager.findMob(server, uuid);
            if (mob == null) continue;
            boolean active = gateByLevel.computeIfAbsent(mob.level().dimension(),
                    dim -> InfusionGate.isActive(mob));
            if (!active) continue;
            List<Ability> abilities = MobTierManager.getAbilitiesByTrigger(mob, TriggerType.TICK);
            if (!abilities.isEmpty()) {
                AbilityRegistry.fireForTrigger(abilities, TriggerType.TICK, mob, null, 0f);
            }
        }
    }
}
