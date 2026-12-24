package io.github.hunter1712.infusedmobs.tier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour tests for the shared {@link Rolled} persistence model.
 * <p>
 * Every version adapter (codec on 26.x, NBT on 1.21.x) encodes to and
 * decodes from the same ({@code kind}, {@code tier}, {@code abilityIds})
 * shape through these helpers, so the lenient rules (unknown kind, unknown
 * tier, missing fields all degrade to {@link Rolled.Nothing} instead of
 * failing world load) are verified once, here, rather than per shim.
 */
class RolledTest {

    // ========================================
    // decode — valid payloads
    // ========================================

    @Test
    void tieredDecodesWithTierAndAbilities() {
        var decoded = Rolled.decode("tiered", "DOOM", List.of("bane", "rupture"));
        assertEquals(new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture")), decoded);
    }

    @Test
    void splitDecodesWithParentTierAndAbilities() {
        var decoded = Rolled.decode("split", "DOOM", List.of("siphon"));
        assertEquals(new Rolled.Split(MobTier.DOOM, List.of("siphon")), decoded);
    }

    @Test
    void splitWithMissingTierDefaultsToCinder() {
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("siphon")),
                Rolled.decode("split", null, List.of("siphon")));
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("siphon")),
                Rolled.decode("split", "", List.of("siphon")));
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("siphon")),
                Rolled.decode("split", "ULTRA", List.of("siphon")));
    }

    @Test
    void splitWithMissingAbilityIdsDefaultsToEmpty() {
        assertEquals(new Rolled.Split(List.of()), Rolled.decode("split", null, null));
    }

    @Test
    void directConstructionCopiesAbilityIds() {
        List<String> ids = new ArrayList<>(List.of("bane"));

        var tiered = new Rolled.Tiered(MobTier.CINDER, ids);
        var split = new Rolled.Split(ids);
        ids.add("ward");

        assertEquals(List.of("bane"), tiered.abilityIds());
        assertEquals(List.of("bane"), split.abilityIds());
    }

    @Test
    void tieredRejectsNullTier() {
        assertThrows(NullPointerException.class, () -> new Rolled.Tiered(null, List.of()));
    }

    @Test
    void tieredWithMissingAbilityIdsDefaultsToEmpty() {
        assertEquals(new Rolled.Tiered(MobTier.CINDER, List.of()),
                Rolled.decode("tiered", "CINDER", null));
    }

    // ========================================
    // decode — lenient degradation to Nothing
    // ========================================

    @Test
    void unknownKindDecodesToNothing() {
        assertTrue(Rolled.decode("bogus", null, List.of()) instanceof Rolled.Nothing);
    }

    @Test
    void nullKindDecodesToNothing() {
        assertTrue(Rolled.decode(null, null, null) instanceof Rolled.Nothing);
    }

    @Test
    void emptyKindDecodesToNothing() {
        // Legacy NBT path defaults a missing kind to "" — same outcome as missing.
        assertTrue(Rolled.decode("", null, List.of()) instanceof Rolled.Nothing);
    }

    @Test
    void tieredWithUnknownTierFallsBackToNothing() {
        assertTrue(Rolled.decode("tiered", "ULTRA", List.of("bane")) instanceof Rolled.Nothing);
    }

    @Test
    void tieredWithMissingTierFallsBackToNothing() {
        assertTrue(Rolled.decode("tiered", null, List.of()) instanceof Rolled.Nothing);
    }

    @Test
    void tieredWithEmptyTierFallsBackToNothing() {
        assertTrue(Rolled.decode("tiered", "", List.of()) instanceof Rolled.Nothing);
    }

    @Test
    void splitKeepsParentTierButNeverBecomesTiered() {
        var decoded = Rolled.decode("split", "DOOM", List.of("combust"));
        assertTrue(decoded instanceof Rolled.Split);
        assertTrue(!(decoded instanceof Rolled.Tiered));
        assertEquals(MobTier.DOOM, ((Rolled.Split) decoded).tier());
    }

    @Test
    void decodeCopiesAbilityIds() {
        var mutable = new ArrayList<>(List.of("bane"));
        var decoded = Rolled.decode("tiered", "SHADE", mutable);
        mutable.add("rupture");
        assertEquals(List.of("bane"), decoded.abilityIds());
    }

    // ========================================
    // polymorphic accessors — honest shape discriminated by kind
    // ========================================

    @Test
    void accessorsDescribeTiered() {
        Rolled.Tiered tiered = new Rolled.Tiered(MobTier.SHADE, List.of("hex"));
        assertEquals("tiered", tiered.kind());
        assertEquals(MobTier.SHADE, tiered.tier());
        assertEquals("SHADE", tiered.tierName());
        assertEquals(List.of("hex"), tiered.abilityIds());
    }

    @Test
    void splitExposesParentTierButIsNotTiered() {
        Rolled split = new Rolled.Split(MobTier.SHADE, List.of("ward"));
        assertEquals("split", split.kind());
        assertEquals(MobTier.SHADE, ((Rolled.Split) split).tier());
        assertEquals("SHADE", split.tierName());
        assertTrue(split instanceof Rolled.Split);
        assertTrue(!(split instanceof Rolled.Tiered),
                "split copy must stay Split — discriminate by kind");
        assertEquals(List.of("ward"), split.abilityIds());
    }

    @Test
    void legacyNothingKindDecodesAsPersistedPlainOutcome() {
        assertTrue(Rolled.decode("nothing", null, List.of()) instanceof Rolled.Nothing,
                "older saves stored plain outcomes as kind \"nothing\"");
    }

    @Test
    void tieredWithLowercaseTierParsesLikeSplit() {
        assertEquals(new Rolled.Tiered(MobTier.DOOM, List.of("bane")),
                Rolled.decode("tiered", "doom", List.of("bane")));
    }

    @Test
    void decodeToleratesNullAbilityElements() {
        List<String> withNull = new ArrayList<>(List.of("bane"));
        withNull.add(null);
        assertEquals(new Rolled.Tiered(MobTier.CINDER, List.of("bane")),
                Rolled.decode("tiered", "CINDER", withNull));
        assertEquals(new Rolled.Split(MobTier.CINDER, List.of("bane")),
                Rolled.decode("split", "CINDER", withNull));
    }

    @Test
    void decodeDedupesAbilityIds() {
        Rolled decoded = Rolled.decode("tiered", "SHADE", List.of("bane", "bane", "ward"));
        assertEquals(List.of("bane", "ward"), decoded.abilityIds());
    }

    @Test
    void splitDecodeDropsRuptureAndBequest() {
        Rolled decoded = Rolled.decode("split", "VOID",
                List.of("rupture", "bequest", "combust"));
        assertEquals(List.of("combust"), decoded.abilityIds());
    }

    @Test
    void directConstructionSanitisesIds() {
        List<String> withNull = new ArrayList<>(List.of("bane", "bane"));
        withNull.add(null);
        assertEquals(List.of("bane"),
                new Rolled.Tiered(MobTier.CINDER, withNull).abilityIds());
        assertEquals(List.of("combust"),
                new Rolled.Split(MobTier.VOID, List.of("rupture", "combust", "combust")).abilityIds());
    }

    @Test
    void tierOfCoversBothPoweredKinds() {
        assertEquals(MobTier.VOID, Rolled.tierOf(new Rolled.Tiered(MobTier.VOID, List.of())));
        assertEquals(MobTier.SHADE, Rolled.tierOf(new Rolled.Split(MobTier.SHADE, List.of())));
        assertEquals(null, Rolled.tierOf(new Rolled.Nothing()));
        assertEquals(null, Rolled.tierOf(null));
    }

    @Test
    void nothingExposesNoTierAccessor() {
        Rolled nothing = new Rolled.Nothing();
        assertEquals("nothing", nothing.kind());
        assertTrue(nothing instanceof Rolled.Nothing);
        assertTrue(!(nothing instanceof Rolled.Tiered),
                "empty roll must never expose a Tier — discriminate by kind");
        assertEquals(List.of(), nothing.abilityIds());
    }
}
