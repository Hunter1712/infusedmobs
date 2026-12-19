package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;
import io.github.hunter1712.infusedmobs.placement.SafePlacement;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.Rolled;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Spawns the configured number of copies of the dying mob's entity type at
 * full health, with the parent Tier's health multiplier. Each copy receives
 * 1 random ability — Rupture, Bequest and Ability-Blacklist ids are excluded
 * (any other, including Combust, is fair game). When no ability is eligible
 * for a copy, no copies spawn at all: a powered mob never has zero Abilities.
 * <p>
 * Copies are placed by {@link SafePlacement}: the nearest spot where the body
 * fits, keeps the corpse's footing and is clear of contact hazards, falling
 * back to the corpse's own position. A copy never suffocates in a wall just
 * because the corpse died in a corridor, and the two copies fan to opposite
 * sides instead of stacking.
 */
public final class SplitEffect {

    private SplitEffect() {}

    /**
     * Spawns the configured split copies of the given mob at safe positions.
     * Does nothing if called on the client side. The Gamerule Gate is
     * owned by the death dispatch ({@code MobDeathTrigger}), not here.
     * <p>
     * The Infusion assignment runs through the given assigner so the
     * effect stays one-way injectable in tests; live code passes the
     * Infusion seam ({@code MobTierManager::applySplitCopyTier}).
     *
     * @param mob the dying mob
     * @param assigner registers each copy before it enters the world
     */
    public static void apply(LivingEntity mob, Consumer<Mob> assigner) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        ModConfig.Instance config = ModConfig.get();
        if (!canCopy(AbilityRegistry.eligibleCount(AbilityRegistry.Recipient.SPLIT_COPY, config))) {
            return;
        }

        EntityType<?> type = mob.getType();
        Vec3 origin = mob.position();
        boolean requireFooting = mob.onGround();
        Set<Vec3> taken = new HashSet<>();
        // Each copy runs the shared spawn-and-register sequence with an
        // always-placing placer: Rupture copies fall back to the corpse's
        // position instead of failing placement.
        int copyCount = config.abilities().rupture().copyCount();
        for (int i = 0; i < copyCount; i++) {
            MobTierManager.attemptSpawn(
                    () -> {
                        Entity raw = Platform.hooks().spawn(type, level, PlatformHooks.SpawnKind.REINFORCEMENT);
                        return raw instanceof Mob copy ? copy : null;
                    },
                    copy -> {
                        // Placement owns the final spot, corpse-position fallback included.
                        Vec3 spot = SafePlacement.findNearbyOrOrigin(level, copy, origin, requireFooting, taken);
                        taken.add(spot);
                        return true;
                    },
                    // Finalise before the copy enters the world: Warden (and
                    // other brain-driven mobs) seed spawn-time state here.
                    copy -> Platform.hooks().finalizeSpawn(copy, level, PlatformHooks.SpawnKind.REINFORCEMENT),
                    // Registers the copy (split-copy entry) BEFORE it enters the
                    // world, so the spawn handler won't roll a tier for it.
                    assigner,
                    copy -> level.addFreshEntity(copy),
                    // A copy that never entered the world must not stay tracked.
                    MobTierManager::removeMob);
        }
    }

    /**
     * Spawns the configured split copies with live Infusion assignment.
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
        MobTier parentTier = mob instanceof Mob m
                ? parentTierOf(MobTierManager.rollOf(m)) : MobTier.CINDER;
        apply(mob, copy -> MobTierManager.applySplitCopyTier(copy, parentTier));
    }

    /** The parent's Tier, or Cinder for a Tier-less roll (the historical split-copy default). */
    static MobTier parentTierOf(Rolled roll) {
        return roll instanceof Rolled.Tiered tiered ? tiered.tier() : MobTier.CINDER;
    }

    /** Split fizzles when a copy could not receive its one Ability. */
    static boolean canCopy(int eligibleAbilityCount) {
        return eligibleAbilityCount > 0;
    }
}
