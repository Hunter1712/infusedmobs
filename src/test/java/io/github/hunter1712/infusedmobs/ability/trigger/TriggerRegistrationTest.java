package io.github.hunter1712.infusedmobs.ability.trigger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;

/** Pure death-trigger facts that need no event bus or bootstrap. */
class TriggerRegistrationTest {

    @Test
    void killerResolvesOnlyLiving() {
        assertNull(MobDeathTrigger.resolveKiller(null));
    }
}
