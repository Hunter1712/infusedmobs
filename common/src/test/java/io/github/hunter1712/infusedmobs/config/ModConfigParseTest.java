package io.github.hunter1712.infusedmobs.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Disk-free tests for the corrupt-file path behind {@link ModConfig#load}.
 * <p>
 * Pins {@code parseOrNull} (raw Gson parse, no clamping or backfill) without
 * a {@code FabricLoader} or disk harness.
 */
class ModConfigParseTest {

    @Test
    void defaultsRoundTripThroughJson() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();

        ModConfig.Instance parsed = ModConfig.parseOrNull(ModConfig.toJson(defaults));

        assertEquals(defaults, parsed);
    }

    @Test
    void malformedJsonParsesToNull() {
        assertNull(ModConfig.parseOrNull("{ not json"));
    }

    @Test
    void nullInputParsesToNull() {
        assertNull(ModConfig.parseOrNull(null));
    }

    @Test
    void nullLiteralParsesToNull() {
        assertNull(ModConfig.parseOrNull("null"));
    }

    @Test
    void stringInDoubleFieldFallsBackToZeroInsteadOfThrowing() {
        // A hand-edited config with text in a numeric field must not crash
        // startup: the field reads as 0 (missing) so backfill substitutes
        // the default, and untouched fields keep their values.
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"cinder\":{\"spawnChance\":\"high\"},\"hurtEffectDuration\":42}");

        assertNotNull(parsed);
        assertEquals(0.0, parsed.cinder().spawnChance());
        assertEquals(42, parsed.hurtEffectDuration());
    }

    @Test
    void stringInIntFieldFallsBackToZeroInsteadOfThrowing() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"hurtEffectDuration\":\"sixty\",\"acidArmorDamage\":7}");

        assertNotNull(parsed);
        assertEquals(0, parsed.hurtEffectDuration());
        assertEquals(7, parsed.acidArmorDamage());
    }

    @Test
    void stringInFloatFieldFallsBackToZeroInsteadOfThrowing() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"combustExplosionPower\":\"boom\"}");

        assertNotNull(parsed);
        assertEquals(0.0f, parsed.combustExplosionPower());
    }
}
