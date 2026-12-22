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
    void wrongTypedSectionSalvagesRestOfFileWithFieldNull() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"cinder\":42,"
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertNotNull(parsed);
        assertNull(parsed.cinder());
        assertEquals(Integer.valueOf(42), parsed.abilities().bane().durationTicks());
    }

    @Test
    void wrongTypedAbilitiesSectionSalvagesRestOfFileWithFieldNull() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"abilities\":\"oops\","
                        + "\"cinder\":{\"spawnChance\":0.5}}");

        assertNotNull(parsed);
        assertNull(parsed.abilities());
        assertEquals(0.5, parsed.cinder().spawnChance());
    }

    @Test
    void wrongTypedAbilitySubsectionSalvagesRestOfFileWithFieldNull() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"abilities\":{\"bane\":42,"
                        + "\"ward\":{\"durationTicks\":7}}}");

        assertNotNull(parsed);
        assertNull(parsed.abilities().bane());
        assertEquals(Integer.valueOf(7), parsed.abilities().ward().durationTicks());
    }

    @Test
    void wrongTypedListSalvagesRestOfFileWithFieldNull() {
        ModConfig.Instance parsed = ModConfig.parseOrNull(
                "{\"worldBlacklist\":\"minecraft:overworld\","
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertNotNull(parsed);
        assertNull(parsed.worldBlacklist());
        assertEquals(Integer.valueOf(42), parsed.abilities().bane().durationTicks());

        ModConfig.Instance parsedObjectList = ModConfig.parseOrNull(
                "{\"mobBlacklist\":{\"id\":\"minecraft:spider\"},"
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertNotNull(parsedObjectList);
        assertNull(parsedObjectList.mobBlacklist());
        assertEquals(Integer.valueOf(42), parsedObjectList.abilities().bane().durationTicks());
    }

    @Test
    void nonObjectRootsParseToNull() {
        assertNull(ModConfig.parseOrNull("[]"));
        assertNull(ModConfig.parseOrNull("42"));
        assertNull(ModConfig.parseOrNull("\"text\""));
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
