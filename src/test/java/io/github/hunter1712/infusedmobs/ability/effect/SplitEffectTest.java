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
 * inherits, fizzling when no ability can be given to a copy, and one bad
 * copy not stopping the rest of the split.
 */
class SplitEffectTest {

    @Test
    void oneThrowingCopyDoesNotStopTheRest() {
        java.util.List<String> attempted = new java.util.ArrayList<>();
        java.util.List<String> failures = new java.util.ArrayList<>();

        SplitEffect.forEachCopy(3, i -> {
            attempted.add("copy" + i);
            if (i == 1) throw new IllegalStateException("bad copy");
        }, failures::add);

        assertEquals(List.of("copy0", "copy1", "copy2"), attempted);
        assertEquals(1, failures.size());
    }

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
