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
        var instance = InstanceBuilder.valid().cinder(bad).build();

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
    void spawnChanceAtOrBelowZeroFallsBackToDefault() {
        // The (0, 1] bound is open at zero — no nearest valid value exists,
        // so non-positive chances restore the Tier default.
        var zero = new ModConfig.TierConfig(0.0, 1, 1.5, 1.5);
        var negative = new ModConfig.TierConfig(-0.5, 1, 1.5, 1.5);

        assertEquals(MobTier.CINDER.spawnChance(),
                clamped(InstanceBuilder.valid().cinder(zero).build()).cinder().spawnChance());
        assertEquals(MobTier.CINDER.spawnChance(),
                clamped(InstanceBuilder.valid().cinder(negative).build()).cinder().spawnChance());
        assertEquals(1, clampWarnings(InstanceBuilder.valid().cinder(zero).build()).size());
    }

    @Test
    void abilityCountClampsToOneAndPoolSize() {
        var none = new ModConfig.TierConfig(0.4, 0, 1.5, 1.5);
        var huge = new ModConfig.TierConfig(0.4, 99, 1.5, 1.5);

        assertEquals(1, clamped(InstanceBuilder.valid().cinder(none).build()).cinder().abilityCount());
        assertEquals(POOL, clamped(InstanceBuilder.valid().cinder(huge).build()).cinder().abilityCount());
    }

    @Test
    void amplifiersClampToZeroAndFive() {
        var instance = InstanceBuilder.valid().hurtAmplifier(-1).tickAmplifier(9).build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(0, fixed.hurtEffectAmplifier());
        assertEquals(5, fixed.tickEffectAmplifier());
        assertEquals(2, clampWarnings(instance).size());
    }

    @Test
    void explosionPowerClampsToHalfAndTen() {
        assertEquals(0.5f, clamped(InstanceBuilder.valid().explosion(0.1f).build()).combustExplosionPower());
        assertEquals(10.0f, clamped(InstanceBuilder.valid().explosion(99.0f).build()).combustExplosionPower());
    }

    @Test
    void multipliersBelowOneClampUp() {
        var bad = new ModConfig.TierConfig(0.4, 1, 0.5, 0.5);
        ModConfig.Instance fixed = clamped(InstanceBuilder.valid().cinder(bad).build());

        assertEquals(1.0, fixed.cinder().healthMultiplier());
        assertEquals(1.0, fixed.cinder().xpMultiplier());
    }

    @Test
    void nonFiniteAndHugeMultipliersClampToBounds() {
        var infinite = new ModConfig.TierConfig(
                0.4, 1, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
        ModConfig.Instance fixed = clamped(InstanceBuilder.valid().cinder(infinite).build());
        assertEquals(1000.0, fixed.cinder().healthMultiplier());
        assertEquals(1.0, fixed.cinder().xpMultiplier());

        var huge = new ModConfig.TierConfig(0.4, 1, 1.0e12, 1.0e12);
        ModConfig.Instance hugeFixed = clamped(InstanceBuilder.valid().cinder(huge).build());
        assertEquals(1000.0, hugeFixed.cinder().healthMultiplier());
        assertEquals(1000.0, hugeFixed.cinder().xpMultiplier());
    }

    @Test
    void durationsAndDamageClampToCeilings() {
        // One extra zero must not turn a 3-second effect into an hour-long
        // one: durations cap at 72,000 ticks (1h), fire at 3,600s, armor
        // damage at 10,000 — far above sane tuning, below "permanent".
        var instance = InstanceBuilder.valid()
                .hurtDuration(Integer.MAX_VALUE).tickDuration(999_999)
                .infernoSeconds(999_999).acidDamage(Integer.MAX_VALUE)
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(72_000, fixed.hurtEffectDuration());
        assertEquals(72_000, fixed.tickEffectDuration());
        assertEquals(3_600, fixed.infernoFireSeconds());
        assertEquals(10_000, fixed.acidArmorDamage());
        assertEquals(4, clampWarnings(instance).size());
    }

    @Test
    void missingTierRestoresDefaults() {
        var instance = InstanceBuilder.valid().cinder(null).build();

        var expected = new ModConfig.TierConfig(
                MobTier.CINDER.spawnChance(), MobTier.CINDER.abilityCount(),
                MobTier.CINDER.healthMultiplier(), MobTier.CINDER.xpMultiplier());
        assertEquals(expected, clamped(instance).cinder());
        assertEquals(1, clampWarnings(instance).size());
    }

    @Test
    void malformedBlacklistIdsAreDropped() {
        var instance = InstanceBuilder.valid()
                .blacklist(List.of("minecraft:overworld", "overworld"))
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
        var instance = InstanceBuilder.valid()
                .blacklist(List.of("minecraft:overworld", "backrooms:*", "*"))
                .mobBlacklist(List.of("minecraft:spider", "spiders:*"))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("minecraft:overworld", "backrooms:*", "*"), fixed.worldBlacklist());
        assertEquals(List.of("minecraft:spider", "spiders:*"), fixed.mobBlacklist());
        assertTrue(clampWarnings(instance).isEmpty());
    }

    @Test
    void partialWildcardsAreDropped() {
        var instance = InstanceBuilder.valid()
                .blacklist(List.of("backrooms:*", "backrooms:level*", "*:overworld", "a:b:c", "backrooms:* junk"))
                .build();

        ModConfig.Instance fixed = clamped(instance);
        assertEquals(List.of("backrooms:*"), fixed.worldBlacklist());
        assertEquals(1, clampWarnings(instance).size());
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
        var instance = InstanceBuilder.valid()
                .cinder(bad).hurtAmplifier(-2).explosion(50.0f)
                .blacklist(List.of("bogus")).build();

        ModConfig.Instance once = clamped(instance);
        List<String> secondWarnings = new ArrayList<>();

        assertEquals(once, once.clamped(POOL, KNOWN, secondWarnings));
        assertTrue(secondWarnings.isEmpty(), "re-clamping must warn nothing so disk converges");
    }
}
