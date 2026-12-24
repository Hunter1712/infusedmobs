package io.github.hunter1712.infusedmobs.config;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins config version 6: the Ability Blacklist against the live pool and the
 * per-dimension chance multiplier map. Pure parsing/clamping — no disk.
 */
class AbilityBlacklistConfigTest {

    private static final List<String> KNOWN =
            List.of("bane", "chill", "ward", "rupture", "bequest");
    private static final int POOL = KNOWN.size();

    private static ModConfig.Instance clamped(ModConfig.Instance instance, List<String> warnings) {
        return instance.clamped(POOL, KNOWN, warnings);
    }

    private static ModConfig.Instance clamped(ModConfig.Instance instance) {
        return clamped(instance, new ArrayList<>());
    }

    // ========================================
    // defaults and upgrade path
    // ========================================

    @Test
    void defaultsHaveEmptyNewFields() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        assertTrue(defaults.disabledAbilities().isEmpty());
        assertTrue(defaults.worldChanceMultipliers().isEmpty());
        assertEquals(8, defaults.configVersion());
    }

    @Test
    void versionFiveConfigBackfillsBothFieldsWithNoWarnings() {
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance upgraded = clamped(ModConfig.Instance.defaults().toBuilder()
                .configVersion(5)
                .worldBlacklist(List.of("minecraft:overworld"))
                .build(), warnings).backfillFromDefaults();

        assertTrue(warnings.isEmpty());
        assertEquals(8, upgraded.configVersion());
        assertTrue(upgraded.disabledAbilities().isEmpty());
        assertTrue(upgraded.worldChanceMultipliers().isEmpty());
        assertEquals(List.of("minecraft:overworld"), upgraded.worldBlacklist());
    }

    // ========================================
    // disabledAbilities
    // ========================================

    @Test
    void knownAbilitySurvivesAndReportsDisabled() {
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder()
                .disabledAbilities(List.of("  bane  ", "bane", "chill"))
                .build(), warnings);

        assertEquals(List.of("bane", "chill"), fixed.disabledAbilities());
        assertTrue(fixed.isAbilityDisabled("bane"));
        assertTrue(fixed.isAbilityDisabled(" chill "));
        assertFalse(fixed.isAbilityDisabled("ward"));
        assertFalse(fixed.isAbilityDisabled(null));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void unknownAbilityIdsAreDroppedWithOneWarning() {
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder()
                .disabledAbilities(List.of("bane", "nope", "also_nope"))
                .build(), warnings);

        assertEquals(List.of("bane"), fixed.disabledAbilities());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("disabledAbilities"));
        assertTrue(warnings.get(0).contains("nope"));
    }

    @Test
    void nullDisabledAbilitiesBecomesEmpty() {
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder()
                .disabledAbilities(null)
                .build(), warnings);

        assertTrue(fixed.disabledAbilities().isEmpty());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void withDisabledAbilitiesReplacesListAndPreservesOtherFields() {
        ModConfig.Instance original = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"))
                .withMobBlacklist(List.of("minecraft:spider"));
        ModConfig.Instance updated = original.withDisabledAbilities(Arrays.asList("ward", " ward ", null, ""));

        assertEquals(List.of("ward"), updated.disabledAbilities());
        assertEquals(original.worldBlacklist(), updated.worldBlacklist());
        assertEquals(original.mobBlacklist(), updated.mobBlacklist());
        assertEquals(original.cinder(), updated.cinder());
    }

    // ========================================
    // worldChanceMultipliers (schema and validation; tuning lands next)
    // ========================================

    @Test
    void multiplierMapDropsMalformedKeysAndClampsValues() {
        ModConfig.Instance fixed = ModConfig.Instance.defaults();

        // Exercised through JSON so the non-numeric value goes down the same
        // path a hand-edited file would.
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance parsed = ModConfig.parseOrNull("""
                {"worldChanceMultipliers": {
                  "minecraft:overworld": 2.0,
                  "backrooms:*": 0.5,
                  "*": 10.0,
                  "badkey": 1.0,
                  "backrooms:level*": 1.0,
                  "minecraft:the_nether": -3.0,
                  "minecraft:the_end": 99.0,
                  "fast": 1.0
                }}
                """);
        ModConfig.Instance clamped = parsed.clamped(POOL, KNOWN, warnings);
        Map<String, Double> map = clamped.worldChanceMultipliers();

        assertEquals(Map.of(
                "minecraft:overworld", 2.0,
                "backrooms:*", 0.5,
                "*", 10.0,
                "minecraft:the_nether", 0.0,
                "minecraft:the_end", 10.0), map);
        List<String> multiplierWarnings = warnings.stream()
                .filter(w -> w.contains("worldChanceMultipliers")).toList();
        assertEquals(5, multiplierWarnings.size()); // 3 dropped + 2 clamped
        assertTrue(multiplierWarnings.get(0).contains("worldChanceMultipliers"));
    }

    @Test
    void nonObjectMultiplierFieldReadsAsMissingNotMalformedJson() {
        // Like every other wrong-typed field: missing, so backfill substitutes
        // the empty map and the rest of the file survives (not a crash, not a wipe).
        ModConfig.Instance parsed = ModConfig.parseOrNull("{\"worldChanceMultipliers\": \"oops\"}");
        assertNotNull(parsed);
        assertNull(parsed.worldChanceMultipliers());
    }

    @Test
    void nanMultiplierFallsBackToOne() {
        Map<String, Double> map = new LinkedHashMap<>();
        map.put("minecraft:overworld", Double.NaN);
        List<String> warnings = new ArrayList<>();

        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder().worldChanceMultipliers(map).build(), warnings);

        assertEquals(Map.of("minecraft:overworld", 1.0), fixed.worldChanceMultipliers());
        assertEquals(1, warnings.size());
    }

    @Test
    void multiplierPrecedenceExactThenNamespaceThenGlobal() {
        ModConfig.Instance config = ModConfig.parseOrNull("""
                {"worldChanceMultipliers": {
                  "*": 1.5,
                  "backrooms:*": 2.0,
                  "backrooms:level_0": 3.0
                }}
                """).clamped(POOL, KNOWN, new ArrayList<>());

        assertEquals(3.0, config.chanceMultiplier("backrooms:level_0"));
        assertEquals(2.0, config.chanceMultiplier("backrooms:level_71"));
        assertEquals(1.5, config.chanceMultiplier("minecraft:overworld"));
        assertEquals(1.0, config.chanceMultiplier(null));
        assertEquals(1.0, ModConfig.Instance.defaults().chanceMultiplier("minecraft:overworld"));
    }

    @Test
    void cleanMultiplierMapWarnsNothingAndIsIdempotent() {
        List<String> warnings = new ArrayList<>();
        ModConfig.Instance once = clamped(ModConfig.Instance.defaults().toBuilder()
                .worldChanceMultipliers(Map.of("minecraft:the_nether", 1.5))
                .build(), warnings);
        List<String> secondWarnings = new ArrayList<>();

        assertEquals(Map.of("minecraft:the_nether", 1.5), once.worldChanceMultipliers());
        assertTrue(warnings.isEmpty());
        assertEquals(once, once.clamped(POOL, KNOWN, secondWarnings));
        assertTrue(secondWarnings.isEmpty());
    }
}
