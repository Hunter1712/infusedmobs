package io.github.hunter1712.infusedmobs.ability;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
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
    void everySubsetInEveryStoredOrderFiresByFixedPriority() {
        List<String> all = List.of(COMBUST, RUPTURE, BEQUEST);
        for (int mask = 1; mask < 8; mask++) {
            List<String> subset = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                if ((mask & (1 << i)) != 0) subset.add(all.get(i));
            }
            List<String> expected = subset.stream()
                    .sorted(Comparator.comparingInt(all::indexOf)).toList();
            for (List<String> stored : permutations(subset)) {
                assertEquals(expected, fire(stored),
                        "stored order " + stored + " must not leak into the death order");
            }
        }
    }

    private static List<List<String>> permutations(List<String> items) {
        if (items.size() <= 1) return List.of(List.copyOf(items));
        List<List<String>> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            List<String> rest = new ArrayList<>(items);
            String first = rest.remove(i);
            for (List<String> tail : permutations(rest)) {
                List<String> permutation = new ArrayList<>();
                permutation.add(first);
                permutation.addAll(tail);
                result.add(permutation);
            }
        }
        return result;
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
