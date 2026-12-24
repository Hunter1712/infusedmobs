package io.github.hunter1712.infusedmobs.command;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Pure-logic tests for the typo-hint matcher behind unknown Ability ids. */
class FuzzyMatcherTest {

    @Test
    void exactPrefixWinsImmediately() {
        assertEquals("bane", FuzzyMatcher.closest("ban", List.of("bane", "ward", "thorns")));
    }

    @Test
    void closeTypoWithinTwoEditsMatches() {
        assertEquals("bane", FuzzyMatcher.closest("baen", List.of("bane", "ward", "thorns")));
    }

    @Test
    void distantInputMatchesNothing() {
        assertNull(FuzzyMatcher.closest("zzzzzz", List.of("bane", "ward", "thorns")));
        assertNull(FuzzyMatcher.closest(null, List.of("bane")));
        assertNull(FuzzyMatcher.closest("bane", List.of()));
    }

    @Test
    void emptyInputMatchesNothing() {
        assertNull(FuzzyMatcher.closest("", List.of("bane", "ward")));
        assertNull(FuzzyMatcher.closest("   ", List.of("bane", "ward")));
    }
}
