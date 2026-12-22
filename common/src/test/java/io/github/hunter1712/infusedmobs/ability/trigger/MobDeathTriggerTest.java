package io.github.hunter1712.infusedmobs.ability.trigger;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins the DEATH dispatch ordering behind {@link MobDeathTrigger#onDeath}:
 * the Gamerule Gate suppresses DEATH Ability firing, never cleanup.
 */
class MobDeathTriggerTest {

    @Test
    void gatedOffSkipsFireButStillCleansUp() {
        List<String> calls = new ArrayList<>();

        MobDeathTrigger.dispatchDeath(false,
                () -> calls.add("fire"),
                () -> calls.add("cleanup"));

        assertEquals(List.of("cleanup"), calls,
                "a gated-off death must not leak its tracked roll");
    }

    @Test
    void activeFiresDeathAbilitiesBeforeCleanup() {
        List<String> calls = new ArrayList<>();

        MobDeathTrigger.dispatchDeath(true,
                () -> calls.add("fire"),
                () -> calls.add("cleanup"));

        assertEquals(List.of("fire", "cleanup"), calls);
    }

    @Test
    void throwingFireStillCleansUpAndPropagates() {
        List<String> calls = new ArrayList<>();

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                MobDeathTrigger.dispatchDeath(true,
                        () -> {
                            calls.add("fire");
                            throw new RuntimeException("boom");
                        },
                        () -> calls.add("cleanup")));

        assertEquals("boom", thrown.getMessage());
        assertEquals(List.of("fire", "cleanup"), calls,
                "a throwing DEATH effect must not skip tracking cleanup");
    }

    @Test
    void nestedDeathIsQueuedUntilOuterDispatchCompletes() {
        List<String> calls = new ArrayList<>();

        MobDeathTrigger.dispatchDeath(true,
                () -> {
                    calls.add("fire-outer-start");
                    // A domino: this death happens inside the outer fire.
                    MobDeathTrigger.dispatchDeath(true,
                            () -> calls.add("fire-inner"),
                            () -> calls.add("cleanup-inner"));
                    calls.add("fire-outer-end");
                },
                () -> calls.add("cleanup-outer"));

        assertEquals(List.of("fire-outer-start", "fire-outer-end", "cleanup-outer",
                        "fire-inner", "cleanup-inner"), calls,
                "a nested death must queue and fire only after the outer unit completes");
    }

    @Test
    void queuedDeathsStillDrainWhenOuterFireThrows() {
        List<String> calls = new ArrayList<>();

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                MobDeathTrigger.dispatchDeath(true,
                        () -> {
                            MobDeathTrigger.dispatchDeath(true,
                                    () -> calls.add("fire-inner"),
                                    () -> calls.add("cleanup-inner"));
                            throw new RuntimeException("boom");
                        },
                        () -> calls.add("cleanup-outer")));

        assertEquals("boom", thrown.getMessage());
        assertEquals(List.of("cleanup-outer", "fire-inner", "cleanup-inner"), calls,
                "queued deaths must not be stranded by a throwing outer effect");
    }

    @Test
    void gatedNestedDeathSkipsFireButStillCleansUpWhenDrained() {
        List<String> calls = new ArrayList<>();

        MobDeathTrigger.dispatchDeath(true,
                () -> MobDeathTrigger.dispatchDeath(false,
                        () -> calls.add("fire-inner"),
                        () -> calls.add("cleanup-inner")),
                () -> calls.add("cleanup-outer"));

        assertEquals(List.of("cleanup-outer", "cleanup-inner"), calls);
    }
}
