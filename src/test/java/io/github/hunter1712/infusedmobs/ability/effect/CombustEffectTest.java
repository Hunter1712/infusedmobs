package io.github.hunter1712.infusedmobs.ability.effect;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins Combust falloff: full base at point-blank, half at mid-radius,
 * floored at the configured minimum on and past the rim, with base and
 * minimum both supplied by the per-Ability config. Runs on the pure seam.
 */
class CombustEffectTest {

    @Test
    void pointBlankDealsFullBase() {
        assertEquals(4.0f, CombustEffect.damageFor(0, 8.0, 4.0, 1.0));
    }

    @Test
    void midRadiusHalvesDamage() {
        assertEquals(2.0f, CombustEffect.damageFor(4.0, 8.0, 4.0, 1.0));
    }

    @Test
    void rimAndBeyondFloorAtMinimum() {
        assertEquals(1.0f, CombustEffect.damageFor(8.0, 8.0, 4.0, 1.0));
        assertEquals(1.0f, CombustEffect.damageFor(9.0, 8.0, 4.0, 1.0));
    }

    @Test
    void configuredBaseAndMinimumDriveTheCurve() {
        assertEquals(10.0f, CombustEffect.damageFor(0, 8.0, 10.0, 2.0));
        assertEquals(5.0f, CombustEffect.damageFor(4.0, 8.0, 10.0, 2.0));
        assertEquals(2.0f, CombustEffect.damageFor(8.0, 8.0, 10.0, 2.0));
    }

}
