package io.github.hunter1712.infusedmobs.config;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.test.FakePlatform;
import io.github.hunter1712.infusedmobs.tier.MobTier;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-logic tests for {@link ModConfig} records and defaults.
 * <p>
 * These tests do not load from disk — they verify the default values
 * and record behaviour only.
 */
class ModConfigTest {

    /** A valid tier config used as filler for tiers not under test. */
    private static final ModConfig.TierConfig VALID_TIER = new ModConfig.TierConfig(0.1, 1, 1.0, 1.0);

    // ========================================
    // Existing tests (updated for new Instance fields)
    // ========================================

    @Test
    void defaultsHaveAllTiersConfigured() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        assertNotNull(defaults.cinder());
        assertNotNull(defaults.shade());
        assertNotNull(defaults.doom());
        assertNotNull(defaults.voidTier());
    }

    @Test
    void everyRegisteredAbilityHasExactlyOneConfigSection() {
        // The schema declaration is the single home: sections and registered
        // Abilities must agree exactly, in both directions.
        Platform.setProvider(new FakePlatform());
        AbilityRegistry.resetForTests();
        try {
            AbilityRegistry.registerAll();
            assertEquals(new HashSet<>(AbilityRegistry.getAllAbilityIds()),
                    new HashSet<>(ModConfig.AbilityConfigs.sectionNames()),
                    "config sections and registered Abilities drifted apart");
            assertEquals(AbilityRegistry.getAllAbilityIds().size(),
                    ModConfig.AbilityConfigs.sectionNames().size(),
                    "duplicate section or Ability id");
        } finally {
            AbilityRegistry.resetForTests();
            Platform.resetForTests();
        }
    }

    @Test
    void forTierReturnsCorrectConfig() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        assertEquals(defaults.cinder(), defaults.forTier(MobTier.CINDER));
        assertEquals(defaults.shade(), defaults.forTier(MobTier.SHADE));
        assertEquals(defaults.doom(), defaults.forTier(MobTier.DOOM));
        assertEquals(defaults.voidTier(), defaults.forTier(MobTier.VOID));
    }

    @Test
    void defaultValueRanges() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();

        // Tier fields are positive
        for (var tc : new ModConfig.TierConfig[]{defaults.cinder(), defaults.shade(), defaults.doom(), defaults.voidTier()}) {
            assertTrue(tc.spawnChance() > 0, "spawnChance should be > 0");
            assertTrue(tc.abilityCount() > 0, "abilityCount should be > 0");
            assertTrue(tc.healthMultiplier() >= 1.0, "healthMultiplier should be >= 1.0");
            assertTrue(tc.xpMultiplier() >= 1.0, "xpMultiplier should be >= 1.0");
        }

        // Per-Ability defaults preserve the pre-per-Ability numbers except
        // Vitriol (one random piece at 16): status 60 ticks / amplifier 0,
        // Hellfire 5s, Siphon 1.0, Thorns 0.15, Combust
        // 4.0/2.0/4.0/1.0, Rupture 2 copies, Bequest 8.0.
        var abilities = defaults.abilities();
        for (var section : List.of(abilities.bane(), abilities.chill(), abilities.decay(), abilities.hex(),
                abilities.ward(), abilities.frenzy(), abilities.wraith(), abilities.blight())) {
            assertEquals(Integer.valueOf(60), section.durationTicks());
            assertEquals(Integer.valueOf(0), section.amplifier());
        }
        assertEquals(Integer.valueOf(5), abilities.hellfire().fireSeconds());
        assertEquals(Integer.valueOf(16), abilities.vitriol().armorDamage());
        assertEquals(1.0, abilities.siphon().healFraction());
        assertEquals(0.15, abilities.thorns().reflectFraction());
        assertEquals(4.0, abilities.combust().explosionPower());
        assertEquals(2.0, abilities.combust().radiusFactor());
        assertEquals(4.0, abilities.combust().baseDamage());
        assertEquals(1.0, abilities.combust().minimumDamage());
        assertEquals(Integer.valueOf(2), abilities.rupture().copyCount());
        assertEquals(8.0, abilities.bequest().radius());
        assertEquals(Integer.valueOf(20), defaults.tickIntervalTicks());
        assertEquals(10.0, defaults.summonRangeBlocks());
    }

    @Test
    void nametagModeDefaultsToHover() {
        assertEquals("hover", ModConfig.Instance.defaults().nametagMode());
        assertEquals(NametagMode.HOVER, ModConfig.Instance.defaults().effectiveNametagMode());
        assertEquals(8, ModConfig.Instance.defaults().configVersion());
    }

    @Test
    void withNametagModeCreatesCopy() {
        ModConfig.Instance original = ModConfig.Instance.defaults();

        ModConfig.Instance toggled = original.withNametagMode(NametagMode.ON);
        assertEquals("on", toggled.nametagMode());
        assertEquals("hover", original.nametagMode());
        assertEquals(original.cinder(), toggled.cinder());
    }

    @Test
    void legacyShowNametagsMigratesToMode() {
        var on = ModConfig.parseOrNull("{\"showNametags\": true, \"configVersion\": 7}")
                .backfillFromDefaults();
        var off = ModConfig.parseOrNull("{\"showNametags\": false, \"configVersion\": 7}")
                .backfillFromDefaults();

        assertEquals("on", on.nametagMode());
        assertEquals("off", off.nametagMode());
        assertEquals(8, on.configVersion());
        assertNull(on.legacyShowNametags());
        String json = ModConfig.toJson(on);
        assertTrue(json.contains("\"nametagMode\": \"on\""), json);
        assertFalse(json.contains("showNametags"), json);
    }

    @Test
    void presentModeWinsOverLegacyShowNametags() {
        var migrated = ModConfig.parseOrNull(
                "{\"showNametags\": false, \"nametagMode\": \"on\"}").backfillFromDefaults();

        assertEquals("on", migrated.nametagMode());
        assertNull(migrated.legacyShowNametags());
    }

    @Test
    void missingModeBackfillsHoverWithoutWarning() {
        var warnings = new java.util.ArrayList<String>();
        var fixed = ModConfig.parseOrNull("{}").backfillFromDefaults()
                .clamped(15, List.of("bane"), warnings);

        assertEquals("hover", fixed.nametagMode());
        assertTrue(warnings.stream().noneMatch(w -> w.contains("nametagMode")), warnings.toString());
    }

    @Test
    void unknownOrMistypedModeResolvesHoverWithWarning() {
        for (String json : List.of("{\"nametagMode\": \"banana\"}",
                "{\"nametagMode\": 123}", "{\"nametagMode\": true}")) {
            var warnings = new java.util.ArrayList<String>();
            var fixed = ModConfig.parseOrNull(json).backfillFromDefaults()
                    .clamped(15, List.of("bane"), warnings);

            assertEquals("hover", fixed.nametagMode(), json);
            assertTrue(warnings.stream().anyMatch(w -> w.contains("nametagMode")), json + warnings);
        }
    }

    @Test
    void nametagModeJsonRoundTrips() {
        var defaults = ModConfig.Instance.defaults();
        assertEquals(defaults, ModConfig.parseOrNull(ModConfig.toJson(defaults)));
    }

    // ========================================
    // worldBlacklist
    // ========================================

    @Test
    void worldBlacklistDefaultsToEmpty() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        assertNotNull(defaults.worldBlacklist());
        assertTrue(defaults.worldBlacklist().isEmpty());
    }

    @Test
    void isWorldBlacklistedMatchesExactEntry() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));
        assertTrue(cfg.isWorldBlacklisted("minecraft:overworld"));
        assertFalse(cfg.isWorldBlacklisted("minecraft:the_nether"));
    }

    @Test
    void isWorldBlacklistedTrimsInput() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));
        assertTrue(cfg.isWorldBlacklisted("  minecraft:overworld  "));
    }

    @Test
    void isWorldBlacklistedHandlesNullAndEmpty() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults();
        assertFalse(cfg.isWorldBlacklisted(null));
        assertFalse(cfg.isWorldBlacklisted("minecraft:overworld"));
    }

    @Test
    void withWorldBlacklistNormalisesEntries() {
        // Arrays.asList allows nulls (List.of throws on null elements).
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(Arrays.asList(
                        "  minecraft:overworld  ",  // trimmed
                        "minecraft:the_nether",
                        "minecraft:overworld",      // duplicate → dropped
                        "",                          // blank → dropped
                        null                         // null → dropped
                ));
        List<String> blacklist = cfg.worldBlacklist();
        assertEquals(2, blacklist.size());
        assertEquals("minecraft:overworld", blacklist.get(0));
        assertEquals("minecraft:the_nether", blacklist.get(1));
    }

    @Test
    void withWorldBlacklistNullReturnsEmptyList() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(null);
        assertNotNull(cfg.worldBlacklist());
        assertTrue(cfg.worldBlacklist().isEmpty());
    }

    @Test
    void withWorldBlacklistPreservesOtherFields() {
        ModConfig.Instance original = ModConfig.Instance.defaults();
        ModConfig.Instance updated = original.withWorldBlacklist(List.of("minecraft:overworld"));
        assertEquals(original.cinder(), updated.cinder());
        assertEquals(original.nametagMode(), updated.nametagMode());
    }

    @Test
    void withWorldBlacklistReturnsImmutableList() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));
        assertThrows(UnsupportedOperationException.class,
                () -> cfg.worldBlacklist().add("minecraft:the_end"));
    }

    // ========================================
    // mobBlacklist
    // ========================================

    @Test
    void mobBlacklistDefaultsToEmpty() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        assertNotNull(defaults.mobBlacklist());
        assertTrue(defaults.mobBlacklist().isEmpty());
    }

    @Test
    void isMobBlacklistedMatchesExactEntry() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("minecraft:spider"));
        assertTrue(cfg.isMobBlacklisted("minecraft:spider"));
        assertFalse(cfg.isMobBlacklisted("minecraft:zombie"));
    }

    @Test
    void isMobBlacklistedTrimsInputHandlesNullAndEmpty() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("minecraft:spider"));
        assertTrue(cfg.isMobBlacklisted("  minecraft:spider  "));
        assertFalse(cfg.isMobBlacklisted(null));
        assertFalse(ModConfig.Instance.defaults().isMobBlacklisted("minecraft:spider"));
    }

    @Test
    void withMobBlacklistNormalisesEntries() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withMobBlacklist(Arrays.asList(
                        "  minecraft:spider  ",
                        "spiders:polymerized_spider",
                        "minecraft:spider",
                        "",
                        null
                ));
        assertEquals(List.of("minecraft:spider", "spiders:polymerized_spider"), cfg.mobBlacklist());
    }

    @Test
    void withMobBlacklistNullReturnsEmptyList() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withMobBlacklist(null);
        assertNotNull(cfg.mobBlacklist());
        assertTrue(cfg.mobBlacklist().isEmpty());
    }

    @Test
    void withMobBlacklistPreservesWorldBlacklist() {
        ModConfig.Instance original = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));
        ModConfig.Instance updated = original.withMobBlacklist(List.of("minecraft:spider"));
        assertEquals(List.of("minecraft:overworld"), updated.worldBlacklist());
        assertEquals(List.of("minecraft:spider"), updated.mobBlacklist());
    }

    // ========================================
    // wildcard entries (namespace:* and *)
    // ========================================

    @Test
    void namespaceWildcardMatchesEveryDimensionUnderIt() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("backrooms:*"));
        assertTrue(cfg.isWorldBlacklisted("backrooms:level_0"));
        assertTrue(cfg.isWorldBlacklisted("backrooms:level_71"));
        assertFalse(cfg.isWorldBlacklisted("minecraft:overworld"));
        assertFalse(cfg.isWorldBlacklisted("backrooms2:level_0"));
    }

    @Test
    void globalWildcardMatchesEverything() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("*"));
        assertTrue(cfg.isWorldBlacklisted("minecraft:overworld"));
        assertTrue(cfg.isWorldBlacklisted("backrooms:level_0"));
    }

    @Test
    void exactEntryStillMatchesAlongsideWildcards() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("backrooms:*", "minecraft:the_nether"));
        assertTrue(cfg.isWorldBlacklisted("minecraft:the_nether"));
        assertTrue(cfg.isWorldBlacklisted("backrooms:anything"));
        assertFalse(cfg.isWorldBlacklisted("minecraft:overworld"));
    }

    @Test
    void mobBlacklistSharesWildcardMatching() {
        ModConfig.Instance cfg = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("spiders:*"));
        assertTrue(cfg.isMobBlacklisted("spiders:polymerized_spider"));
        assertFalse(cfg.isMobBlacklisted("minecraft:spider"));
    }

    @Test
    void blacklistEntryShapes() {
        assertTrue(ModConfig.Instance.isValidBlacklistEntry("minecraft:overworld"));
        assertTrue(ModConfig.Instance.isValidBlacklistEntry("backrooms:*"));
        assertTrue(ModConfig.Instance.isValidBlacklistEntry("*"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("overworld"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("backrooms:level*"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("*:overworld"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("a:b:c"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("backrooms:* junk"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("back rooms:level"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry(""));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry(null));
        // Resource ids are lowercase-only; an uppercase or bad-character entry
        // can never match a real dimension/entity id (matching is
        // case-sensitive), so it must be refused at validation.
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("Minecraft:Overworld"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("minecraft:Overworld"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("minecraft:overworld!"));
        assertFalse(ModConfig.Instance.isValidBlacklistEntry("MINECRAFT:*"));
        assertTrue(ModConfig.Instance.isValidBlacklistEntry("my_mod-1.2:path/with-dash_1"));
    }

    @Test
    void oneGrammarDrivesValidationMatchingAndPrecedence() {
        String exact = " backrooms:level_0 ";
        assertTrue(ModConfig.Instance.isValidBlacklistEntry(exact));

        ModConfig.Instance cfg = ModConfig.parseOrNull("""
                {"worldBlacklist": ["backrooms:*"], "worldChanceMultipliers": {
                  "*": 1.5, "backrooms:*": 2.0, "backrooms:level_0": 3.0
                }}
                """).clamped(1, List.of("bane"), new java.util.ArrayList<>());

        assertTrue(cfg.isWorldBlacklisted(exact));
        assertEquals(3.0, cfg.chanceMultiplier(exact));
        assertEquals(2.0, cfg.chanceMultiplier("backrooms:level_1"));
        assertEquals(1.5, cfg.chanceMultiplier("minecraft:overworld"));
    }

    // ========================================
    // backfillFromDefaults (upgrade path)
    // ========================================

    @Test
    void backfillFromDefaultsUpgradesOldConfig() {
        // Simulate a 2.6.0 config: configVersion=1, no worldBlacklist (null).
        var oldConfig = ModConfig.Instance.defaults().toBuilder().worldBlacklist(null).configVersion(1).build();

        ModConfig.Instance upgraded = oldConfig.backfillFromDefaults();
        assertNotNull(upgraded.worldBlacklist());
        assertTrue(upgraded.worldBlacklist().isEmpty());
        assertNotNull(upgraded.mobBlacklist());
        assertTrue(upgraded.mobBlacklist().isEmpty());
        assertNotNull(upgraded.disabledAbilities());
        assertTrue(upgraded.disabledAbilities().isEmpty());
        assertNotNull(upgraded.worldChanceMultipliers());
        assertTrue(upgraded.worldChanceMultipliers().isEmpty());
        assertEquals(8, upgraded.configVersion());
        // Tier settings preserved; the new void tier is filled from defaults
        assertEquals(ModConfig.Instance.defaults().cinder(), upgraded.cinder());
        assertNotNull(upgraded.voidTier());
    }

    @Test
    void backfillFromDefaultsPreservesCurrentConfig() {
        // A current-version config should pass through unchanged (except null blacklist → empty).
        ModConfig.Instance current = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));

        ModConfig.Instance backfilled = current.backfillFromDefaults();
        assertEquals(List.of("minecraft:overworld"), backfilled.worldBlacklist());
        assertEquals(8, backfilled.configVersion());
    }

    @Test
    void backfillFromDefaultsRestoresMissingScalarFields() {
        // A field absent from the JSON parses as null (boxed numerics), so
        // backfill replaces it with the default instead of letting clamping
        // turn it into the minimum bound. An explicit 0 stays 0 for clamping.
        var missing = ModConfig.Instance.defaults().toBuilder()
                .abilities(null).tickIntervalTicks(null).summonRangeBlocks(null)
                .configVersion(1).build();
        var currentMissing = ModConfig.Instance.defaults().toBuilder()
                .abilities(null).tickIntervalTicks(null).summonRangeBlocks(null)
                .configVersion(7).build();

        for (var candidate : List.of(missing, currentMissing)) {
            var backfilled = candidate.backfillFromDefaults();
            var defaults = ModConfig.Instance.defaults();
            assertEquals(defaults.abilities(), backfilled.abilities());
            assertEquals(defaults.tickIntervalTicks(), backfilled.tickIntervalTicks());
            assertEquals(defaults.summonRangeBlocks(), backfilled.summonRangeBlocks());
        }
    }

    @Test
    void backfillPreservesExplicitZeroSpawnChance() {
        // Explicit 0 is the per-Tier off-switch (ticket 01): backfill must
        // not resurrect the default over it. Missing (null) still defaults.
        var zeroed = new ModConfig.TierConfig(0.0, 2, 2.0, 2.0);
        var candidate = ModConfig.Instance.defaults().toBuilder().shade(zeroed).configVersion(1).build();

        var backfilled = candidate.backfillFromDefaults();

        assertEquals(0.0, backfilled.shade().spawnChance());
        assertEquals(Integer.valueOf(2), backfilled.shade().abilityCount());
    }

    @Test
    void backfillFromDefaultsRestoresMissingTierFields() {
        // Partial TierConfig (hand-trimmed JSON): null fields are missing
        // fields, so they take that tier's defaults, not the clamp bounds.
        var partialShade = new ModConfig.TierConfig(0.3, null, null, null);
        var candidate = ModConfig.Instance.defaults().toBuilder().shade(partialShade).configVersion(1).build();

        var backfilled = candidate.backfillFromDefaults();

        assertEquals(0.3, backfilled.shade().spawnChance(), "present fields are preserved");
        assertEquals(Integer.valueOf(2), backfilled.shade().abilityCount(), "Shade default ability count");
        assertEquals(2.0, backfilled.shade().healthMultiplier(), "Shade default health multiplier");
        assertEquals(2.0, backfilled.shade().xpMultiplier(), "Shade default XP multiplier");
    }

    @Test
    void backfillFromDefaultsFillsNullBlacklistOnCurrentVersion() {
        // Edge case: configVersion is current but worldBlacklist is null
        // (e.g. hand-edited JSON missing the field). Should be filled to empty.
        var cfg = ModConfig.Instance.defaults().toBuilder().worldBlacklist(null).configVersion(4).build();

        ModConfig.Instance backfilled = cfg.backfillFromDefaults();
        assertNotNull(backfilled.worldBlacklist());
        assertTrue(backfilled.worldBlacklist().isEmpty());
        assertNotNull(backfilled.mobBlacklist());
        assertTrue(backfilled.mobBlacklist().isEmpty());
    }
}
