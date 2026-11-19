package io.github.hunter1712.infusedmobs.ability;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.test.IsolatedState;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link AbilityRegistry} query methods.
 * <p>
 * The pool is populated with fake abilities via the package-private
 * {@link AbilityRegistry#all} test hook — no Minecraft class initialisation
 * required. {@link #reset()} keeps every test deterministic, and
 * {@link #cleanup()} restores the empty-registry state for other test
 * classes that assume no abilities are registered.
 */
@ExtendWith(IsolatedState.class)
class AbilityRegistryTest {

    private static void register(String id, TriggerType trigger) {
        TestAbilities.register(id, trigger);
    }

    // ========================================
    // Empty-registry edge cases
    // ========================================

    @Test
    void getRandomAbilitiesReturnsEmptyWhenAllCountsZero() {
        register("bane", TriggerType.HURT);
        List<Ability> result = AbilityRegistry.getRandomAbilities(0);
        assertTrue(result.isEmpty());
    }

    @Test
    void getRandomAbilitiesReturnsEmptyWhenRegistryIsEmpty() {
        // With an empty registry, requesting any count > 0 should return
        // an empty list, but never throw.
        List<Ability> result = AbilityRegistry.getRandomAbilities(5);
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void getRandomAbilitiesReturnsUnmodifiableList() {
        List<Ability> result = AbilityRegistry.getRandomAbilities(0);
        assertThrows(UnsupportedOperationException.class, () -> result.add(null));
    }

    // ========================================
    // Drawing from a populated pool
    // ========================================

    @Test
    void drawReturnsRequestedCountWithoutDuplicates() {
        register("bane", TriggerType.HURT);
        register("chill", TriggerType.HURT);
        register("ward", TriggerType.TICK);
        register("rupture", TriggerType.DEATH);

        List<Ability> result = AbilityRegistry.getRandomAbilities(3);
        assertEquals(3, result.size());
        assertEquals(3, result.stream().map(Ability::id).distinct().count());
        // Every drawn ability comes from the registered pool
        assertTrue(result.stream().allMatch(a -> List.of("bane", "chill", "ward", "rupture")
                .contains(a.id())));
    }

    @Test
    void drawCappedByPoolSize() {
        register("bane", TriggerType.HURT);
        register("ward", TriggerType.TICK);

        List<Ability> result = AbilityRegistry.getRandomAbilities(10);
        assertEquals(2, result.size());
    }

    // ========================================
    // Id-based exclusion (Rupture split copies)
    // ========================================

    @Test
    void excludedIdNeverAppears() {
        register("bane", TriggerType.HURT);
        register("combust", TriggerType.DEATH);
        register("rupture", TriggerType.DEATH);

        // Repeated draws must never contain the excluded id
        for (int i = 0; i < 20; i++) {
            List<Ability> result = AbilityRegistry.getRandomAbilities(5, "rupture");
            assertTrue(result.stream().noneMatch(a -> a.id().equals("rupture")),
                    "draw #" + i + " contained the excluded ability");
        }
    }

    @Test
    void onlyExcludedIdIsRemoved_otherDeathAbilitiesStillDrawable() {
        register("bane", TriggerType.HURT);
        register("combust", TriggerType.DEATH);
        register("rupture", TriggerType.DEATH);

        // The user requirement: split copies may roll ANY ability except
        // Rupture itself — Combust (also DEATH-trigger) must stay available.
        boolean sawCombust = false;
        for (int i = 0; i < 50; i++) {
            List<Ability> result = AbilityRegistry.getRandomAbilities(2, "rupture");
            if (result.stream().anyMatch(a -> a.id().equals("combust"))) {
                sawCombust = true;
                break;
            }
        }
        assertTrue(sawCombust, "Combust should be drawable when only rupture is excluded");
    }

    @Test
    void unknownExcludedIdIsNoop() {
        register("bane", TriggerType.HURT);
        register("ward", TriggerType.TICK);

        List<Ability> result = AbilityRegistry.getRandomAbilities(2, "does-not-exist");
        assertEquals(2, result.size());
    }

    @Test
    void excludingEverythingReturnsEmpty() {
        register("rupture", TriggerType.DEATH);

        List<Ability> result = AbilityRegistry.getRandomAbilities(1, "rupture");
        assertTrue(result.isEmpty());
    }

    // ========================================
    // Id lookup order contract (#14)
    // ========================================

    @Test
    void getAbilitiesByIdsPreservesInputOrder() {
        register("bane", TriggerType.HURT);
        register("chill", TriggerType.HURT);
        register("ward", TriggerType.TICK);

        List<Ability> result = AbilityRegistry.getAbilitiesByIds(List.of("ward", "bane"));

        assertEquals(List.of("ward", "bane"), result.stream().map(Ability::id).toList());
    }

    @Test
    void getAbilitiesByIdsSkipsUnknownIds() {
        register("bane", TriggerType.HURT);

        List<Ability> result = AbilityRegistry.getAbilitiesByIds(List.of("bane", "nope", "ward"));

        assertEquals(List.of("bane"), result.stream().map(Ability::id).toList());
    }

    // ========================================
    // Instance isolation (fresh registry per test, no reset)
    // ========================================

    private static AbilityRegistry registryWith(String... ids) {
        AbilityRegistry registry = new AbilityRegistry();
        for (String id : ids) {
            registry.add(id, id, TriggerType.HURT, (mob, target, damage) -> {});
        }
        return registry;
    }

    @Test
    void instancesAreIsolated() {
        AbilityRegistry a = registryWith("bane");
        AbilityRegistry b = new AbilityRegistry();

        assertEquals(1, a.allIds().size());
        assertTrue(b.allIds().isEmpty());
    }

    @Test
    void duplicateRegistrationFailsFast() {
        AbilityRegistry registry = registryWith("bane");

        assertThrows(IllegalArgumentException.class,
                () -> registry.add("bane", "Bane", TriggerType.HURT, (mob, target, damage) -> {}));
    }

    @Test
    void clearEmptiesRegistry() {
        AbilityRegistry registry = registryWith("bane");
        registry.clear();

        assertTrue(registry.allIds().isEmpty());
        assertTrue(registry.random(1).isEmpty());
    }

    // ========================================
    // forTrigger — pure trigger filter
    // ========================================

    private static Ability ability(String id, TriggerType trigger) {
        return new Ability(id, id, trigger, (mob, target, damage) -> {});
    }

    @Test
    void forTriggerGroupsByTrigger() {
        Ability bane = ability("bane", TriggerType.HURT);
        Ability thorns = ability("thorns", TriggerType.HURT);
        Ability ward = ability("ward", TriggerType.TICK);
        List<Ability> abilities = List.of(bane, thorns, ward);

        assertEquals(List.of(bane, thorns), AbilityRegistry.forTrigger(abilities, TriggerType.HURT));
        assertEquals(List.of(ward), AbilityRegistry.forTrigger(abilities, TriggerType.TICK));
        assertTrue(AbilityRegistry.forTrigger(abilities, TriggerType.DEATH).isEmpty());
    }

    @Test
    void thornsOnlyIsNeverTickCapable() {
        // Thorns is reactive HURT, never passive: a thorns-only mob must not
        // appear in the tick scan, so passive iteration only visits mobs it
        // can actually affect.
        List<Ability> abilities = List.of(ability("thorns", TriggerType.HURT));

        assertEquals(abilities, AbilityRegistry.forTrigger(abilities, TriggerType.HURT));
        assertTrue(AbilityRegistry.forTrigger(abilities, TriggerType.TICK).isEmpty());
    }

    @Test
    void forTriggerEmptyStaysEmpty() {
        assertTrue(AbilityRegistry.forTrigger(List.of(), TriggerType.HURT).isEmpty());
        assertTrue(AbilityRegistry.forTrigger(List.of(), TriggerType.TICK).isEmpty());
        assertTrue(AbilityRegistry.forTrigger(List.of(), TriggerType.DEATH).isEmpty());
    }

    // ========================================
    // Split-copy draw + offensive partition (deepening)
    // ========================================

    @Test
    void ruptureIdIsStable() {
        assertEquals("rupture", AbilityRegistry.RUPTURE_ID);
    }

    @Test
    void splitCopyDrawNeverContainsRupture() {
        register("bane", TriggerType.HURT);
        register("combust", TriggerType.DEATH);
        register("rupture", TriggerType.DEATH);

        for (int i = 0; i < 20; i++) {
            List<Ability> result = AbilityRegistry.getSplitCopyAbilities(ModConfig.Instance.defaults());
            assertTrue(result.size() <= 1);
            assertTrue(result.stream().noneMatch(a -> a.id().equals(AbilityRegistry.RUPTURE_ID)));
        }
    }

    @Test
    void offensiveHurtExcludesThornsButKeepsOtherHurt() {
        Ability bane = ability("bane", TriggerType.HURT);
        Ability thorns = ability("thorns", TriggerType.HURT);
        Ability ward = ability("ward", TriggerType.TICK);

        assertEquals(List.of(bane),
                AbilityRegistry.offensiveHurtAbilities(List.of(bane, thorns, ward)));
    }

    @Test
    void offensiveHurtEmptyStaysEmpty() {
        assertTrue(AbilityRegistry.offensiveHurtAbilities(List.of()).isEmpty());
    }

    @Test
    void offensiveHurtReturnsUnmodifiableList() {
        Ability bane = ability("bane", TriggerType.HURT);

        List<Ability> result = AbilityRegistry.offensiveHurtAbilities(List.of(bane));

        assertThrows(UnsupportedOperationException.class, () -> result.add(bane));
    }

    // ========================================
    // Tick-capability probe (live-roll scan seam)
    // ========================================

    @Test
    void hasTickAbilitiesTrueOnlyWhenTickPresent() {
        register("bane", TriggerType.HURT);
        register("wraith", TriggerType.TICK);

        assertTrue(AbilityRegistry.hasTickAbilities(List.of("bane", "wraith")));
        assertFalse(AbilityRegistry.hasTickAbilities(List.of("bane")));
        assertFalse(AbilityRegistry.hasTickAbilities(List.of()));
        assertFalse(AbilityRegistry.hasTickAbilities(List.of("nope")));
    }

    @Test
    void thornsAloneIsNeverTickCapable() {
        register("thorns", TriggerType.HURT);

        assertFalse(AbilityRegistry.hasTickAbilities(List.of("thorns")));
    }

    // ========================================
    // Firing — triggers cross one seam
    // ========================================

    private static Ability counting(String id, TriggerType trigger, List<String> applied) {
        return new Ability(id, id, trigger, (mob, target, damage) -> applied.add(id));
    }

    @Test
    void fireOffensiveHurtAppliesNonThornsHurtOnly() {
        List<String> applied = new ArrayList<>();
        Ability bane = counting("bane", TriggerType.HURT, applied);
        Ability thorns = counting("thorns", TriggerType.HURT, applied);
        Ability ward = counting("ward", TriggerType.TICK, applied);

        AbilityRegistry.fireOffensiveHurt(List.of(bane, thorns, ward), null, null, 1.0f);

        assertEquals(List.of("bane"), applied);
    }

    @Test
    void fireOffensiveHurtPassesDamageThrough() {
        List<Float> seen = new ArrayList<>();
        Ability bane = new Ability("bane", "bane", TriggerType.HURT,
                (mob, target, damage) -> seen.add(damage));

        AbilityRegistry.fireOffensiveHurt(List.of(bane), null, null, 2.5f);

        assertEquals(List.of(2.5f), seen);
    }

    @Test
    void fireThornsAppliesRegisteredThorns() {
        List<Float> seen = new ArrayList<>();
        AbilityRegistry.register("thorns", "Thorns", TriggerType.HURT,
                (mob, target, damage) -> seen.add(damage));

        AbilityRegistry.fireThorns(null, null, 3.0f);

        assertEquals(List.of(3.0f), seen);
    }

    @Test
    void fireThornsNoopWhenUnregistered() {
        assertDoesNotThrow(() -> AbilityRegistry.fireThorns(null, null, 1.0f));
    }

    @Test
    void fireTickAppliesTickOnly() {
        List<String> applied = new ArrayList<>();
        Ability ward = counting("ward", TriggerType.TICK, applied);
        Ability bane = counting("bane", TriggerType.HURT, applied);

        AbilityRegistry.fireTick(List.of(ward, bane), null);

        assertEquals(List.of("ward"), applied);
    }

    @Test
    void fireDeathAppliesDeathOnly() {
        List<String> applied = new ArrayList<>();
        Ability rupture = counting("rupture", TriggerType.DEATH, applied);
        Ability bane = counting("bane", TriggerType.HURT, applied);

        AbilityRegistry.fireDeath(List.of(rupture, bane), null, null);

        assertEquals(List.of("rupture"), applied);
    }

    // ========================================
    // fireForTrigger — single dispatch per TriggerType
    // ========================================

    @Test
    void fireForTriggerTickAppliesTickOnly() {
        List<String> applied = new ArrayList<>();
        Ability ward = counting("ward", TriggerType.TICK, applied);
        Ability bane = counting("bane", TriggerType.HURT, applied);

        AbilityRegistry.fireForTrigger(List.of(ward, bane), TriggerType.TICK, null, null, 0f);

        assertEquals(List.of("ward"), applied);
    }

    @Test
    void fireForTriggerDeathAppliesDeathOnly() {
        List<String> applied = new ArrayList<>();
        Ability rupture = counting("rupture", TriggerType.DEATH, applied);
        Ability bane = counting("bane", TriggerType.HURT, applied);

        AbilityRegistry.fireForTrigger(List.of(rupture, bane), TriggerType.DEATH, null, null, 0f);

        assertEquals(List.of("rupture"), applied);
    }

    @Test
    void fireForTriggerHurtPassesThroughWithoutPlayerCheck() {
        // Player-only gating lives in MobHurtTrigger, not behind this seam:
        // the dispatch passes target and damage straight through.
        List<Float> seen = new ArrayList<>();
        Ability bane = new Ability("bane", "bane", TriggerType.HURT,
                (mob, target, damage) -> seen.add(damage));

        AbilityRegistry.fireForTrigger(List.of(bane), TriggerType.HURT, null, null, 2.5f);

        assertEquals(List.of(2.5f), seen);
    }

    @Test
    void fireForTriggerEmptyStaysEmpty() {
        assertDoesNotThrow(() ->
                AbilityRegistry.fireForTrigger(List.of(), TriggerType.TICK, null, null, 0f));
        assertDoesNotThrow(() ->
                AbilityRegistry.fireForTrigger(List.of(), TriggerType.DEATH, null, null, 0f));
        assertDoesNotThrow(() ->
                AbilityRegistry.fireForTrigger(List.of(), TriggerType.HURT, null, null, 0f));
    }
}
