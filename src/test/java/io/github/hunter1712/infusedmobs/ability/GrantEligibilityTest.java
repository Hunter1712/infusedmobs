package io.github.hunter1712.infusedmobs.ability;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the pool's recipient matrix behind the one draw/eligibility seam:
 * exclusions declared at registration decide who may receive an Ability,
 * composed with the shared grant rule — callers never filter by id.
 */
class GrantEligibilityTest {

    private static AbilityRegistry pool() {
        AbilityRegistry registry = new AbilityRegistry();
        registry.add("open", "Open", TriggerType.HURT, (mob, target, damage) -> {});
        registry.add("support", "Support", TriggerType.DEATH, (mob, target, damage) -> {},
                Set.of(AbilityRegistry.Recipient.NATURAL_CINDER,
                        AbilityRegistry.Recipient.SPLIT_COPY,
                        AbilityRegistry.Recipient.CONVERSION));
        registry.add("splitter", "Splitter", TriggerType.DEATH, (mob, target, damage) -> {},
                Set.of(AbilityRegistry.Recipient.SPLIT_COPY));
        return registry;
    }

    private static Set<String> drawnIds(AbilityRegistry registry,
                                        AbilityRegistry.Recipient recipient) {
        return Set.copyOf(registry.randomFor(recipient, 10, new Random(42), id -> true)
                .stream().map(Ability::id).toList());
    }

    @Test
    void naturalCinderExcludesDeclaredSupport() {
        assertEquals(Set.of("open", "splitter"),
                drawnIds(pool(), AbilityRegistry.Recipient.NATURAL_CINDER));
    }

    @Test
    void naturalHigherDrawsEverything() {
        assertEquals(Set.of("open", "support", "splitter"),
                drawnIds(pool(), AbilityRegistry.Recipient.NATURAL_HIGHER));
    }

    @Test
    void splitCopyExcludesSupportAndSplitter() {
        assertEquals(Set.of("open"),
                drawnIds(pool(), AbilityRegistry.Recipient.SPLIT_COPY));
    }

    @Test
    void conversionExcludesSupportOnly() {
        assertEquals(Set.of("open", "splitter"),
                drawnIds(pool(), AbilityRegistry.Recipient.CONVERSION));
    }

    @Test
    void eligibilityComposesWithGrantRule() {
        AbilityRegistry registry = pool();
        var eligible = registry.eligibility(
                AbilityRegistry.Recipient.NATURAL_HIGHER, id -> !id.equals("open"));

        assertFalse(eligible.test("open"), "grant rule rejects it everywhere");
        assertTrue(eligible.test("support"));
    }

    @Test
    void clearDropsDeclarationsWithThePool() {
        AbilityRegistry registry = pool();
        registry.clear();
        registry.add("support", "Support", TriggerType.DEATH, (mob, target, damage) -> {});

        assertEquals(Set.of("support"),
                drawnIds(registry, AbilityRegistry.Recipient.SPLIT_COPY));
    }
}
