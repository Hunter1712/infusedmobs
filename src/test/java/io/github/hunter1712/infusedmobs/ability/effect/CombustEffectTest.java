package io.github.hunter1712.infusedmobs.ability.effect;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    // ---- obstructed — the wall check behind death-effect reach ----

    private static final Vec3 FROM = new Vec3(0, 0, 0);
    private static final Vec3 TO = new Vec3(10, 0, 0);

    @Test
    void missIsNeverObstructed() {
        var miss = new BlockHitResult(TO, Direction.EAST, BlockPos.ZERO, true);
        assertFalse(CombustEffect.obstructed(miss, FROM, TO));
    }

    @Test
    void wallBeforeTargetObstructs() {
        var wall = new BlockHitResult(new Vec3(3, 0, 0), Direction.EAST, new BlockPos(3, 0, 0), false);
        assertTrue(CombustEffect.obstructed(wall, FROM, TO));
    }

    @Test
    void hitAtTargetDoesNotObstruct() {
        var atTarget = new BlockHitResult(TO, Direction.EAST, new BlockPos(10, 0, 0), false);
        assertFalse(CombustEffect.obstructed(atTarget, FROM, TO));
    }
}
