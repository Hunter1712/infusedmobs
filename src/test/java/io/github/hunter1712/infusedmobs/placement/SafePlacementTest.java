package io.github.hunter1712.infusedmobs.placement;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins split-copy and summon placement geometry: the current Rupture
 * diagonals come first, then the other diagonals, then the cardinals, with
 * the vertical offsets after each planar ring. Plain Vec3 arithmetic — no
 * Level and no bootstrap.
 */
class SafePlacementTest {

    private static final Vec3 ORIGIN = new Vec3(10.0, 64.0, 10.0);

    @Test
    void currentDiagonalsComeFirst() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(new Vec3(8.5, 64.0, 8.5), spots.get(0));
        assertEquals(new Vec3(11.5, 64.0, 11.5), spots.get(1));
    }

    @Test
    void otherDiagonalsThenCardinalsFollow() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(new Vec3(8.5, 64.0, 11.5), spots.get(2));
        assertEquals(new Vec3(11.5, 64.0, 8.5), spots.get(3));
        assertEquals(new Vec3(10.0, 64.0, 8.5), spots.get(4));
        assertEquals(new Vec3(10.0, 64.0, 11.5), spots.get(5));
        assertEquals(new Vec3(8.5, 64.0, 10.0), spots.get(6));
        assertEquals(new Vec3(11.5, 64.0, 10.0), spots.get(7));
    }

    @Test
    void verticalOffsetsFollowEachPlanarRing() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(new Vec3(8.5, 65.0, 8.5), spots.get(8));
        assertEquals(new Vec3(8.5, 63.0, 8.5), spots.get(16));
    }

    @Test
    void secondRingFollowsTheFirst() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(new Vec3(7.5, 64.0, 7.5), spots.get(24));
        assertEquals(new Vec3(7.5, 65.0, 7.5), spots.get(32));
        assertEquals(new Vec3(7.5, 63.0, 7.5), spots.get(40));
    }

    @Test
    void outerRingsExtendReachBeyondTwoAndAHalfBlocks() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(new Vec3(6.5, 64.0, 6.5), spots.get(48));
        assertEquals(new Vec3(6.5, 65.0, 6.5), spots.get(56));
        assertEquals(new Vec3(6.5, 63.0, 6.5), spots.get(64));
        assertEquals(new Vec3(5.5, 64.0, 5.5), spots.get(72));
        assertEquals(new Vec3(5.5, 65.0, 5.5), spots.get(80));
        assertEquals(new Vec3(5.5, 63.0, 5.5), spots.get(88));
    }

    @Test
    void firstAcceptableReachesBeyondTheOldTwoRings() {
        List<Vec3> spots = SafePlacement.candidates(ORIGIN);

        assertEquals(Optional.of(spots.get(48)),
                SafePlacement.firstAcceptable(spots, spot -> !spots.subList(0, 48).contains(spot)));
    }

    @Test
    void originIsNotACandidate() {
        assertFalse(SafePlacement.candidates(ORIGIN).contains(ORIGIN));
    }

    @Test
    void candidateCountIsFourRingsTimesThreeHeightsTimesEightDirections() {
        assertEquals(96, SafePlacement.candidates(ORIGIN).size());
    }

    @Test
    void firstAcceptableReturnsFirstPassingCandidate() {
        List<Vec3> spots = List.of(
                new Vec3(0.0, 0.0, 0.0),
                new Vec3(1.0, 0.0, 0.0),
                new Vec3(2.0, 0.0, 0.0));

        assertEquals(Optional.of(new Vec3(1.0, 0.0, 0.0)),
                SafePlacement.firstAcceptable(spots, spot -> spot.x() > 0.0));
    }

    @Test
    void firstAcceptableSkipsRejectedCandidates() {
        List<Vec3> spots = List.of(
                new Vec3(0.0, 0.0, 0.0),
                new Vec3(1.0, 0.0, 0.0),
                new Vec3(2.0, 0.0, 0.0));

        assertEquals(Optional.of(new Vec3(2.0, 0.0, 0.0)),
                SafePlacement.firstAcceptable(spots, spot -> spot.x() == 2.0));
    }

    @Test
    void firstAcceptableReturnsEmptyWhenNothingPasses() {
        assertTrue(SafePlacement.firstAcceptable(SafePlacement.candidates(ORIGIN), spot -> false)
                .isEmpty());
    }

    // ---- contact-hazard classification over plain data ----

    @Test
    void alwaysHazardousBlocksAreNeverWaived() {
        assertTrue(SafePlacement.hazardous(SafePlacement.ContactHazard.ALWAYS, false, true));
        assertTrue(SafePlacement.hazardous(SafePlacement.ContactHazard.ALWAYS, true, false));
    }

    @Test
    void powderSnowHazardousOnlyWhenEntityCanFreeze() {
        assertTrue(SafePlacement.hazardous(SafePlacement.ContactHazard.POWDER_SNOW, true, false));
        assertFalse(SafePlacement.hazardous(SafePlacement.ContactHazard.POWDER_SNOW, false, false));
    }

    @Test
    void fireFamilyHazardousUnlessFireImmune() {
        assertTrue(SafePlacement.hazardous(SafePlacement.ContactHazard.FIRE_FAMILY, false, false));
        assertFalse(SafePlacement.hazardous(SafePlacement.ContactHazard.FIRE_FAMILY, false, true));
    }

    @Test
    void ordinaryBlocksAreNeverHazardous() {
        assertFalse(SafePlacement.hazardous(SafePlacement.ContactHazard.NONE, true, false));
    }
}
