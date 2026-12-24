package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-logic tests for {@link MobTier} enum values.
 */
class MobTierTest {

    @Test
    void allTiersHavePositiveSpawnChance() {
        for (MobTier tier : MobTier.values()) {
            assertTrue(tier.spawnChance() > 0,
                    () -> tier + " spawnChance should be positive");
        }
    }

    @Test
    void allTiersHavePositiveHealthMultiplier() {
        for (MobTier tier : MobTier.values()) {
            assertTrue(tier.healthMultiplier() >= 1.0,
                    () -> tier + " healthMultiplier should be >= 1.0");
        }
    }

    @Test
    void allTiersHavePositiveXpMultiplier() {
        for (MobTier tier : MobTier.values()) {
            assertTrue(tier.xpMultiplier() >= 1.0,
                    () -> tier + " xpMultiplier should be >= 1.0");
        }
    }

    @Test
    void allTiersHavePositiveAbilityCount() {
        for (MobTier tier : MobTier.values()) {
            assertTrue(tier.abilityCount() > 0, () -> tier + " abilityCount should be > 0");
        }
    }

    @Test
    void tierOrderIsCinderShadeDoomVoid() {
        MobTier[] values = MobTier.values();
        assertEquals(4, values.length);
        assertEquals(MobTier.CINDER, values[0]);
        assertEquals(MobTier.SHADE, values[1]);
        assertEquals(MobTier.DOOM, values[2]);
        assertEquals(MobTier.VOID, values[3]);
    }

    @Test
    void strongerTiersAreRarer() {
        assertTrue(MobTier.CINDER.spawnChance() > MobTier.SHADE.spawnChance(),
                "CINDER should be more common than SHADE");
        assertTrue(MobTier.SHADE.spawnChance() > MobTier.DOOM.spawnChance(),
                "SHADE should be more common than DOOM");
        assertTrue(MobTier.DOOM.spawnChance() > MobTier.VOID.spawnChance(),
                "DOOM should be more common than VOID");
    }

    @Test
    void strongerTiersHaveMoreAbilities() {
        assertTrue(MobTier.CINDER.abilityCount() <= MobTier.SHADE.abilityCount(),
                "CINDER abilityCount should not exceed SHADE");
        assertTrue(MobTier.SHADE.abilityCount() <= MobTier.DOOM.abilityCount(),
                "SHADE abilityCount should not exceed DOOM");
        assertTrue(MobTier.DOOM.abilityCount() <= MobTier.VOID.abilityCount(),
                "DOOM abilityCount should not exceed VOID");
    }

    @Test
    void strongerTiersHaveHigherHealthMultiplier() {
        assertTrue(MobTier.CINDER.healthMultiplier() < MobTier.SHADE.healthMultiplier(),
                "CINDER healthMultiplier should be less than SHADE");
        assertTrue(MobTier.SHADE.healthMultiplier() < MobTier.DOOM.healthMultiplier(),
                "SHADE healthMultiplier should be less than DOOM");
        assertTrue(MobTier.DOOM.healthMultiplier() < MobTier.VOID.healthMultiplier(),
                "DOOM healthMultiplier should be less than VOID");
    }

    @Test
    void defaultConfigMatchesEnumValues() {
        // Guards the single-source-of-truth contract between MobTier and ModConfig.
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        for (MobTier tier : MobTier.values()) {
            ModConfig.TierConfig config = defaults.forTier(tier);
            assertEquals(tier.spawnChance(), config.spawnChance(),
                    () -> tier + " spawnChance drift");
            assertEquals(tier.abilityCount(), config.abilityCount(),
                    () -> tier + " abilityCount drift");
            assertEquals(tier.healthMultiplier(), config.healthMultiplier(),
                    () -> tier + " healthMultiplier drift");
            assertEquals(tier.xpMultiplier(), config.xpMultiplier(),
                    () -> tier + " xpMultiplier drift");
        }
    }

    @Test
    void configDefaultsAreDerivedFromEnum() {
        ModConfig.Instance defaults = ModConfig.Instance.defaults();
        for (MobTier tier : MobTier.values()) {
            ModConfig.TierConfig expected = new ModConfig.TierConfig(
                    tier.spawnChance(), tier.abilityCount(),
                    tier.healthMultiplier(), tier.xpMultiplier());
            assertEquals(expected, defaults.forTier(tier),
                    () -> "defaults().forTier(" + tier + ") should equal the enum defaults");
        }
    }

    @Test
    void parseKnownTierByNameCaseInsensitivelyAndNullForUnknown() {
        assertEquals(MobTier.CINDER, MobTier.parse("cinder"));
        assertEquals(MobTier.DOOM, MobTier.parse("Doom"));
        assertNull(MobTier.parse("legendary"));
        assertNull(MobTier.parse(null));
    }

    @Test
    void splitCopiesCarryParentTierForXp() {
        // A Split roll resolves its parent Tier through the one extraction —
        // the path LivingEntityMixin uses for XP treatment.
        assertEquals(MobTier.VOID,
                Rolled.tierOf(new Rolled.Split(MobTier.VOID, java.util.List.of("ward"))));
        assertEquals(MobTier.CINDER,
                Rolled.tierOf(new Rolled.Split(MobTier.CINDER, java.util.List.of("ward"))));
    }
}
