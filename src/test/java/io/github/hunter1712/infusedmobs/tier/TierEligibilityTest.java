package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TestAbilities;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.test.IsolatedState;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pool-starved roll decisions through the First Evaluation interface: a Tier
 * whose configured Ability count exceeds the eligible recipient pool is
 * excluded from natural rolls entirely, and dimension scaling /
 * renormalisation operate over the remaining Tiers only.
 */
@ExtendWith(IsolatedState.class)
class TierEligibilityTest {

    /** Judges a fresh monster (active, unblocked) at the given roll and multiplier. */
    private static MobTier rolledTier(ModConfig.Instance config, double roll) {
        UUID id = UUID.randomUUID();
        FirstEvaluation evaluation = new FirstEvaluation(new InfusedRegistry());
        return evaluation.evaluate(new FirstEvaluation.Input(
                id, null, false, false, true, InfusionGate.Status.ACTIVE,
                "minecraft:overworld", () -> roll, config,
                recipient -> AbilityRegistry.eligibleCount(recipient, config),
                // Full draw: honour the count so eligibility (the subject
                // here) is measured, not the short-drawer degrade.
                (tier, count, cfg) -> {
                    java.util.List<io.github.hunter1712.infusedmobs.ability.Ability> abilities =
                            new java.util.ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        abilities.add(new io.github.hunter1712.infusedmobs.ability.Ability(
                                "filler-" + i, "Filler",
                                io.github.hunter1712.infusedmobs.ability.TriggerType.TICK,
                                (mob, target, damage) -> {}));
                    }
                    return abilities;
                })).tier();
    }

    private static ModConfig.Instance withMultiplier(ModConfig.Instance config, double multiplier) {
        return config.toBuilder()
                .worldChanceMultipliers(Map.of("minecraft:overworld", multiplier))
                .build();
    }

    @Test
    void oneEligibleAbilityLeavesOnlyCinderRollable() {
        TestAbilities.register("bane", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults();

        assertEquals(MobTier.CINDER, rolledTier(config, 0.1));
        assertNull(rolledTier(config, 0.2),
                "excluded Tiers must not occupy any interval");
        // Scaling and renormalisation run over the remaining Tier only.
        assertEquals(MobTier.CINDER, rolledTier(withMultiplier(config, 10.0), 0.9));
    }

    @Test
    void zeroEligibleAbilitiesExcludesEveryTier() {
        TestAbilities.register("bane", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withDisabledAbilities(java.util.List.of("bane"));

        assertEquals(0, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_CINDER, config));
        assertEquals(0, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_HIGHER, config));
        assertNull(rolledTier(config, 0.0));
        assertNull(rolledTier(withMultiplier(config, 10.0), 0.5));
    }

    @Test
    void twoEligibleAbilitiesKeepCinderAndShadeOnly() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.register("chill", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults();

        // Remaining total is 30%, so a 10x multiplier renormalises to a
        // 100% total: Shade 1/3 (rarest first), Cinder 2/3. Excluded Tiers
        // take no share.
        ModConfig.Instance scaled = withMultiplier(config, 10.0);
        assertEquals(MobTier.SHADE, rolledTier(scaled, 0.1));
        assertEquals(MobTier.CINDER, rolledTier(scaled, 0.6));
        assertEquals(MobTier.CINDER, rolledTier(scaled, 0.95));
        // At 0.5x the remaining total is 15%: Shade 5%, Cinder 10%.
        ModConfig.Instance halved = withMultiplier(config, 0.5);
        assertEquals(MobTier.SHADE, rolledTier(halved, 0.04));
        assertEquals(MobTier.CINDER, rolledTier(halved, 0.09));
        assertNull(rolledTier(halved, 0.16));
    }

    @Test
    void blacklistedAbilityShrinksTheEligiblePool() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.register("chill", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withDisabledAbilities(java.util.List.of("chill"));

        // One eligible Ability: only Cinder (1 Ability) can roll.
        assertEquals(MobTier.CINDER, rolledTier(config, 0.1));
        assertNull(rolledTier(config, 0.3),
                "Shade needs 2 Abilities from a pool of 1");
        assertEquals(1, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_HIGHER, config));
    }

    @Test
    void higherTierDrawsIgnoreCinderOnlyExclusions() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.register(AbilityRegistry.BEQUEST_ID, TriggerType.DEATH,
                java.util.Set.of(AbilityRegistry.Recipient.NATURAL_CINDER,
                        AbilityRegistry.Recipient.SPLIT_COPY,
                        AbilityRegistry.Recipient.CONVERSION));
        ModConfig.Instance config = ModConfig.Instance.defaults();

        // One Cinder-eligible Ability (Bequest excluded), two for higher Tiers:
        // Shade (2 Abilities) rolls, Doom (3) does not.
        assertEquals(MobTier.SHADE, rolledTier(config, 0.05));
        assertNull(rolledTier(config, 0.4),
                "only Cinder (20%) and Shade (10%) occupy intervals");
    }
}
