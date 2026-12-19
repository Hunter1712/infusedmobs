package io.github.hunter1712.infusedmobs.tier;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void clearsOnlyTheModGeneratedTag() {
        String generated = "§aBane §fZombie";

        assertTrue(NametagPresentation.shouldClear(generated, generated));
        assertFalse(NametagPresentation.shouldClear("Fluffy", generated));
        assertFalse(NametagPresentation.shouldClear(null, generated));
    }
}
