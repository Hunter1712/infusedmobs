package io.github.hunter1712.infusedmobs.command;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-logic tests for {@link AbilitySuggestions#nextWords} — the
 * word-boundary completion logic behind the summon ability argument.
 */
class AbilitySuggestionsTest {

    private static final List<String> IDS = List.of("bane", "chill", "ward", "rupture");

    @Test
    void emptyInputSuggestsAllIds() {
        assertEquals(IDS, AbilitySuggestions.nextWords("", false, IDS));
    }

    @Test
    void trailingSpaceSuggestsUnusedIdsWithPrefix() {
        List<String> result = AbilitySuggestions.nextWords("bane ", true, IDS);
        assertEquals(List.of("bane chill", "bane ward", "bane rupture"), result);
    }

    @Test
    void partialWordSuggestsOnlyMatchingIds() {
        List<String> result = AbilitySuggestions.nextWords("ba", false, IDS);
        assertEquals(List.of("bane"), result);
    }

    @Test
    void secondWordFiltersAgainstAlreadyPicked() {
        List<String> result = AbilitySuggestions.nextWords("bane ru", false, IDS);
        assertEquals(List.of("bane rupture"), result);
    }

    @Test
    void noMatchesYieldsEmpty() {
        assertTrue(AbilitySuggestions.nextWords("zzz", false, IDS).isEmpty());
    }

    @Test
    void trailingSpaceMatchesByTokenNotSubstring() {
        List<String> ids = List.of("bane", "an", "ward");

        List<String> result = AbilitySuggestions.nextWords("bane ", true, ids);

        assertEquals(List.of("bane an", "bane ward"), result);
    }

    @Test
    void partialWordSuggestsExactTokenEvenWhenSubstringOfPicked() {
        List<String> ids = List.of("bane", "an");

        List<String> result = AbilitySuggestions.nextWords("bane an", false, ids);

        assertEquals(List.of("bane an"), result);
    }

    @Test
    void exactDuplicateWordIsNeverResuggested() {
        // "bane" already picked; typing "bane" again must not re-suggest it —
        // skipped by token equality even when the picked id equals the word.
        assertTrue(AbilitySuggestions.nextWords("bane bane", false, IDS).isEmpty());
    }

    @Test
    void singleExactWordStillSuggestsItself() {
        // First word being typed is not yet picked — exact match suggests itself.
        assertEquals(List.of("bane"), AbilitySuggestions.nextWords("bane", false, IDS));
    }

    @Test
    void pickedPrefixIsNotResuggested() {
        // "bane" picked; typing "b" must not offer "bane" again.
        assertTrue(AbilitySuggestions.nextWords("bane b", false, IDS).isEmpty());
    }

    @Test
    void uppercasePartialWordStillSuggests() {
        assertEquals(List.of("bane"), AbilitySuggestions.nextWords("BA", false, IDS));
    }

    @Test
    void uppercasePickedWordIsNotResuggested() {
        // Parser is case-insensitive; completion must agree.
        assertTrue(AbilitySuggestions.nextWords("Bane ", true, IDS)
                .stream().noneMatch(s -> s.endsWith("bane")));
    }

    @Test
    void suggestCompletesAtCursorNotAfterIt() {
        // Cursor mid-word: "ba|ne thorns" — completing at the cursor offers
        // "bane", not a suggestion for the word after it. The shared pool is
        // cleared by test isolation, so register the ids first.
        io.github.hunter1712.infusedmobs.ability.TestAbilities.register(
                "bane", io.github.hunter1712.infusedmobs.ability.TriggerType.HURT);
        io.github.hunter1712.infusedmobs.ability.TestAbilities.register(
                "thorns", io.github.hunter1712.infusedmobs.ability.TriggerType.HURT);
        com.mojang.brigadier.suggestion.SuggestionsBuilder builder =
                new com.mojang.brigadier.suggestion.SuggestionsBuilder("ba", 2);
        var future = AbilitySuggestions.suggest(builder, null, null);
        var suggestions = future.join();
        assertTrue(suggestions.getList().stream()
                        .anyMatch(s -> s.getText().equals("bane")),
                "mid-cursor completion must offer bane: " + suggestions.getList());
    }

    // ========================================
    // Unknown-id message — one seam for the command
    // ========================================

    @Test
    void unknownMessageListsIdsAndValidIds() {
        String message = AbilitySuggestions.formatUnknown(List.of("ban"), IDS);

        assertTrue(message.startsWith("§cUnknown ability ID(s): ban\n"));
        assertTrue(message.contains("§7Valid IDs: §f"));
        for (String id : IDS) {
            assertTrue(message.contains(id));
        }
    }

    @Test
    void unknownMessageHintsClosestMatch() {
        String message = AbilitySuggestions.formatUnknown(List.of("ban"), IDS);

        assertTrue(message.contains("§eDid you mean §fbane§e?"));
    }

    @Test
    void unknownMessageWithoutCloseMatchHasNoHint() {
        String message = AbilitySuggestions.formatUnknown(List.of("zzz"), IDS);

        assertTrue(message.startsWith("§cUnknown ability ID(s): zzz\n"));
        assertTrue(!message.contains("Did you mean"));
    }
}
