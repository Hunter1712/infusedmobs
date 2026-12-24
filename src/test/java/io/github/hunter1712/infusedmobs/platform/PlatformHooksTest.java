package io.github.hunter1712.infusedmobs.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure wall decision behind the death-effect line-of-sight check: a block
 * hit strictly before the target obstructs; a miss or a hit at the target
 * does not.
 */
class PlatformHooksTest {

    private static final Vec3 FROM = new Vec3(0, 0, 0);
    private static final Vec3 TO = new Vec3(10, 0, 0);

    @Test
    void missIsNeverObstructed() {
        var miss = new BlockHitResult(TO, Direction.EAST, BlockPos.ZERO, true);
        assertFalse(PlatformHooks.obstructed(miss, FROM, TO));
    }

    @Test
    void wallBeforeTargetObstructs() {
        var wall = new BlockHitResult(new Vec3(3, 0, 0), Direction.EAST, new BlockPos(3, 0, 0), false);
        assertTrue(PlatformHooks.obstructed(wall, FROM, TO));
    }

    @Test
    void hitAtTargetDoesNotObstruct() {
        var atTarget = new BlockHitResult(TO, Direction.EAST, new BlockPos(10, 0, 0), false);
        assertFalse(PlatformHooks.obstructed(atTarget, FROM, TO));
    }
}
