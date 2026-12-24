package io.github.hunter1712.infusedmobs.ability;

import java.util.Set;

/**
 * Test-only helper to populate the shared Ability pool without Minecraft bootstrap.
 */
public final class TestAbilities {
    private TestAbilities() {}

    public static void register(String id, TriggerType trigger) {
        AbilityRegistry.register(id, id, trigger, (mob, target, damage) -> {});
    }

    /** Registers with recipient exclusions, mirroring a production declaration. */
    public static void register(String id, TriggerType trigger,
                                Set<AbilityRegistry.Recipient> excludedFrom) {
        AbilityRegistry.register(id, id, trigger, (mob, target, damage) -> {}, excludedFrom);
    }

}
