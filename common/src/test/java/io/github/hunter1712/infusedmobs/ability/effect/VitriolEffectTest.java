package io.github.hunter1712.infusedmobs.ability.effect;

import net.minecraft.world.entity.EquipmentSlot;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins Vitriol piece selection: exactly one of the worn armour pieces per
 * hit, uniform enough to reach every worn piece, and no damage when nothing
 * is worn. Runs on the pure seam.
 */
class VitriolEffectTest {

    @Test
    void picksExactlyOneWornPiece() {
        List<EquipmentSlot> worn = List.of(EquipmentSlot.HEAD, EquipmentSlot.LEGS);
        Set<EquipmentSlot> seen = new HashSet<>();
        Random random = new Random(42);
        for (int i = 0; i < 100; i++) {
            EquipmentSlot picked = VitriolEffect.pickPiece(worn, random);
            assertTrue(worn.contains(picked), "picked a slot that is not worn: " + picked);
            seen.add(picked);
        }
        assertEquals(Set.copyOf(worn), seen, "every worn piece must be selectable");
    }

    @Test
    void noWornArmorPicksNothing() {
        assertNull(VitriolEffect.pickPiece(List.of(), new Random(0)));
        assertNull(VitriolEffect.pickPiece(null, new Random(0)));
    }

    @Test
    void allFourWornPiecesAreSelectable() {
        Set<EquipmentSlot> seen = new HashSet<>();
        Random random = new Random(42);
        for (int i = 0; i < 200; i++) {
            seen.add(VitriolEffect.pickPiece(VitriolEffect.ARMOR_SLOTS, random));
        }
        assertEquals(Set.copyOf(VitriolEffect.ARMOR_SLOTS), seen);
    }
}
