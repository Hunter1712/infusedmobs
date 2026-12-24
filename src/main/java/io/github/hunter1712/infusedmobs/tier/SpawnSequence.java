package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.InfusedMobsMod;
import io.github.hunter1712.infusedmobs.placement.SafePlacement;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The one spawn-and-register sequence behind summon and Rupture split
 * copies (spec 031): spawn → place → finalise spawn state → assign → add
 * to the world, in that order — written once here, not hand-wired per
 * caller. Callers supply only what varies: the entity type, spawn reason,
 * placement policy (bundled in their placer) and the assignment; this
 * module owns the fixed protocol.
 * <p>
 * Finalising before add is load-bearing (brain-driven mobs seed spawn-time
 * state there — see {@link PlatformHooks#finalizeSpawn}); assign-before-add
 * keeps the spawn handler from rolling a fresh Tier for the new mob; a
 * failed add cleans up the partial spawn's tracking in this one place,
 * while a placement failure needs no cleanup (nothing was assigned or
 * finalised). Placement is a {@link SafePlacement.PlacementResult}: a
 * policy that guarantees a spot (split copies, falling back to the origin)
 * never reports {@link Kind#PLACE_FAILED}; the dead outcome is resolved by
 * policy, not faked per caller.
 * <p>
 * The production interface is mob-specific. {@link #runGeneric} is the
 * internal protocol core, package-private for this module's own tests to
 * drive step ordering with stand-in adapters.
 */
public final class SpawnSequence {

    private SpawnSequence() {}

    /** How one spawn-and-register attempt ended. */
    public enum Kind {
        /** Placed, assigned and entered the world. */
        SPAWNED,
        /** The spawner produced nothing spawnable (null / not a mob). */
        NO_SPAWN,
        /** Placement failed — never assigned, never tracked. */
        PLACE_FAILED,
        /** Assigned but refused entry to the world; cleanup ran. */
        ADD_FAILED
    }

    /**
     * The outcome of one attempt: its {@link Kind} plus, when spawned, the
     * position placement chose — the caller reads it from here, never from
     * where the placed entity happens to stand.
     */
    public record Outcome(Kind kind, Vec3 position) {}

    /**
     * Runs the spawn-and-register sequence for one mob: spawns
     * {@code type} at {@code kind}, places it through {@code placer},
     * finalises and assigns it, then adds it to {@code level} — cleaning
     * up tracking if the add fails.
     *
     * @return how the attempt ended, with the placed position when spawned
     */
    public static Outcome run(ServerLevel level, EntityType<?> type, PlatformHooks.SpawnKind kind,
                              Function<Mob, SafePlacement.PlacementResult> placer,
                              Consumer<Mob> assigner) {
        return runGeneric(
                () -> {
                    Entity raw = Platform.hooks().spawn(type, level, kind);
                    return raw instanceof Mob mob ? mob : null;
                },
                placer,
                mob -> Platform.hooks().finalizeSpawn(mob, level, kind),
                assigner,
                level::addFreshEntity,
                MobTierManager::removeMob);
    }

    /**
     * Internal protocol core behind {@link #run}: the fixed step order over
     * stand-in adapters. Package-private — this module's own tests pin the
     * ordering here; production crosses {@link #run} only.
     */
    static <M> Outcome runGeneric(Supplier<? extends M> spawner,
                                  Function<? super M, SafePlacement.PlacementResult> placer,
                                  Consumer<? super M> finalizer,
                                  Consumer<? super M> assigner,
                                  Predicate<? super M> adder,
                                  Consumer<? super M> onAddFailure) {
        M spawned = spawner.get();
        if (spawned == null) return new Outcome(Kind.NO_SPAWN, null);
        if (!(placer.apply(spawned) instanceof SafePlacement.PlacementResult.Placed placed)) {
            return new Outcome(Kind.PLACE_FAILED, null);
        }
        // From assignment on, any failed step (including a throwing
        // finaliser/assigner) cleans the partial spawn in this one place.
        try {
            finalizer.accept(spawned);
            assigner.accept(spawned);
            if (adder.test(spawned)) return new Outcome(Kind.SPAWNED, placed.position());
        } catch (RuntimeException | Error failure) {
            // Cleanup must never mask the real failure: run it guarded and
            // ride any cleanup throwable as suppressed on the original.
            try {
                onAddFailure.accept(spawned);
            } catch (RuntimeException | Error cleanupFailure) {
                if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
        try {
            onAddFailure.accept(spawned);
        } catch (RuntimeException | Error cleanupFailure) {
            // ADD_FAILED is the outcome; a throwing cleanup must not convert
            // it into an exception for the caller.
            InfusedMobsMod.LOGGER.warn("Spawn cleanup failed after ADD_FAILED", cleanupFailure);
        }
        return new Outcome(Kind.ADD_FAILED, null);
    }
}
