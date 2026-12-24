package io.github.hunter1712.infusedmobs.command;

import io.github.hunter1712.infusedmobs.tier.MobTier;

import net.minecraft.world.entity.MobCategory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import io.github.hunter1712.infusedmobs.test.IsolatedState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-logic tests for {@link InfusedMobsCommand} parsing helpers.
 * <p>
 * Tests register the ids they parse (the shared pool is cleared between
 * tests elsewhere); pool behaviour is covered by {@code AbilityRegistryTest}.
 */
@ExtendWith(IsolatedState.class)
class InfusedMobsCommandTest {

    // ========================================
    // Natural eligibility predicate for /infusedmobs list
    // ========================================

    @Test
    void naturalMonsterIncludesMonstersRegardlessOfSummonability() {
        assertTrue(InfusedMobsCommand.isNaturalMonster(MobCategory.MONSTER));
    }

    @Test
    void naturalMonsterExcludesNonMonsterCategories() {
        assertFalse(InfusedMobsCommand.isNaturalMonster(MobCategory.CREATURE));
        assertFalse(InfusedMobsCommand.isNaturalMonster(MobCategory.AMBIENT));
        assertFalse(InfusedMobsCommand.isNaturalMonster(MobCategory.MISC));
    }

    @Test
    void summonableMonsterExcludesMonstersThatCannotBeSummoned() {
        assertFalse(InfusedMobsCommand.isSummonableMonster(MobCategory.MONSTER, false));
        assertTrue(InfusedMobsCommand.isSummonableMonster(MobCategory.MONSTER, true));
        assertFalse(InfusedMobsCommand.isSummonableMonster(MobCategory.CREATURE, true));
    }

    // ========================================
    // AbilityParser (single parse shape for the summon command)
    // ========================================

    @Test
    void parseAbilitiesNullOrBlankReturnsEmpty() {
        assertTrue(AbilityParser.parse(null).unknown().isEmpty());
        assertTrue(AbilityParser.parse("").unknown().isEmpty());
        assertTrue(AbilityParser.parse("   ").unknown().isEmpty());
    }

    @Test
    void parseAbilitiesCollectsUnknownIdsInOrder() {
        AbilityParser.Parsed parsed = AbilityParser.parse("bane thorns");
        assertTrue(parsed.abilities().isEmpty());
        assertEquals(List.of("bane", "thorns"), parsed.unknown());
    }

    @Test
    void parseAbilitiesDeduplicatesAndIgnoresExtraWhitespace() {
        // Empty pool: both tokens are unknown, deduplicated, order kept.
        AbilityParser.Parsed parsed = AbilityParser.parse("  bane   bane  ");
        assertEquals(List.of("bane"), parsed.unknown());
    }

    @Test
    void parseAbilitiesResolvesRegisteredIdsCaseInsensitively() {
        io.github.hunter1712.infusedmobs.ability.TestAbilities.register(
                "bane", io.github.hunter1712.infusedmobs.ability.TriggerType.HURT);
        io.github.hunter1712.infusedmobs.ability.TestAbilities.register(
                "thorns", io.github.hunter1712.infusedmobs.ability.TriggerType.HURT);

        AbilityParser.Parsed parsed = AbilityParser.parse("BANE thorns Bane");
        assertTrue(parsed.unknown().isEmpty());
        assertEquals(2, parsed.abilities().size());
    }

    // ========================================
    // MobTier.parse (single parse shape for the summon command)
    // ========================================

    @Test
    void parseTierIsCaseInsensitive() {
        assertEquals(MobTier.CINDER, MobTier.parse("cinder"));
        assertEquals(MobTier.SHADE, MobTier.parse("SHADE"));
        assertEquals(MobTier.DOOM, MobTier.parse("DoOm"));
    }

    @Test
    void parseTierReturnsNullForUnknown() {
        assertNull(MobTier.parse("legendary"));
        assertNull(MobTier.parse(""));
        assertNull(MobTier.parse(null));
    }

    // ========================================
    // FuzzyMatcher.closest (typo hints)
    // ========================================

    @Test
    void findClosestPrefersPrefixMatch() {
        assertEquals("bane", FuzzyMatcher.closest("ban", List.of("bane", "ward", "thorns")));
    }

    @Test
    void findClosestFindsCloseTypoWithinDistanceTwo() {
        assertEquals("bane", FuzzyMatcher.closest("bnae", List.of("bane", "ward")));
    }

    @Test
    void findClosestReturnsNullWhenTooFar() {
        assertNull(FuzzyMatcher.closest("xyzzy", List.of("bane", "ward")));
    }

    @Test
    void findClosestReturnsNullForEmptyCandidates() {
        assertNull(FuzzyMatcher.closest("bane", List.of()));
    }

    // ========================================
    // FuzzyMatcher.distance
    // ========================================

    @Test
    void levenshteinBasics() {
        assertEquals(0, FuzzyMatcher.distance("same", "same"));
        assertEquals(3, FuzzyMatcher.distance("", "abc"));
        assertEquals(3, FuzzyMatcher.distance("kitten", "sitting"));
        assertEquals(2, FuzzyMatcher.distance("bane", "bnae"));
    }

    @Test
    void levenshteinHandlesDifferentLengths() {
        assertEquals(2, FuzzyMatcher.distance("ba", "bane"));
    }

    // ========================================
    // Blacklist persistence reply (driven by a ConfigOutcome)
    // ========================================

    @Test
    void successfulWriteKeepsTheHandlersSuccessText() {
        BlacklistEdit.Reply reply = InfusedMobsCommand.persistedReply(
                io.github.hunter1712.infusedmobs.config.ModConfig.ConfigOutcome.OK, "done");

        assertTrue(reply.success());
        assertEquals("done", reply.message());
    }

    @Test
    void failedWriteUsesTheOutcomesOwnWording() {
        BlacklistEdit.Reply reply = InfusedMobsCommand.persistedReply(
                io.github.hunter1712.infusedmobs.config.ModConfig.ConfigOutcome.WRITE_FAILED, "done");

        assertFalse(reply.success());
        assertEquals(io.github.hunter1712.infusedmobs.config.ModConfig.ConfigOutcome.WRITE_FAILED.message(),
                reply.message());
    }
}
