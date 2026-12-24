package io.github.hunter1712.infusedmobs.config;

import io.github.hunter1712.infusedmobs.tier.MobTier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins per-field config clamping: out-of-range values clamp to the nearest
 * bound with one warning naming the field and old/new values, valid values
 * pass through untouched, and clamping is idempotent so disk converges.
 */
class ModConfigClampTest {

    private static final List<String> KNOWN = List.of("bane", "chill", "ward", "rupture", "bequest");
    private static final int POOL = KNOWN.size();

    private static List<String> clampWarnings(ModConfig.Instance instance) {
        List<String> warnings = new ArrayList<>();
        instance.clamped(POOL, KNOWN, warnings);
        return warnings;
    }

    private static ModConfig.Instance clamped(ModConfig.Instance instance) {
        return instance.clamped(POOL, KNOWN, new ArrayList<>());
    }

    @Test
    void spawnChanceAboveOneClampsDown() {
        var bad = new ModConfig.TierConfig(1.5, 1, 1.5, 1.5);
        var instance = ModConfig.Instance.defaults().toBuilder().cinder(bad).build();

        assertEquals(1.0, clamped(instance).cinder().spawnChance());
        List<String> warnings = clampWarnings(instance);
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).contains("cinder.spawnChance"));
        assertTrue(warnings.get(0).contains("1.5"));
        assertTrue(warnings.get(1).contains("tiers sum to"));
        assertTrue(warnings.get(1).contains("renormalised"),
                "warning must describe what the roller actually does with an over-budget sum");
    }

    @Test
    void spawnChanceZeroStaysZeroAndNegativeClampsToZero() {
        // Explicit 0 is a literal 0% (the per-Tier off-switch), not "missing":
        // missing fields arrive as null and take the default instead.
        var zero = new ModConfig.TierConfig(0.0, 1, 1.5, 1.5);
        var negative = new ModConfig.TierConfig(-0.5, 1, 1.5, 1.5);

        assertEquals(0.0, clamped(ModConfig.Instance.defaults().toBuilder().cinder(zero).build()).cinder().spawnChance());
        assertTrue(clampWarnings(ModConfig.Instance.defaults().toBuilder().cinder(zero).build()).isEmpty());
        assertEquals(0.0, clamped(ModConfig.Instance.defaults().toBuilder().cinder(negative).build()).cinder().spawnChance());
        assertEquals(1, clampWarnings(ModConfig.Instance.defaults().toBuilder().cinder(negative).build()).size());
    }

    @Test
    void missingTierFieldRestoresItsDefault() {
        var partial = new ModConfig.TierConfig(null, 1, 1.5, 1.5);

        assertEquals(MobTier.CINDER.spawnChance(),
                clamped(ModConfig.Instance.defaults().toBuilder().cinder(partial).build()).cinder().spawnChance());
    }

    @Test
    void abilityCountClampsToOneAndPoolSize() {
        var none = new ModConfig.TierConfig(0.4, 0, 1.5, 1.5);
        var huge = new ModConfig.TierConfig(0.4, 99, 1.5, 1.5);

        assertEquals(Integer.valueOf(1), clamped(ModConfig.Instance.defaults().toBuilder().cinder(none).build()).cinder().abilityCount());
        assertEquals(Integer.valueOf(POOL), clamped(ModConfig.Instance.defaults().toBuilder().cinder(huge).build()).cinder().abilityCount());
    }

    @Test
    void amplifiersClampToZeroAndFivePerAbility() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .bane(new ModConfig.StatusAbilityConfig(60, -1))
                .ward(new ModConfig.StatusAbilityConfig(60, 9))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(Integer.valueOf(0), fixed.abilities().bane().amplifier());
        assertEquals(Integer.valueOf(5), fixed.abilities().ward().amplifier());
        assertEquals(2, clampWarnings(instance).size());
    }

    @Test
    void explosionPowerClampsToHalfAndTen() {
        assertEquals(0.5, clamped(ModConfig.Instance.defaults().toBuilder()
                .combust(new ModConfig.CombustConfig(0.1, 2.0, 4.0, 1.0)).build())
                .abilities().combust().explosionPower());
        assertEquals(10.0, clamped(ModConfig.Instance.defaults().toBuilder()
                .combust(new ModConfig.CombustConfig(99.0, 2.0, 4.0, 1.0)).build())
                .abilities().combust().explosionPower());
    }

    @Test
    void combustMinimumDamageClampsToBaseDamage() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .combust(new ModConfig.CombustConfig(4.0, 2.0, 2.0, 5.0))
                .build();

        assertEquals(2.0, clamped(instance).abilities().combust().minimumDamage());
        assertEquals(2.0, clamped(instance).abilities().combust().baseDamage());
        List<String> warnings = clampWarnings(instance);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("minimumDamage"));
    }

    @Test
    void fractionsClampToZeroAndOneAndNaNRestoresDefault() {
        var outOfRange = ModConfig.Instance.defaults().toBuilder()
                .thorns(new ModConfig.ThornsConfig(1.5))
                .siphon(new ModConfig.SiphonConfig(-0.5))
                .build();
        ModConfig.Instance fixed = clamped(outOfRange);
        assertEquals(1.0, fixed.abilities().thorns().reflectFraction());
        assertEquals(0.0, fixed.abilities().siphon().healFraction());

        var nan = ModConfig.Instance.defaults().toBuilder()
                .siphon(new ModConfig.SiphonConfig(Double.NaN))
                .combust(new ModConfig.CombustConfig(Double.NaN, 2.0, 4.0, 1.0))
                .build();
        ModConfig.Instance nanFixed = clamped(nan);
        assertEquals(1.0, nanFixed.abilities().siphon().healFraction());
        assertEquals(4.0, nanFixed.abilities().combust().explosionPower());
    }

    @Test
    void missingAbilityFieldsRestoreDefaults() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .bane(new ModConfig.StatusAbilityConfig(null, null))
                .tickIntervalTicks(null)
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(Integer.valueOf(60), fixed.abilities().bane().durationTicks());
        assertEquals(Integer.valueOf(0), fixed.abilities().bane().amplifier());
        assertEquals(Integer.valueOf(20), fixed.tickIntervalTicks());
    }

    @Test
    void countsAndDistancesClampToTheirRails() {
        var low = ModConfig.Instance.defaults().toBuilder()
                .rupture(new ModConfig.RuptureConfig(0))
                .bequest(new ModConfig.BequestConfig(0.0))
                .tickIntervalTicks(0)
                .summonRangeBlocks(0.0)
                .build();
        ModConfig.Instance lowFixed = clamped(low);
        assertEquals(Integer.valueOf(1), lowFixed.abilities().rupture().copyCount());
        assertEquals(1.0, lowFixed.abilities().bequest().radius());
        assertEquals(Integer.valueOf(1), lowFixed.tickIntervalTicks());
        assertEquals(1.0, lowFixed.summonRangeBlocks());

        var high = ModConfig.Instance.defaults().toBuilder()
                .rupture(new ModConfig.RuptureConfig(99))
                .bequest(new ModConfig.BequestConfig(999.0))
                .tickIntervalTicks(999_999)
                .summonRangeBlocks(999.0)
                .build();
        ModConfig.Instance highFixed = clamped(high);
        assertEquals(Integer.valueOf(16), highFixed.abilities().rupture().copyCount());
        assertEquals(100.0, highFixed.abilities().bequest().radius());
        assertEquals(Integer.valueOf(1200), highFixed.tickIntervalTicks());
        assertEquals(100.0, highFixed.summonRangeBlocks());
    }

    @Test
    void multipliersBelowOneClampUp() {
        var bad = new ModConfig.TierConfig(0.4, 1, 0.5, 0.5);
        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder().cinder(bad).build());

        assertEquals(1.0, fixed.cinder().healthMultiplier());
        assertEquals(1.0, fixed.cinder().xpMultiplier());
    }

    @Test
    void nonFiniteAndHugeMultipliersClampToBounds() {
        var infinite = new ModConfig.TierConfig(
                0.4, 1, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
        ModConfig.Instance fixed = clamped(ModConfig.Instance.defaults().toBuilder().cinder(infinite).build());
        assertEquals(1000.0, fixed.cinder().healthMultiplier());
        assertEquals(1.0, fixed.cinder().xpMultiplier());

        var huge = new ModConfig.TierConfig(0.4, 1, 1.0e12, 1.0e12);
        ModConfig.Instance hugeFixed = clamped(ModConfig.Instance.defaults().toBuilder().cinder(huge).build());
        assertEquals(1000.0, hugeFixed.cinder().healthMultiplier());
        assertEquals(1000.0, hugeFixed.cinder().xpMultiplier());
    }

    @Test
    void durationsAndDamageClampToCeilings() {
        // One extra zero must not turn a 3-second effect into an hour-long
        // one: durations cap at 72,000 ticks (1h), fire at 3,600s, armor
        // damage at 10,000 — far above sane tuning, below "permanent".
        var instance = ModConfig.Instance.defaults().toBuilder()
                .bane(new ModConfig.StatusAbilityConfig(Integer.MAX_VALUE, 0))
                .ward(new ModConfig.StatusAbilityConfig(999_999, 0))
                .hellfire(new ModConfig.HellfireConfig(999_999))
                .vitriol(new ModConfig.VitriolConfig(Integer.MAX_VALUE))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(Integer.valueOf(72_000), fixed.abilities().bane().durationTicks());
        assertEquals(Integer.valueOf(72_000), fixed.abilities().ward().durationTicks());
        assertEquals(Integer.valueOf(3_600), fixed.abilities().hellfire().fireSeconds());
        assertEquals(Integer.valueOf(10_000), fixed.abilities().vitriol().armorDamage());
        assertEquals(4, clampWarnings(instance).size());
    }

    @Test
    void missingTierRestoresDefaults() {
        var instance = ModConfig.Instance.defaults().toBuilder().cinder(null).build();

        var expected = new ModConfig.TierConfig(
                MobTier.CINDER.spawnChance(), MobTier.CINDER.abilityCount(),
                MobTier.CINDER.healthMultiplier(), MobTier.CINDER.xpMultiplier());
        assertEquals(expected, clamped(instance).cinder());
        assertEquals(1, clampWarnings(instance).size());
    }

    @Test
    void malformedBlacklistIdsAreDropped() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .worldBlacklist(List.of("minecraft:overworld", "overworld"))
                .mobBlacklist(List.of("minecraft:spider", "spider"))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("minecraft:overworld"), fixed.worldBlacklist());
        assertEquals(List.of("minecraft:spider"), fixed.mobBlacklist());
        List<String> warnings = clampWarnings(instance);
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).contains("worldBlacklist"));
        assertTrue(warnings.get(1).contains("mobBlacklist"));
    }

    @Test
    void wildcardBlacklistIdsSurviveClamping() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .worldBlacklist(List.of("minecraft:overworld", "backrooms:*", "*"))
                .mobBlacklist(List.of("minecraft:spider", "spiders:*"))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("minecraft:overworld", "backrooms:*", "*"), fixed.worldBlacklist());
        assertEquals(List.of("minecraft:spider", "spiders:*"), fixed.mobBlacklist());
        assertTrue(clampWarnings(instance).isEmpty());
    }

    @Test
    void partialWildcardsAreDropped() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .worldBlacklist(List.of("backrooms:*", "backrooms:level*", "*:overworld", "a:b:c", "backrooms:* junk"))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("backrooms:*"), fixed.worldBlacklist());
        assertEquals(1, clampWarnings(instance).size());
    }

    @Test
    void uppercaseAndBadCharEntriesAreDroppedWithWarnings() {
        var instance = ModConfig.Instance.defaults().toBuilder()
                .worldBlacklist(List.of("Minecraft:Overworld", "minecraft:the_end"))
                .mobBlacklist(List.of("minecraft:spider!", "minecraft:spider"))
                .worldChanceMultipliers(java.util.Map.of("Minecraft:Overworld", 2.0, "minecraft:the_nether", 1.5))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("minecraft:the_end"), fixed.worldBlacklist());
        assertEquals(List.of("minecraft:spider"), fixed.mobBlacklist());
        assertEquals(java.util.Map.of("minecraft:the_nether", 1.5), fixed.worldChanceMultipliers());
        assertEquals(3, clampWarnings(instance).size());
    }

    @Test
    void validValuesPassThroughUntouched() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();

        assertEquals(defaults, clamped(defaults));
        assertTrue(clampWarnings(defaults).isEmpty());
    }

    @Test
    void clampingIsIdempotent() {
        var bad = new ModConfig.TierConfig(0.5, 99, 0.5, 0.5);
        var instance = ModConfig.Instance.defaults().toBuilder()
                .cinder(bad)
                .bane(new ModConfig.StatusAbilityConfig(60, -2))
                .combust(new ModConfig.CombustConfig(50.0, 2.0, 4.0, 1.0))
                .worldBlacklist(List.of("bogus")).build();

        ModConfig.Instance once = clamped(instance);
        List<String> secondWarnings = new ArrayList<>();

        assertEquals(once, once.clamped(POOL, KNOWN, secondWarnings));
        assertTrue(secondWarnings.isEmpty(), "re-clamping must warn nothing so disk converges");
    }
}
