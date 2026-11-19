package io.github.hunter1712.infusedmobs.ability.effect;

import net.minecraft.world.entity.MobCategory;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the pure conversion plan behind {@link BequestEffect#apply}: which
 * nearby vanilla mobs become Cinder and with which ability. Plain data — no
 * Minecraft bootstrap, matching {@code MobHurtTriggerTest} and
 * {@code MobTickTriggerTest}.
 */
class BequestEffectTest {

    private static final Set<String> KNOWN_IDS = Set.of(
            "bane", "chill", "ward", "thorns", "hex", "siphon",
            "rupture", "combust", "bequest");

    private static BequestEffect.MobCandidate candidate(String category,
                                                        boolean tiered, boolean splitCopy, boolean blacklisted) {
        return new BequestEffect.MobCandidate(category, tiered, splitCopy, blacklisted);
    }

    @Test
    void inactiveGateConvertsNothing() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, false);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void noTransferableAbilityConvertsNothing() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void unknownAbilityIdIsIgnored() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "missing"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void allUnknownAbilityIdsConvertNothing() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("missing"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void soleBequestFollowedByAbilityIgnoresBequest() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest", "bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void firstNonBequestAbilityIsUsed() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("chill", "bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "chill")), conversions);
    }

    @Test
    void eachConvertGetsExactlyOneAbility() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "thorns"), List.of(
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false)),
                        KNOWN_IDS, id -> true, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane"),
                new BequestEffect.Conversion(1, "thorns")), conversions);
    }

    @Test
    void abilitiesRotateUntilExhaustedThenNone() {

        // dead has bane, chill, ward; three eligible allies get one each, a fourth gets none
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill", "ward"), List.of(
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false)),
                        KNOWN_IDS, id -> true, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane"),
                new BequestEffect.Conversion(1, "chill"),
                new BequestEffect.Conversion(2, "ward")), conversions);
    }

    @Test
    void tieredAllyIsSkipped() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.MONSTER.name(), true, false, false)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void splitCopyIsSkipped() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.MONSTER.name(), false, true, false)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void nonMonsterIsSkipped() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.CREATURE.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void blacklistedCandidateIsSkipped() {
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, true)), KNOWN_IDS, id -> true, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void nonBlacklistedCandidateIsEligible() {
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void nearestFirstOrderingPreserved() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false)),
                        KNOWN_IDS, id -> true, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void ungrantableAbilityIsNeverTransferred() {
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill"), List.of(
                        candidate(MobCategory.MONSTER.name(), false, false, false),
                        candidate(MobCategory.MONSTER.name(), false, false, false)),
                        KNOWN_IDS, id -> !id.equals("bane"), true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "chill")), conversions);
    }

    @Test
    void onlyUngrantableAbilitiesConvertNothing() {
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> false, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void duplicateDeadIdsCollapseToFirstTransferable() {

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest", "bequest", "bane"), List.of(candidate(MobCategory.MONSTER.name(), false, false, false)), KNOWN_IDS, id -> true, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }
}
