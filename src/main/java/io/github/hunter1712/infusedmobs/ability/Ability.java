package io.github.hunter1712.infusedmobs.ability;

import java.util.Set;

/**
 * A data record representing a mob ability.
 * <p>
 * Each ability has a unique identifier, a display name, a trigger type
 * for when it activates, the effect logic that executes when triggered,
 * and the recipient kinds it is never granted to — declared once here so
 * the pool's eligibility rule reads it from the Ability itself.
 *
 * @param id             unique identifier (e.g., "bane")
 * @param name           display name (e.g., "Bane")
 * @param trigger        when this ability activates
 * @param effect         the effect to execute — see {@link AbilityEffect}
 * @param excludedFrom   recipient kinds this Ability is never granted to
 */
public record Ability(
        String id,
        String name,
        TriggerType trigger,
        AbilityEffect effect,
        Set<AbilityRegistry.Recipient> excludedFrom
) {

    public Ability {
        excludedFrom = excludedFrom == null ? Set.of() : Set.copyOf(excludedFrom);
    }

    /** An Ability grantable to every recipient kind. */
    public Ability(String id, String name, TriggerType trigger, AbilityEffect effect) {
        this(id, name, trigger, effect, Set.of());
    }
}
