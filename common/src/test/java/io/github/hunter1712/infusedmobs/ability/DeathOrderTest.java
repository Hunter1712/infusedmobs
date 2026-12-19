package io.github.hunter1712.infusedmobs.ability;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the fixed DEATH order behind {@link AbilityRegistry#fireForTrigger}:
 * Combust, then Rupture, then Bequest, whatever the stored roll order.
 */
class DeathOrderTest {

    private static final String COMBUST = AbilityRegistry.COMBUST_ID;
    private static final String RUPTURE = AbilityRegistry.RUPTURE_ID;
    private static final String BEQUEST = AbilityRegistry.BEQUEST_ID;

    @Test
    void everyPermutationFiresCombustRuptureBequest() {
        List<List<String>> permutations = List.of(
                List.of(COMBUST, RUPTURE, BEQUEST),
                List.of(COMBUST, BEQUEST, RUPTURE),
                List.of(RUPTURE, COMBUST, BEQUEST),
                List.of(RUPTURE, BEQUEST, COMBUST),
                List.of(BEQUEST, COMBUST, RUPTURE),
                List.of(BEQUEST, RUPTURE, COMBUST));

        for (List<String> stored : permutations) {
            assertEquals(List.of(COMBUST, RUPTURE, BEQUEST), fire(stored),
                    "stored order " + stored + " must not leak into the death order");
        }
    }

    @Test
    void everySubsetKeepsRelativePriority() {
        for (int mask = 1; mask < 8; mask++) {
            List<String> stored = new ArrayList<>();
            List<String> expected = new ArrayList<>();
            if ((mask & 1) != 0) stored.add(BEQUEST);
            if ((mask & 2) != 0) stored.add(RUPTURE);
            if ((mask & 4) != 0) stored.add(COMBUST);
            if ((mask & 4) != 0) expected.add(COMBUST);
            if ((mask & 2) != 0) expected.add(RUPTURE);
            if ((mask & 1) != 0) expected.add(BEQUEST);

            assertEquals(expected, fire(stored));
        }
    }

    @Test
    void unknownDeathAbilitiesFollowTheFixedThreeInStoredOrder() {
        List<String> applied = new ArrayList<>();
        List<Ability> abilities = new ArrayList<>(List.of(
                deathAbility("other-two", applied),
                deathAbility(BEQUEST, applied),
                deathAbility("other-one", applied),
                deathAbility(COMBUST, applied)));

        AbilityRegistry.fireForTrigger(abilities, TriggerType.DEATH, null, null, 0f);

        assertEquals(List.of(COMBUST, BEQUEST, "other-two", "other-one"), applied);
    }

    private static List<String> fire(List<String> ids) {
        List<String> applied = new ArrayList<>();
        List<Ability> abilities = new ArrayList<>();
        for (String id : ids) abilities.add(deathAbility(id, applied));

        AbilityRegistry.fireForTrigger(abilities, TriggerType.DEATH, null, null, 0f);

        return applied;
    }

    private static Ability deathAbility(String id, List<String> applied) {
        return new Ability(id, id, TriggerType.DEATH, (mob, target, damage) -> applied.add(id));
    }
}
