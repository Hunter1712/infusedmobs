package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.placement.SafePlacement;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Spawn protocol ordering through the {@link SpawnSequence} internal core
 * with stand-in adapters: spawn → place → finalise → assign → add, cleanup
 * on failed add, and the placed position carried in the outcome.
 */
class SpawnSequenceTest {

    private static final Vec3 SPOT = new Vec3(1, 2, 3);

    @Test
    void runsStepsInOrderAndReportsSpawnedWithPosition() {
        List<String> calls = new ArrayList<>();

        SpawnSequence.Outcome outcome = SpawnSequence.runGeneric(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return new SafePlacement.PlacementResult.Placed(SPOT); },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(SpawnSequence.Kind.SPAWNED, outcome.kind());
        assertEquals(SPOT, outcome.position(),
                "the placed position comes from the placement result, not the entity");
        assertEquals(List.of("spawn", "place", "finalize", "assign", "add"), calls);
    }

    @Test
    void reportsNoSpawnWithoutFurtherSteps() {
        List<String> calls = new ArrayList<>();

        SpawnSequence.Outcome outcome = SpawnSequence.runGeneric(
                () -> { calls.add("spawn"); return null; },
                mob -> { calls.add("place"); return new SafePlacement.PlacementResult.Placed(SPOT); },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(SpawnSequence.Kind.NO_SPAWN, outcome.kind());
        assertNull(outcome.position());
        assertEquals(List.of("spawn"), calls);
    }

    @Test
    void reportsPlaceFailureBeforeAssign() {
        List<String> calls = new ArrayList<>();

        SpawnSequence.Outcome outcome = SpawnSequence.runGeneric(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return new SafePlacement.PlacementResult.Failed(); },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(SpawnSequence.Kind.PLACE_FAILED, outcome.kind());
        assertEquals(List.of("spawn", "place"), calls,
                "a mob that was never placed is never assigned, so no cleanup runs");
    }

    @Test
    void cleansUpWhenAssignerThrows() {
        List<String> calls = new ArrayList<>();

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () ->
                SpawnSequence.runGeneric(
                        () -> { calls.add("spawn"); return "mob"; },
                        mob -> { calls.add("place"); return new SafePlacement.PlacementResult.Placed(SPOT); },
                        mob -> calls.add("finalize"),
                        mob -> { calls.add("assign"); throw new RuntimeException("boom"); },
                        mob -> { calls.add("add"); return true; },
                        mob -> calls.add("cleanup")));

        assertEquals(List.of("spawn", "place", "finalize", "assign", "cleanup"), calls,
                "a throwing assigner must still clean the partial spawn");
    }

    @Test
    void cleansUpAfterFailedAdd() {
        List<String> calls = new ArrayList<>();

        SpawnSequence.Outcome outcome = SpawnSequence.runGeneric(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return new SafePlacement.PlacementResult.Placed(SPOT); },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return false; },
                mob -> calls.add("cleanup"));

        assertEquals(SpawnSequence.Kind.ADD_FAILED, outcome.kind());
        assertEquals(List.of("spawn", "place", "finalize", "assign", "add", "cleanup"), calls);
    }
}
