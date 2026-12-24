package io.github.hunter1712.infusedmobs.tier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure codec round-trip tests for {@link Rolled}.
 * <p>
 * These verify that every rolled state survives a JSON encode/decode
 * cycle exactly — tier, ability ids, and the split-copy marker that
 * prevents re-rolling.
 */
class TierSavedDataTest {

    private static <T> T roundTrip(Codec<T> codec, T original) {
        var encoded = codec.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        return codec.decode(JsonOps.INSTANCE, encoded).getOrThrow().getFirst();
    }

    @Test
    void tieredRoundTripsWithTierAndAbilities() {
        var original = new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture"));
        assertEquals(original, roundTrip(TierSavedData.ROLLED_CODEC, original));
    }

    @Test
    void tieredRoundTripsWithEmptyAbilities() {
        var original = new Rolled.Tiered(MobTier.CINDER, List.of());
        assertEquals(original, roundTrip(TierSavedData.ROLLED_CODEC, original));
    }

    @Test
    void splitRoundTripsWithParentTierAndAbilities() {
        var original = new Rolled.Split(MobTier.DOOM, List.of("siphon"));
        assertEquals(original, roundTrip(TierSavedData.ROLLED_CODEC, original));
    }

    @Test
    void nothingRoundTrips() {
        var original = new Rolled.Nothing();
        assertEquals(original, roundTrip(TierSavedData.ROLLED_CODEC, original));
    }

    @Test
    void splitEncodesParentTier() {
        var encoded = TierSavedData.ROLLED_CODEC
                .encodeStart(JsonOps.INSTANCE, new Rolled.Split(MobTier.SHADE, List.of("ward")))
                .getOrThrow();
        assertEquals("split", encoded.getAsJsonObject().get("kind").getAsString());
        assertEquals("SHADE", encoded.getAsJsonObject().get("tier").getAsString());
    }

    @Test
    void tieredEncodesKindTierAndAbilityIds() {
        var encoded = TierSavedData.ROLLED_CODEC
                .encodeStart(JsonOps.INSTANCE, new Rolled.Tiered(MobTier.SHADE, List.of("hex")))
                .getOrThrow().getAsJsonObject();
        assertEquals("tiered", encoded.get("kind").getAsString());
        assertEquals("SHADE", encoded.get("tier").getAsString());
        assertEquals(1, encoded.getAsJsonArray("abilityIds").size());
        assertEquals("hex", encoded.getAsJsonArray("abilityIds").get(0).getAsString());
    }

    @Test
    void nothingEncodesOnlyLongStandingForm() {
        // Save-shape lock: Nothing writes no tier and no abilities — kind is
        // the long-standing "nothing" default (omitted when equal to default),
        // so downgrades never see unexpected data.
        var encoded = TierSavedData.ROLLED_CODEC
                .encodeStart(JsonOps.INSTANCE, new Rolled.Nothing())
                .getOrThrow().getAsJsonObject();
        if (encoded.has("kind")) {
            assertEquals("nothing", encoded.get("kind").getAsString());
        }
        assertTrue(!encoded.has("tier"),
                "nothing rolls must not carry a tier field");
        if (encoded.has("abilityIds")) {
            assertEquals(0, encoded.getAsJsonArray("abilityIds").size(),
                    "nothing rolls must not carry abilities");
        }
    }

    @Test
    void setRolledAndGetRolledRoundTripInMemory() {
        TierSavedData store = new TierSavedData();
        var rolled = new Rolled.Tiered(MobTier.SHADE, List.of("hex", "thorns"));

        store.setRolled(java.util.UUID.randomUUID(), rolled);
        // A second UUID to prove per-UUID storage
        java.util.UUID other = java.util.UUID.randomUUID();
        var split = new Rolled.Split(List.of("ward"));
        store.setRolled(other, split);

        assertEquals(split, store.getRolled(other));
    }

    // ========================================
    // #8: corrupted-save tolerance — codec must match NBT fallback to Nothing
    // ========================================

    private static Rolled decodeRolled(JsonObject json) {
        return TierSavedData.ROLLED_CODEC.decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
    }

    @Test
    void unknownKindDecodesToNothing() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", "bogus");
        json.add("abilityIds", new JsonArray());
        assertTrue(decodeRolled(json) instanceof Rolled.Nothing,
                "unknown kind must degrade to Nothing, not fail");
    }

    @Test
    void missingKindDecodesToNothing() {
        JsonObject json = new JsonObject();
        json.add("abilityIds", new JsonArray());
        assertTrue(decodeRolled(json) instanceof Rolled.Nothing,
                "missing kind must degrade to Nothing, matching NBT shim");
    }

    @Test
    void unknownTierFallsBackToNothing() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", "tiered");
        json.addProperty("tier", "ULTRA");
        JsonArray ids = new JsonArray();
        ids.add("bane");
        json.add("abilityIds", ids);
        assertTrue(decodeRolled(json) instanceof Rolled.Nothing,
                "corrupted tier name must fall back to Nothing, matching NBT shim");
    }

    @Test
    void missingTierInTieredFallsBackToNothing() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", "tiered");
        json.add("abilityIds", new JsonArray());
        assertTrue(decodeRolled(json) instanceof Rolled.Nothing,
                "tiered without tier must fall back to Nothing");
    }

    @Test
    void missingAbilityIdsDefaultsToEmpty() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", "split");
        var decoded = decodeRolled(json);
        assertEquals(new Rolled.Split(List.of()), decoded);
    }

    @Test
    void legacySplitWithoutTierDecodesAsCinder() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", "split");
        json.addProperty("tier", "SHADE");
        JsonArray ids = new JsonArray();
        ids.add("ward");
        json.add("abilityIds", ids);
        assertEquals(new Rolled.Split(MobTier.SHADE, List.of("ward")), decodeRolled(json));

        JsonObject legacy = new JsonObject();
        legacy.addProperty("kind", "split");
        legacy.add("abilityIds", ids);
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("ward")), decodeRolled(legacy));
    }

    // ========================================
    // #8: store-level round-trip — tiered, split-copy, empty via outer CODEC
    // ========================================

    @Test
    void storeRoundTripsTieredSplitAndEmpty() {
        java.util.UUID tieredId = java.util.UUID.randomUUID();
        java.util.UUID splitId = java.util.UUID.randomUUID();
        java.util.UUID emptyId = java.util.UUID.randomUUID();

        TierSavedData store = new TierSavedData();
        var tiered = new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture"));
        var split = new Rolled.Split(List.of("siphon"));
        var empty = new Rolled.Nothing();
        store.setRolled(tieredId, tiered);
        store.setRolled(splitId, split);
        store.setRolled(emptyId, empty);

        TierSavedData reloaded = roundTrip(TierSavedData.CODEC, store);

        assertEquals(tiered, reloaded.getRolled(tieredId));
        assertEquals(split, reloaded.getRolled(splitId));
        assertTrue(reloaded.getRolled(emptyId) instanceof Rolled.Nothing);
    }

    @Test
    void storeMissingRollsDecodesToEmpty() {
        // Fresh/corrupted save without rolls field must load as empty, matching NBT shims
        JsonObject json = new JsonObject();
        TierSavedData decoded = TierSavedData.CODEC.decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
        assertTrue(decoded.getRolled(java.util.UUID.randomUUID()) == null,
                "missing rolls must decode to empty store");
    }

    // ========================================
    // Per-entry leniency: one corrupt entry loses only itself
    // ========================================

    private static JsonObject rollJson(String kind, String tier, String... abilityIds) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", kind);
        if (tier != null) {
            json.addProperty("tier", tier);
        }
        JsonArray ids = new JsonArray();
        for (String id : abilityIds) {
            ids.add(id);
        }
        json.add("abilityIds", ids);
        return json;
    }

    private static TierSavedData decodeStore(JsonObject rolls) {
        JsonObject json = new JsonObject();
        json.add("rolls", rolls);
        return TierSavedData.CODEC.decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
    }

    @Test
    void badUuidKeyLosesOnlyItsEntry() {
        java.util.UUID goodId = java.util.UUID.randomUUID();
        JsonObject rolls = new JsonObject();
        rolls.add("not-a-uuid", rollJson("tiered", "DOOM", "bane"));
        rolls.add(goodId.toString(), rollJson("tiered", "SHADE", "hex"));

        TierSavedData decoded = decodeStore(rolls);

        assertEquals(new Rolled.Tiered(MobTier.SHADE, List.of("hex")), decoded.getRolled(goodId));
    }

    @Test
    void numericAbilityIdLosesOnlyItsEntry() {
        java.util.UUID badId = java.util.UUID.randomUUID();
        java.util.UUID goodId = java.util.UUID.randomUUID();
        JsonObject badEntry = rollJson("tiered", "DOOM");
        badEntry.getAsJsonArray("abilityIds").add(42);
        JsonObject rolls = new JsonObject();
        rolls.add(badId.toString(), badEntry);
        rolls.add(goodId.toString(), rollJson("split", "CINDER", "ward"));

        TierSavedData decoded = decodeStore(rolls);

        assertEquals(null, decoded.getRolled(badId));
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("ward")), decoded.getRolled(goodId));
    }

    @Test
    void nonStringKindLosesOnlyItsEntry() {
        java.util.UUID badId = java.util.UUID.randomUUID();
        java.util.UUID goodId = java.util.UUID.randomUUID();
        JsonObject badEntry = rollJson("tiered", "DOOM", "bane");
        badEntry.addProperty("kind", 42);
        JsonObject rolls = new JsonObject();
        rolls.add(badId.toString(), badEntry);
        rolls.add(goodId.toString(), rollJson("tiered", "SHADE", "hex"));

        TierSavedData decoded = decodeStore(rolls);

        assertEquals(null, decoded.getRolled(badId));
        assertEquals(new Rolled.Tiered(MobTier.SHADE, List.of("hex")), decoded.getRolled(goodId));
    }

    @Test
    void nonStringTierLosesOnlyItsEntry() {
        java.util.UUID badId = java.util.UUID.randomUUID();
        java.util.UUID goodId = java.util.UUID.randomUUID();
        JsonObject badEntry = rollJson("tiered", "DOOM", "bane");
        badEntry.addProperty("tier", 42);
        JsonObject rolls = new JsonObject();
        rolls.add(badId.toString(), badEntry);
        rolls.add(goodId.toString(), rollJson("tiered", "SHADE", "hex"));

        TierSavedData decoded = decodeStore(rolls);

        assertEquals(null, decoded.getRolled(badId));
        assertEquals(new Rolled.Tiered(MobTier.SHADE, List.of("hex")), decoded.getRolled(goodId));
    }

    @Test
    void splitCopyKeepsParentTierButNeverBecomesTieredAfterReload() {
        java.util.UUID id = java.util.UUID.randomUUID();
        TierSavedData store = new TierSavedData();
        store.setRolled(id, new Rolled.Split(MobTier.VOID, List.of("combust")));

        TierSavedData reloaded = roundTrip(TierSavedData.CODEC, store);

        var rolled = reloaded.getRolled(id);
        assertEquals(new Rolled.Split(MobTier.VOID, List.of("combust")), rolled);
        assertTrue(rolled instanceof Rolled.Split,
                "split copy must reload as Split, never Tiered");
        assertTrue(!(rolled instanceof Rolled.Tiered),
                "split copy must never gain a tiered kind on reload");
    }
}
