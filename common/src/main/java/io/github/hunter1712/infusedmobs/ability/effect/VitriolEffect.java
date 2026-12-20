package io.github.hunter1712.infusedmobs.ability.effect;

import net.minecraft.world.entity.EquipmentSlot;

import java.util.List;
import java.util.Random;

/**
 * Vitriol: concentrates acid on one randomly chosen worn armour piece.
 * Mirrors {@link CombustEffect}: the Ability pool registers, the shared
 * platform seam applies. Selection is pure so tests pin it without bootstrap.
 */
public final class VitriolEffect {

    private VitriolEffect() {}

    /** The four armour slots, in a stable order. */
    public static final List<EquipmentSlot> ARMOR_SLOTS = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /** Picks one worn piece uniformly at random, or null when nothing is worn. */
    public static EquipmentSlot pickPiece(List<EquipmentSlot> worn, Random random) {
        if (worn == null || worn.isEmpty()) return null;
        return worn.get(random.nextInt(worn.size()));
    }
}
