package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.InfusedMobsMod;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;
import io.github.hunter1712.infusedmobs.placement.SafePlacement;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.Rolled;
import io.github.hunter1712.infusedmobs.tier.SpawnSequence;

import net.minecraft.server.level.ServerLevel;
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

    private static final org.slf4j.Logger LOGGER = InfusedMobsMod.LOGGER;

    /**
     * Spawns the configured split copies of the given mob at safe positions.
     * Does nothing if called on the client side. The Gamerule Gate is
     * owned by the death dispatch ({@code MobDeathTrigger}), not here.
     * <p>
     * One config snapshot governs the whole split: the eligibility check
     * that decides whether copies spawn and every copy's draw read the
     * same instance the assigner was built from.
     *
     * @param mob the dying mob
     * @param assigner registers each copy before it enters the world
     */
    private static void apply(LivingEntity mob, ModConfig.Instance config, Consumer<Mob> assigner) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        if (!canCopy(AbilityRegistry.eligibleCount(AbilityRegistry.Recipient.SPLIT_COPY, config))) {
            return;
        }

        EntityType<?> type = mob.getType();
        Vec3 origin = mob.position();
        boolean requireFooting = mob.onGround();
        Set<Vec3> taken = new HashSet<>();
        // Each copy runs the shared spawn sequence with the split-nearby
        // placement policy: copies fan out around the corpse and fall back
        // to its position, so placement never fails here.
        int copyCount = config.abilities().rupture().copyCount();
        forEachCopy(copyCount, i -> {
            SpawnSequence.Outcome outcome = SpawnSequence.run(level, type, PlatformHooks.SpawnKind.REINFORCEMENT,
                    copy -> {
                        SafePlacement.PlacementResult result = SafePlacement.place(
                                level, copy, origin, requireFooting, taken,
                                SafePlacement.OriginPolicy.NEARBY_OR_ORIGIN);
                        if (result instanceof SafePlacement.PlacementResult.Placed placed) {
                            taken.add(placed.position());
                        }
                        return result;
                    },
                    assigner);
            if (outcome.kind() != SpawnSequence.Kind.SPAWNED) {
                // Silent copy loss reads as intended randomness; name it.
                LOGGER.warn("Rupture split copy {} of {} did not spawn ({})",
                        i, type, outcome.kind());
            }
        }, (at, cause) -> LOGGER.error("Rupture split copy {} failed", at, cause));
    }

    /**
     * Attempts every copy in order; one throwing copy is reported (with its
     * real throwable, so the stack trace survives) and the rest still spawn,
     * so an exotic mob type cannot break the whole chain.
     */
    static void forEachCopy(int count, java.util.function.IntConsumer attempt,
                            java.util.function.BiConsumer<Integer, Throwable> onFailure) {
        for (int i = 0; i < count; i++) {
            try {
                attempt.accept(i);
            } catch (RuntimeException | Error failure) {
                onFailure.accept(i, failure);
            }
        }
    }

    /**
     * Spawns the configured split copies with live Infusion assignment.
     * <p>
     * This default wires the Infusion seam directly; it is the live
     * adapter, not a layer to mock. Rupture registration stays in the
     * Ability pool (with the other 14 abilities, locked by registration
     * tests), so this return edge is the documented direction: Ability
     * pool → Infusion seam, never the reverse.
     *
     * @param mob the dying mob
     */
    public static void apply(LivingEntity mob) {
        ModConfig.Instance config = ModConfig.get();
        MobTier parentTier = mob instanceof Mob m
                ? parentTierOf(MobTierManager.rollOf(m)) : MobTier.CINDER;
        apply(mob, config, copy -> MobTierManager.applySplitCopyTier(copy, parentTier, config));
    }

    /** The parent's Tier, or Cinder for a Tier-less roll (the historical split-copy default). */
    static MobTier parentTierOf(Rolled roll) {
        MobTier tier = Rolled.tierOf(roll);
        return tier != null ? tier : MobTier.CINDER;
    }

    /** Split fizzles when a copy could not receive its one Ability. */
    static boolean canCopy(int eligibleAbilityCount) {
        return eligibleAbilityCount > 0;
    }
}
