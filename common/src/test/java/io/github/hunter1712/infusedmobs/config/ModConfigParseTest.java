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
    void stringInDoubleFieldFallsBackToNullInsteadOfThrowing() {
        // A hand-edited config with text in a numeric field must not crash
        // startup: the boxed field reads as null (missing) so backfill
        // substitutes the default, and untouched fields keep their values.
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"cinder\":{\"spawnChance\":\"high\"},"
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertNotNull(parsed);
        assertNull(parsed.cinder().spawnChance());
        assertEquals(Integer.valueOf(42), parsed.abilities().bane().durationTicks());
    }

    @Test
    void stringInIntFieldFallsBackToNullInsteadOfThrowing() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"abilities\":{\"bane\":{\"durationTicks\":\"sixty\"},"
                        + "\"ward\":{\"durationTicks\":7}}}");

        assertNotNull(parsed);
        assertNull(parsed.abilities().bane().durationTicks());
        assertEquals(Integer.valueOf(7), parsed.abilities().ward().durationTicks());
    }

    @Test
    void nonObjectChanceMultipliersParseAsMissingInsteadOfDiscardingTheFile() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"worldChanceMultipliers\":[],"
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertNotNull(parsed);
        assertNull(parsed.worldChanceMultipliers());
        assertEquals(Integer.valueOf(42), parsed.abilities().bane().durationTicks());
    }

    @Test
    void stringInCombustFieldFallsBackToNullInsteadOfThrowing() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"abilities\":{\"combust\":{\"explosionPower\":\"boom\",\"baseDamage\":2.0}}}");

        assertNotNull(parsed);
        assertNull(parsed.abilities().combust().explosionPower());
        assertEquals(2.0, parsed.abilities().combust().baseDamage());
    }
}
