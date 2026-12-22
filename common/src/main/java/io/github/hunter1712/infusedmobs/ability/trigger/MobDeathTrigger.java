package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayDeque;

/**
 * Handles the {@link TriggerType#DEATH} trigger.
 * <p>
 * Fires all DEATH abilities in the fixed priority order (Combust, then
 * Rupture, then Bequest) so copies and converts spawn after the parent's
 * blast, then cleans up tier tracking to prevent memory leaks.
 * <p>
 * Deaths are dispatched on the server thread. A death raised inside a
 * running dispatch (a Combust domino) is queued and drained iteratively
 * once the outermost dispatch completes, so a packed horde cannot nest
 * dispatch frames without bound; dominoes still fire, in per-mob order.
 * Each death's cleanup runs even when its fire step throws, and queued
 * deaths drain before the first failure propagates.
 */
public final class MobDeathTrigger {

    private static final ArrayDeque<DeathDispatch> QUEUED_DEATHS = new ArrayDeque<>();
    private static boolean dispatchingDeath;

    private MobDeathTrigger() {}

    public static void register() {
        Platform.hooks().registerDeathTrigger(MobDeathTrigger::onDeath);
    }

    static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof Mob mob)) return;

        LivingEntity killer = resolveKiller(source.getEntity());
        // The Gamerule Gate is owned here, where the level is known: DEATH
        // effects assume permission to act instead of re-checking it.
        boolean gateActive = InfusionGate.isActive(mob);

        dispatchDeath(gateActive,
                // Fire ALL DEATH abilities
                () -> AbilityRegistry.fireForTrigger(
                        MobTierManager.getAbilitiesByTrigger(mob, TriggerType.DEATH), TriggerType.DEATH,
                        mob, killer, 0f),
                // Clean up tracking — runs even when gated off
                () -> MobTierManager.removeMob(mob));
    }

    /**
     * Gate + fire + cleanup ordering behind {@link #onDeath}: DEATH
     * Abilities fire only when the Gamerule Gate is active, but tracking
     * cleanup runs either way — a gated-off death must not leak its roll.
     * A call made while a dispatch is already running queues behind it
     * instead of nesting; the outermost call drains the queue iteratively.
     * The first failure from any drained unit propagates after every
     * queued cleanup has run.
     */
    static void dispatchDeath(boolean gateActive, Runnable fireDeath, Runnable cleanup) {
        DeathDispatch dispatch = new DeathDispatch(gateActive, fireDeath, cleanup);
        if (dispatchingDeath) {
            QUEUED_DEATHS.addLast(dispatch);
            return;
        }
        dispatchingDeath = true;
        Throwable failure = null;
        try {
            failure = dispatch.run();
            DeathDispatch queued;
            while ((queued = QUEUED_DEATHS.pollFirst()) != null) {
                Throwable queuedFailure = queued.run();
                if (failure == null) failure = queuedFailure;
            }
        } finally {
            dispatchingDeath = false;
            QUEUED_DEATHS.clear();
        }
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new RuntimeException(failure);
    }

    /** One death's fire-plus-cleanup unit, gate decision captured at death time. */
    private record DeathDispatch(boolean gateActive, Runnable fireDeath, Runnable cleanup) {

        /** Runs fire (when gated on) then always cleanup; returns the first failure, or null. */
        Throwable run() {
            Throwable failure = null;
            try {
                if (gateActive) fireDeath.run();
            } catch (Throwable thrown) {
                failure = thrown;
            } finally {
                try {
                    cleanup.run();
                } catch (Throwable thrown) {
                    if (failure == null) failure = thrown;
                }
            }
            return failure;
        }
    }

    /**
     * Pure killer resolution behind {@link #onDeath}: the damage-source
     * owner passes through only when living, else null. Plain reference
     * logic so tests pin the mapping without a damage source.
     */
    static LivingEntity resolveKiller(Entity attacker) {
        return attacker instanceof LivingEntity living ? living : null;
    }
}
