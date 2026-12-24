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
        java.util.List<Integer> failedAt = new java.util.ArrayList<>();
        java.util.List<Throwable> causes = new java.util.ArrayList<>();
        var boom = new IllegalStateException("bad copy");

        SplitEffect.forEachCopy(3, i -> {
            attempted.add("copy" + i);
            if (i == 1) throw boom;
        }, (at, cause) -> {
            failedAt.add(at);
            causes.add(cause);
        });

        assertEquals(List.of("copy0", "copy1", "copy2"), attempted);
        assertEquals(List.of(1), failedAt);
        assertEquals(List.of(boom), causes,
                "the failure report must carry the real throwable (with stack trace), not a string");
    }

    @Test
    void parentTierComesFromTheParentsTieredRoll() {
        assertEquals(MobTier.DOOM,
                SplitEffect.parentTierOf(new Rolled.Tiered(MobTier.DOOM, List.of("rupture"))));
        assertEquals(MobTier.VOID,
                SplitEffect.parentTierOf(new Rolled.Tiered(MobTier.VOID, List.of("rupture"))));
    }

    @Test
    void parentTierDefaultsToCinderForTierlessRolls() {
        assertEquals(MobTier.CINDER, SplitEffect.parentTierOf(new Rolled.Nothing()));
        assertEquals(MobTier.CINDER, SplitEffect.parentTierOf(null));
    }

    @Test
    void parentTierCarriesFromSplitRoll() {
        // A Split parent carries its parent Tier (spec 025): a copy of a copy
        // — impossible via the pool, possible via a hand-edited save — keeps
        // that Tier instead of downgrading to Cinder.
        assertEquals(MobTier.VOID,
                SplitEffect.parentTierOf(new Rolled.Split(MobTier.VOID, List.of("ward"))));
    }

    @Test
    void splitFizzlesWhenNoAbilityIsEligibleForACopy() {
        assertFalse(SplitEffect.canCopy(0), "empty pool must spawn no copies");
        assertTrue(SplitEffect.canCopy(1), "one eligible ability is enough for a copy");
        assertTrue(SplitEffect.canCopy(15));
    }
}
