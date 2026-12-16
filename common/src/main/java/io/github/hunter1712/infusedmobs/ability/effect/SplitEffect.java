package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;
import io.github.hunter1712.infusedmobs.placement.SafePlacement;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Spawns 2 copies of the dying mob's entity type at 60% max health.
 * Each copy receives Cinder-tier stats and 1 random ability — Rupture,
 * Bequest and Ability-Blacklist ids are excluded (any other, including
 * Combust, is fair game).
 * <p>
 * Copies are placed by {@link SafePlacement}: the nearest spot where the body
 * fits, keeps the corpse's footing and is clear of contact hazards, falling
 * back to the corpse's own position. A copy never suffocates in a wall just
 * because the corpse died in a corridor, and the two copies fan to opposite
 * sides instead of stacking.
 */
public final class SplitEffect {

    private static final int COPY_COUNT = 2;

    private SplitEffect() {}

    /**
     * Spawns 2 split copies of the given mob at safe positions.
     * Does nothing if called on the client side. The Gamerule Gate is
     * owned by the death dispatch ({@code MobDeathTrigger}), not here.
     * <p>
     * The Infusion assignment runs through the given assigner so the
     * effect stays one-way injectable in tests; live code passes the
     * Infusion seam ({@code MobTierManager::applyCinderTierToSplitCopy}).
     *
     * @param mob the dying mob
     * @param assigner registers each copy before it enters the world
     */
    public static void apply(LivingEntity mob, Consumer<Mob> assigner) {
        if (!(mob.level() instanceof ServerLevel level)) return;

        EntityType<?> type = mob.getType();
        Vec3 origin = mob.position();
        boolean requireFooting = mob.onGround();
        Set<Vec3> taken = new HashSet<>();
        spawnCopies(COPY_COUNT,
                () -> {
                    Entity raw = Platform.hooks().spawn(type, level, PlatformHooks.SpawnKind.REINFORCEMENT);
                    return raw instanceof Mob copy ? copy : null;
                },
                copy -> {
                    // Placement owns the accepted spot; only the origin
                    // fallback needs an explicit move here.
                    Vec3 spot = SafePlacement.findNearby(level, copy, origin, requireFooting, taken)
                            .orElseGet(() -> {
                                copy.setPos(origin);
                                return origin;
                            });
                    // Finalise before the copy enters the world: Warden (and
                    // other brain-driven mobs) seed spawn-time state here.
                    Platform.hooks().finalizeSpawn(copy, level, PlatformHooks.SpawnKind.REINFORCEMENT);
                    taken.add(spot);
                },
                // Registers the copy (split-copy entry) BEFORE it enters the
                // world, so the spawn handler won't roll a tier for it.
                assigner,
                copy -> level.addFreshEntity(copy),
                // A copy that never entered the world must not stay tracked.
                MobTierManager::removeMob);
    }

    /**
     * Spawn loop behind {@link #apply(LivingEntity, Consumer)}: each copy
     * runs the shared spawn-and-register sequence
     * ({@link MobTierManager#attemptSpawn}) with an always-placing placer —
     * Rupture copies fall back to the corpse's position instead of failing.
     *
     * @return the number of copies actually added
     */
    static <M> int spawnCopies(int count, Supplier<? extends M> spawner,
                               Consumer<? super M> placer, Consumer<? super M> assigner,
                               Predicate<? super M> adder, Consumer<? super M> onAddFailure) {
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            if (MobTierManager.attemptSpawn(spawner,
                    copy -> {
                        placer.accept(copy);
                        return true;
                    },
                    assigner, adder, onAddFailure) == MobTierManager.SpawnOutcome.SPAWNED) {
                spawned++;
            }
        }
        return spawned;
    }

    /**
     * Spawns 2 split copies with live Infusion assignment.
     * <p>
     * This default wires the Infusion seam directly; it is the live
     * adapter, not a layer to mock — tests use
     * {@link #apply(LivingEntity, Consumer)} with a recording assigner.
     * Rupture registration stays in the Ability pool (with the other 14
     * abilities, locked by registration tests), so this return edge is the
     * documented direction: Ability pool → Infusion seam, never the reverse.
     *
     * @param mob the dying mob
     */
    public static void apply(LivingEntity mob) {
        apply(mob, MobTierManager::applyCinderTierToSplitCopy);
    }
}
