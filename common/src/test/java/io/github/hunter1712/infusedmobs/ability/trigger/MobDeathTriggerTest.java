package io.github.hunter1712.infusedmobs.ability.trigger;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
