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
    void textIsGreyscaleForSplitRoll() {
        Rolled rolled = new Rolled.Split(List.of("ward"));

        assertEquals("§7Ward §fZombie",
                NametagPresentation.text(rolled, List.of("Ward"), "Zombie"));
    }

    @Test
    void textOmitsEmptyAbilityNames() {
        assertEquals("§aZombie",
                NametagPresentation.text(
                        new Rolled.Tiered(MobTier.CINDER, List.of()), List.of(), "Zombie"));
        assertEquals("§7Zombie",
                NametagPresentation.text(
                        new Rolled.Split(List.of()), List.of(), "Zombie"));
    }

    @Test
    void overwritesOnlyMissingOrModGeneratedName() {
        String generated = "§aBane §fZombie";

        assertTrue(NametagPresentation.shouldOverwrite(generated, generated));
        assertTrue(NametagPresentation.shouldOverwrite(null, generated));
        assertFalse(NametagPresentation.shouldOverwrite("Fluffy", generated),
                "a player-given name must survive turning nametags on");
    }

    @Test
    void clearsOnlyTheModGeneratedTag() {
        String generated = "§aBane §fZombie";

        assertTrue(NametagPresentation.shouldClear(generated, generated));
        assertFalse(NametagPresentation.shouldClear("Fluffy", generated));
        assertFalse(NametagPresentation.shouldClear(null, generated));
    }
}
