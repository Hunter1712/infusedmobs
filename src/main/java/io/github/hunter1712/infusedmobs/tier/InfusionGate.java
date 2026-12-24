package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.InfusedMobsMod;
import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.gamerules.ModGameRules;
import io.github.hunter1712.infusedmobs.platform.Platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;

/**
 * The Gamerule Gate application protocol (spec 030): not just the pure
 * decision, but the one place that applies it.
 * <p>
 * The decision combines per dimension: the Gamerule Gate
 * ({@code infusedmobs:enabled}, per-save) with the World Blacklist
 * (config) — infusion is active only when the dimension matches no
 * blacklist entry and the gamerule is on; the blacklist dominates.
 * <p>
 * Interface facts callers rely on: while gated there are no rolls, no
 * Ability firing, and no nametag writes or refreshes — and no stripping of
 * existing tags. Named exceptions: XP payout is <em>not</em> gated
 * (already-powered mobs keep their Tier XP, see the XP mixin);
 * {@link #dispatchDeath} cleanup runs even when gated;
 * {@link #assignSpecificTier} carries its gate guarantee here so summon
 * and Bequest cannot forget the check. Ungating refreshes nametags through
 * the single {@link #refreshOnUngate} pathway. Ability implementations
 * stay internally ungated details, reachable in production only through
 * this gated dispatch.
 */
public final class InfusionGate {

    private InfusionGate() {}

    /**
     * Why the mod is (or isn't) active in a level — used by summon to give
     * precise feedback and by assignment to gate infusion.
     */
    public enum Status {
        /** Mod active: not blacklisted and the {@code infusedmobs:enabled} rule is on. */
        ACTIVE,
        /** The level's dimension is on the config blacklist. */
        WORLD_BLACKLISTED,
        /** The {@code infusedmobs:enabled} gamerule is off. */
        RULE_DISABLED
    }

    /** Status of the mod in the given level. */
    public static Status status(ServerLevel level) {
        boolean blacklisted = ModConfig.get().isWorldBlacklisted(Platform.hooks().dimensionId(level));
        // The Shim already resolves a missing rule to its default; the gate
        // decides on that resolved value, never resolves a second time.
        return status(blacklisted, ModGameRules.isEnabled(level.getServer()));
    }

    /**
     * True when infusion may fire for this entity right now — the one
     * fire-time gate check every trigger shares (hurt, tick, death), so a
     * runtime gamerule/blacklist change stops already-loaded mobs alike.
     */
    public static boolean isActive(LivingEntity entity) {
        return entity.level() instanceof ServerLevel level && status(level) == Status.ACTIVE;
    }

    /**
     * Fire-time gate dispatch for HURT and TICK: runs {@code action} only
     * when infusion is active in the entity's level. The one protocol both
     * triggers cross — no trigger re-composes the check.
     */
    public static void fireIfActive(LivingEntity entity, Runnable action) {
        fireIfActive(isActive(entity), action);
    }

    /** Gate core behind {@link #fireIfActive}: the decision, taken once. */
    static void fireIfActive(boolean gateActive, Runnable action) {
        if (gateActive) action.run();
    }

    private static final ArrayDeque<DeathDispatch> QUEUED_DEATHS = new ArrayDeque<>();
    private static boolean dispatchingDeath;

    /**
     * Per-dispatch budget: one outer call resolves at most this many queued
     * deaths inline; the rest wait for the next server tick's drain, so a
     * dense Combust/Rupture domino wave cannot stall one tick unboundedly.
     */
    private static final int DEATH_BUDGET_PER_DISPATCH = 32;

    /**
     * DEATH gate dispatch: fires the death Abilities only when the gate is
     * active in the mob's level, but tracking cleanup runs either way — a
     * gated-off death must not leak its roll. A death raised inside a
     * running dispatch (a Combust domino) queues behind it instead of
     * nesting; the outermost call drains the queue iteratively up to the
     * per-dispatch budget, and the first failure propagates (later ones ride
     * as suppressed) after every resolved cleanup has run.
     */
    public static void dispatchDeath(LivingEntity entity, Runnable fireDeath, Runnable cleanup) {
        dispatchDeath(isActive(entity), fireDeath, cleanup);
    }

    /** Gate core behind {@link #dispatchDeath(LivingEntity, Runnable, Runnable)}: queue + cleanup ordering. */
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
            int resolved = 1;
            DeathDispatch queued;
            while (resolved < DEATH_BUDGET_PER_DISPATCH
                    && (queued = QUEUED_DEATHS.pollFirst()) != null) {
                Throwable queuedFailure = queued.run();
                if (queuedFailure != null) {
                    if (failure == null) failure = queuedFailure;
                    else failure.addSuppressed(queuedFailure);
                }
                resolved++;
            }
            if (!QUEUED_DEATHS.isEmpty()) {
                InfusedMobsMod.LOGGER.warn("{} death dispatches deferred to next tick (budget {})",
                        QUEUED_DEATHS.size(), DEATH_BUDGET_PER_DISPATCH);
            }
        } finally {
            dispatchingDeath = false;
            // Deferred work stays queued for the next tick's drain; never
            // clear it here — that would strand dead mobs' cleanups.
        }
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new RuntimeException(failure);
    }

    /**
     * Drains up to the per-dispatch budget of deferred deaths. Production
     * wires this to the server tick ({@code InfusedMobsMod}); tests call it
     * directly. Failures propagate the same way as inline dispatch.
     */
    public static void drainQueuedDeaths() {
        if (dispatchingDeath || QUEUED_DEATHS.isEmpty()) return;
        dispatchingDeath = true;
        Throwable failure = null;
        try {
            int resolved = 0;
            DeathDispatch queued;
            while (resolved < DEATH_BUDGET_PER_DISPATCH
                    && (queued = QUEUED_DEATHS.pollFirst()) != null) {
                Throwable queuedFailure = queued.run();
                if (queuedFailure != null) {
                    if (failure == null) failure = queuedFailure;
                    else failure.addSuppressed(queuedFailure);
                }
                resolved++;
            }
        } finally {
            dispatchingDeath = false;
        }
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new RuntimeException(failure);
    }

    /** Test hook: queued-death count without draining. */
    static int queuedDeathCountForTests() {
        return QUEUED_DEATHS.size();
    }

    /** Test hook: drains deferred deaths on demand. */
    static void drainQueuedDeathsForTests() {
        drainQueuedDeaths();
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
                    else if (thrown != failure) failure.addSuppressed(thrown);
                }
            }
            return failure;
        }
    }

    /**
     * Specific-tier assignment behind the gate guarantee: assigns only when
     * infusion is active in the mob's level, so summon and Bequest inherit
     * the check by construction instead of pre-gating by prose contract.
     */
    public static void assignSpecificTier(Mob mob, MobTier tier, List<Ability> abilities) {
        if (isActive(mob)) {
            MobTierManager.assignSpecificTier(mob, tier, abilities);
        }
    }

    /**
     * The single refresh-on-ungate pathway: re-presents nametags under the
     * current mode for every ungating event (gamerule turned on, Nametag
     * Mode set, config reload). Presentation consumes the gate fact from
     * here; it never re-derives it.
     */
    public static void refreshOnUngate(MinecraftServer server) {
        NametagPresentation.refresh(server);
    }

    /**
     * World-Blacklist removal refresh: refreshes only when an entry was
     * actually removed. The caller states the removal fact from its edit
     * outcome; the refresh decision lives here.
     */
    public static void refreshAfterBlacklistRemoval(MinecraftServer server, boolean removed) {
        if (removed) refreshOnUngate(server);
    }

    /** Pure decision helper — unit-testable without Minecraft bootstrap. */
    static Status status(boolean worldBlacklisted, boolean enabled) {
        if (worldBlacklisted) return Status.WORLD_BLACKLISTED;
        return enabled ? Status.ACTIVE : Status.RULE_DISABLED;
    }

    /**
     * Summon refusal text for the given status, or empty when active.
     * Behind the Gating seam so the summon command never branches on
     * statuses itself — one place owns both the decision and its wording.
     *
     * @param status the gate decision for the target level
     * @param dimensionId string form of the target dimension, named in the
     *                    blacklist fix hint
     * @return refusal text, or empty when {@code status} is active
     */
    public static Optional<String> refusalMessage(Status status, String dimensionId) {
        return switch (status) {
            case ACTIVE -> Optional.empty();
            case WORLD_BLACKLISTED -> Optional.of("§cThis world is on the infused-mobs blacklist. "
                    + "Remove it with §f/infusedmobs world remove "
                    + dimensionId + "§c to summon here.");
            case RULE_DISABLED -> Optional.of("§cInfused mobs are disabled in this world. "
                    + "Enable them with §f/gamerule infusedmobs:enabled true§c.");
        };
    }
}
