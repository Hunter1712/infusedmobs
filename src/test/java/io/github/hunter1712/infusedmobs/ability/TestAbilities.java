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

    /** Bequest with its production recipient exclusions, declared in one place for every fixture. */
    public static void registerBequest() {
        register(AbilityRegistry.BEQUEST_ID, TriggerType.DEATH,
                Set.of(AbilityRegistry.Recipient.NATURAL_CINDER,
                        AbilityRegistry.Recipient.SPLIT_COPY,
                        AbilityRegistry.Recipient.CONVERSION));
    }

    /** Rupture with its production recipient exclusion, declared in one place for every fixture. */
    public static void registerRupture() {
        register(AbilityRegistry.RUPTURE_ID, TriggerType.DEATH,
                Set.of(AbilityRegistry.Recipient.SPLIT_COPY));
    }
}
