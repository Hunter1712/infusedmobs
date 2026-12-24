package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.Rolled;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure decisions behind Rupture's split copies: which parent Tier a copy
 * inherits, and fizzling when no ability can be given to a copy.
 */
class SplitEffectTest {

    @Test
    void parentTierComesFromTheParentsTieredRoll() {
        assertEquals(MobTier.DOOM,
                SplitEffect.parentTierOf(new Rolled.Tiered(MobTier.DOOM, List.of("rupture"))));
        assertEquals(MobTier.VOID,
                SplitEffect.parentTierOf(new Rolled.Tiered(MobTier.VOID, List.of("rupture"))));
    }

    @Test
    void parentTierDefaultsToCinderForNonTieredRolls() {
        assertEquals(MobTier.CINDER, SplitEffect.parentTierOf(new Rolled.Nothing()));
        assertEquals(MobTier.CINDER, SplitEffect.parentTierOf(null));
        assertEquals(MobTier.CINDER,
                SplitEffect.parentTierOf(new Rolled.Split(MobTier.VOID, List.of("ward"))));
    }

    @Test
    void splitFizzlesWhenNoAbilityIsEligibleForACopy() {
        assertFalse(SplitEffect.canCopy(0), "empty pool must spawn no copies");
        assertTrue(SplitEffect.canCopy(1), "one eligible ability is enough for a copy");
        assertTrue(SplitEffect.canCopy(15));
    }
}
