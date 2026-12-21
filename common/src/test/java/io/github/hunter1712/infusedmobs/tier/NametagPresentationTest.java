package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.NametagMode;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure nametag text formatting behind the presentation seam — no mob, no
 * level, no Minecraft bootstrap required.
 */
class NametagPresentationTest {

    @Test
    void textUsesTierColourForTieredRoll() {
        Rolled rolled = new Rolled.Tiered(MobTier.DOOM, List.of("bane"));

        assertEquals("§cBane §fZombie",
                NametagPresentation.text(rolled, List.of("Bane"), "Zombie"));
    }

    @Test
    void textUsesParentTierColourForSplitRoll() {
        Rolled rolled = new Rolled.Split(MobTier.DOOM, List.of("ward"));

        assertEquals("§cWard §fZombie",
                NametagPresentation.text(rolled, List.of("Ward"), "Zombie"));
    }

    @Test
    void textOmitsEmptyAbilityNames() {
        assertEquals("§aZombie",
                NametagPresentation.text(
                        new Rolled.Tiered(MobTier.CINDER, List.of()), List.of(), "Zombie"));
        assertEquals("§5Zombie",
                NametagPresentation.text(
                        new Rolled.Split(MobTier.VOID, List.of()), List.of(), "Zombie"));
    }

    @Test
    void gatedMobsAreNeverPresented() {
        assertFalse(NametagPresentation.shouldPresent(false,
                new Rolled.Tiered(MobTier.DOOM, List.of("bane"))));
        assertFalse(NametagPresentation.shouldPresent(false,
                new Rolled.Split(List.of("ward"))));
    }

    @Test
    void onlyPoweredRollsArePresentedWhenActive() {
        assertTrue(NametagPresentation.shouldPresent(true,
                new Rolled.Tiered(MobTier.DOOM, List.of("bane"))));
        assertTrue(NametagPresentation.shouldPresent(true,
                new Rolled.Split(List.of("ward"))));
        assertFalse(NametagPresentation.shouldPresent(true, new Rolled.Nothing()));
        assertFalse(NametagPresentation.shouldPresent(false, new Rolled.Nothing()));
    }

    @Test
    void overwritesOnlyMissingOrModGeneratedName() {
        String generated = "§aBane §fZombie";

        assertTrue(NametagPresentation.shouldOverwrite(generated, generated, null));
        assertTrue(NametagPresentation.shouldOverwrite(null, generated, null));
        assertFalse(NametagPresentation.shouldOverwrite("Fluffy", generated, null),
                "a player-given name must survive turning nametags on");
    }

    @Test
    void staleModTagIsRecognisedByLastGeneratedText() {
        String stale = "§aBane §fZombie";
        String current = "§eBane, Chill §fZombie";

        assertTrue(NametagPresentation.shouldOverwrite(stale, current, stale),
                "a tag this mod generated earlier must refresh to the new text");
        assertFalse(NametagPresentation.shouldOverwrite("Fluffy", current, stale),
                "a player-given name is not the last generated tag, stale or not");
    }

    @Test
    void modeMatrixWritesAndClearsOnlyModTags() {
        String generated = "§aBane §fZombie";
        String stale = "§eBane §fZombie";

        // on writes visible, hover writes hidden — absent, current or stale tag
        for (String current : new String[]{null, generated, stale}) {
            assertEquals(NametagPresentation.NametagAction.WRITE_VISIBLE,
                    NametagPresentation.actionFor(NametagMode.ON, current, generated, stale));
            assertEquals(NametagPresentation.NametagAction.WRITE_HIDDEN,
                    NametagPresentation.actionFor(NametagMode.HOVER, current, generated, stale));
        }
        // off clears a mod tag (current or stale) and leaves nothing/already-clear alone
        assertEquals(NametagPresentation.NametagAction.CLEAR,
                NametagPresentation.actionFor(NametagMode.OFF, generated, generated, stale));
        assertEquals(NametagPresentation.NametagAction.CLEAR,
                NametagPresentation.actionFor(NametagMode.OFF, stale, generated, stale));
        assertEquals(NametagPresentation.NametagAction.KEEP,
                NametagPresentation.actionFor(NametagMode.OFF, null, generated, stale));
    }

    @Test
    void playerGivenNameIsKeptInEveryMode() {
        String generated = "§aBane §fZombie";

        for (NametagMode mode : NametagMode.values()) {
            assertEquals(NametagPresentation.NametagAction.KEEP,
                    NametagPresentation.actionFor(mode, "Fluffy", generated, generated),
                    mode.toString());
        }
    }

    private static final Vec3 EYE = new Vec3(0, 0, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Map<String, AABB> BOXES = Map.of(
            "near", new AABB(5, -1, -1, 6, 1, 1),
            "far", new AABB(10, -1, -1, 11, 1, 1),
            "beside", new AABB(5, 2, -1, 6, 3, 1),
            "inside", new AABB(-1, -1, -1, 1, 1, 1),
            "at32", new AABB(31, -1, -1, 32, 1, 1),
            "beyond32", new AABB(33, -1, -1, 34, 1, 1));
    private static final Function<String, AABB> BOX = BOXES::get;

    @Test
    void hoverPickChoosesNearestHitboxOnTheRay() {
        assertEquals("near", NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of("far", "near"), BOX));
        assertEquals("inside", NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of("near", "inside"), BOX));
        assertEquals("at32", NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of("at32"), BOX));
    }

    @Test
    void hoverPickMissesBesideBeyondAndZeroDirection() {
        assertNull(NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of("beside"), BOX));
        assertNull(NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of("beyond32"), BOX));
        assertNull(NametagPresentation.pickHovered(
                EYE, new Vec3(0, 0, 0), 32, Double.POSITIVE_INFINITY, List.of("near"), BOX));
        assertNull(NametagPresentation.pickHovered(
                EYE, EAST, 32, Double.POSITIVE_INFINITY, List.of(), BOX));
    }

    @Test
    void hoverPickStopsAtTheWallAndNormalisesDirection() {
        assertNull(NametagPresentation.pickHovered(
                EYE, EAST, 32, 4.0, List.of("near"), BOX),
                "a wall before the mob hides its tag");
        assertEquals("near", NametagPresentation.pickHovered(
                EYE, EAST, 32, 7.0, List.of("near"), BOX));
        assertEquals("near", NametagPresentation.pickHovered(
                EYE, new Vec3(4, 0, 0), 32, Double.POSITIVE_INFINITY, List.of("near"), BOX));
        assertNull(NametagPresentation.pickHovered(
                EYE, new Vec3(4, 0, 0), 32, Double.POSITIVE_INFINITY, List.of("beyond32"), BOX),
                "an unscaled direction must not stretch the 32-block reach");
    }

    @Test
    void clearsOnlyTheModGeneratedTag() {
        String generated = "§aBane §fZombie";

        assertTrue(NametagPresentation.shouldClear(generated, generated));
        assertFalse(NametagPresentation.shouldClear("Fluffy", generated));
        assertFalse(NametagPresentation.shouldClear(null, generated));
    }
}
