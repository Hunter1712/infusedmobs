package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TestAbilities;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.test.IsolatedState;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pool-starved roll decisions: a Tier whose configured Ability count exceeds
 * the eligible recipient pool is excluded from natural rolls entirely, and
 * dimension scaling / renormalisation operate over the remaining Tiers only.
 */
@ExtendWith(IsolatedState.class)
class TierEligibilityTest {

    private static Predicate<MobTier> eligible(ModConfig.Instance config) {
        return MobTierManager.naturalTierEligibility(config,
                recipient -> AbilityRegistry.eligibleCount(recipient, config));
    }

    @Test
    void oneEligibleAbilityLeavesOnlyCinderRollable() {
        TestAbilities.register("bane", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults();
        Predicate<MobTier> eligible = eligible(config);

        assertTrue(eligible.test(MobTier.CINDER));
        assertFalse(eligible.test(MobTier.SHADE));
        assertFalse(eligible.test(MobTier.DOOM));
        assertFalse(eligible.test(MobTier.VOID));

        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.1, 1.0, config, eligible));
        assertNull(MobTierManager.decideTier(0.2, 1.0, config, eligible),
                "excluded Tiers must not occupy any interval");
        // Scaling and renormalisation run over the remaining Tier only.
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.9, 10.0, config, eligible));
    }

    @Test
    void zeroEligibleAbilitiesExcludesEveryTier() {
        TestAbilities.register("bane", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withDisabledAbilities(java.util.List.of("bane"));
        Predicate<MobTier> eligible = eligible(config);

        assertEquals(0, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_CINDER, config));
        assertEquals(0, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_HIGHER, config));
        for (MobTier tier : MobTier.values()) {
            assertFalse(eligible.test(tier), tier + " must not be rollable");
        }
        assertNull(MobTierManager.decideTier(0.0, 1.0, config, eligible));
        assertNull(MobTierManager.decideTier(0.5, 10.0, config, eligible));
    }

    @Test
    void twoEligibleAbilitiesKeepCinderAndShadeOnly() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.register("chill", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults();
        Predicate<MobTier> eligible = eligible(config);

        assertTrue(eligible.test(MobTier.CINDER));
        assertTrue(eligible.test(MobTier.SHADE));
        assertFalse(eligible.test(MobTier.DOOM));
        assertFalse(eligible.test(MobTier.VOID));

        // Remaining total is 30%, so a 10x multiplier renormalises to a
        // 100% total: Shade 1/3 (rarest first), Cinder 2/3. Excluded Tiers
        // take no share.
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.1, 10.0, config, eligible));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.6, 10.0, config, eligible));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.95, 10.0, config, eligible));
        // At 0.5x the remaining total is 15%: Shade 5%, Cinder 10%.
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.04, 0.5, config, eligible));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.09, 0.5, config, eligible));
        assertNull(MobTierManager.decideTier(0.16, 0.5, config, eligible));
    }

    @Test
    void blacklistedAbilityShrinksTheEligiblePool() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.register("chill", TriggerType.HURT);
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withDisabledAbilities(java.util.List.of("chill"));
        Predicate<MobTier> eligible = eligible(config);

        assertTrue(eligible.test(MobTier.CINDER));
        assertFalse(eligible.test(MobTier.SHADE));
        assertEquals(1, AbilityRegistry.eligibleCount(
                AbilityRegistry.Recipient.NATURAL_HIGHER, config));
    }

    @Test
    void higherTierDrawsIgnoreCinderOnlyExclusions() {
        TestAbilities.register("bane", TriggerType.HURT);
        TestAbilities.registerBequest();
        ModConfig.Instance config = ModConfig.Instance.defaults();
        Predicate<MobTier> eligible = eligible(config);

        // One Cinder-eligible Ability (Bequest excluded), two for higher Tiers.
        assertTrue(eligible.test(MobTier.CINDER));
        assertTrue(eligible.test(MobTier.SHADE));
        assertFalse(eligible.test(MobTier.DOOM));
        assertFalse(eligible.test(MobTier.VOID));
    }
}
