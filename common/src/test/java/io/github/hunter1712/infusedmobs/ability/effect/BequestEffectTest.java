package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.config.InstanceBuilder;
import io.github.hunter1712.infusedmobs.config.ModConfig;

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

    private static BequestEffect.MobCandidate candidate(String entityKey, String category,
                                                        boolean tiered, boolean splitCopy) {
        return new BequestEffect.MobCandidate(entityKey, category, tiered, splitCopy);
    }

    private static ModConfig.Instance config() {
        return InstanceBuilder.valid().build();
    }

    @Test
    void inactiveGateConvertsNothing() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, false);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void noTransferableAbilityConvertsNothing() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void unknownAbilityIdIsIgnored() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "missing"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void allUnknownAbilityIdsConvertNothing() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("missing"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void soleBequestFollowedByAbilityIgnoresBequest() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest", "bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void firstNonBequestAbilityIsUsed() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("chill", "bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "chill")), conversions);
    }

    @Test
    void eachConvertGetsExactlyOneAbility() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "thorns"), List.of(
                        candidate("minecraft:zombie", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:skeleton", MobCategory.MONSTER.name(), false, false)),
                        KNOWN_IDS, config, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane"),
                new BequestEffect.Conversion(1, "thorns")), conversions);
    }

    @Test
    void abilitiesRotateUntilExhaustedThenNone() {
        ModConfig.Instance config = config();

        // dead has bane, chill, ward; three eligible allies get one each, a fourth gets none
        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill", "ward"), List.of(
                        candidate("minecraft:zombie", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:skeleton", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:spider", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:creeper", MobCategory.MONSTER.name(), false, false)),
                        KNOWN_IDS, config, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane"),
                new BequestEffect.Conversion(1, "chill"),
                new BequestEffect.Conversion(2, "ward")), conversions);
    }

    @Test
    void tieredAllyIsSkipped() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), true, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void splitCopyIsSkipped() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, true)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void nonMonsterIsSkipped() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.CREATURE.name(), false, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void blacklistedEntityKeyIsSkipped() {
        ModConfig.Instance config = InstanceBuilder.valid()
                .mobBlacklist(List.of("minecraft:spider"))
                .build();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate("minecraft:spider",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void nullEntityKeyIsNotBlacklisted() {
        ModConfig.Instance config = InstanceBuilder.valid()
                .mobBlacklist(List.of("minecraft:spider"))
                .build();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(candidate(null,
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void nearestFirstOrderingPreserved() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane"), List.of(
                        candidate("minecraft:zombie", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:skeleton", MobCategory.MONSTER.name(), false, false)),
                        KNOWN_IDS, config, true);

        assertEquals(List.of(
                new BequestEffect.Conversion(0, "bane")), conversions);
    }

    @Test
    void disabledAbilityIsNeverTransferred() {
        ModConfig.Instance config = InstanceBuilder.valid()
                .disabledAbilities(List.of("bane"))
                .build();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill"), List.of(
                        candidate("minecraft:zombie", MobCategory.MONSTER.name(), false, false),
                        candidate("minecraft:skeleton", MobCategory.MONSTER.name(), false, false)),
                        KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "chill")), conversions);
    }

    @Test
    void onlyDisabledAbilitiesConvertNothing() {
        ModConfig.Instance config = InstanceBuilder.valid()
                .disabledAbilities(List.of("bane", "chill"))
                .build();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bane", "chill"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertTrue(conversions.isEmpty());
    }

    @Test
    void duplicateDeadIdsCollapseToFirstTransferable() {
        ModConfig.Instance config = config();

        List<BequestEffect.Conversion> conversions =
                BequestEffect.planConversions(List.of("bequest", "bequest", "bane"), List.of(candidate("minecraft:zombie",
                        MobCategory.MONSTER.name(), false, false)), KNOWN_IDS, config, true);

        assertEquals(List.of(new BequestEffect.Conversion(0, "bane")), conversions);
    }
}
