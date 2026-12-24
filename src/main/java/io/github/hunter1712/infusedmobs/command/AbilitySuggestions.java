package io.github.hunter1712.infusedmobs.command;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Tab-completion provider for the space-separated ability argument of
 * {@code /infusedmobs summon}. Extracted from the command class so the
 * word-boundary logic stays unit-testable.
 */
public final class AbilitySuggestions {

    private AbilitySuggestions() {}

    /** Suggests ability IDs for the argument at the cursor. */
    public static CompletableFuture<Suggestions> suggest(
            SuggestionsBuilder builder, MinecraftServer server, ServerLevel level) {
        // getStart() is the cursor offset in the full command input;
        // getRemaining() is the text AT/AFTER the cursor. Complete only the
        // text up to the cursor — text after it belongs to later words and
        // must not be treated as the word being typed.
        String input = builder.getInput();
        int start = builder.getStart();
        int cursor = Math.min(start + builder.getRemaining().length(), input.length());

        // Beginning of this argument's value: walk back from the cursor to
        // the previous word boundary (space).
        int argStart = 0;
        for (int i = cursor - 1; i >= 0; i--) {
            if (input.charAt(i) == ' ') {
                argStart = i + 1;
                break;
            }
        }

        // Text from the argument start to the cursor. Keep the trailing
        // space signal so a finished word offers the next unused ability.
        String fullValue = input.substring(argStart, cursor);
        boolean hasTrailingSpace = fullValue.endsWith(" ");
        fullValue = fullValue.trim();

        for (String suggestion : nextWords(fullValue, hasTrailingSpace, AbilityRegistry.getAllAbilityIds())) {
            builder.suggest(suggestion);
        }
        return builder.buildFuture();
    }

    /**
     * Pure word-list logic: given the text typed so far, returns the full
     * suggestion strings to offer (already-picked abilities are skipped).
     * The input is trimmed internally, so callers may pass the raw value.
     */
    static List<String> nextWords(String fullValue, boolean hasTrailingSpace, List<String> allIds) {
        List<String> result = new ArrayList<>();
        fullValue = fullValue.trim();

        // Nothing typed yet — show all abilities
        if (fullValue.isEmpty()) {
            result.addAll(allIds);
            return result;
        }

        List<String> tokens = AbilityParser.words(fullValue);

        // User finished a word and pressed space — suggest the next unused ability.
        // Picked means every completed token, matched case-insensitively like
        // the parser, so "Bane " never re-offers "bane".
        if (hasTrailingSpace) {
            Set<String> picked = lowerTokens(tokens);
            String prefix = fullValue + " ";
            for (String id : allIds) {
                if (!picked.contains(id.toLowerCase(java.util.Locale.ROOT))) {
                    result.add(prefix + id);
                }
            }
            return result;
        }

        // Determine the current word being typed (last segment); already-picked
        // means every token before it. Skipped by token equality — including
        // when a picked id equals the word being typed, so duplicates are
        // never re-suggested.
        int lastSpace = fullValue.lastIndexOf(' ');
        String prefix = lastSpace >= 0 ? fullValue.substring(0, lastSpace + 1) : "";
        String currentWord = lastSpace >= 0 ? fullValue.substring(lastSpace + 1) : fullValue;
        Set<String> picked = lowerTokens(tokens.subList(0, Math.max(0, tokens.size() - 1)));
        String currentLower = currentWord.toLowerCase(java.util.Locale.ROOT);

        // Only suggest when the current segment matches the start of an ability ID
        // (case-insensitively, like the parser — "BA" completes "bane").
        for (String id : allIds) {
            if (picked.contains(id.toLowerCase(java.util.Locale.ROOT))) continue; // already picked
            if (id.toLowerCase(java.util.Locale.ROOT).startsWith(currentLower)) {
                result.add(prefix + id);
            }
        }
        return result;
    }

    /** Lowercased token set — completion matching agrees with the case-insensitive parser. */
    private static Set<String> lowerTokens(List<String> tokens) {
        Set<String> lowered = new HashSet<>(tokens.size());
        for (String token : tokens) lowered.add(token.toLowerCase(java.util.Locale.ROOT));
        return lowered;
    }

    /**
     * Unknown-id message for summon: lists the bad ids, adds a closest-match
     * hint per id when within two edits, then lists every valid id. Behind
     * the suggestion seam so the command never loops over the matcher itself.
     *
     * @param unknown bad ids in input order
     * @param allIds every valid Ability id
     * @return message text, without trailing newline
     */
    public static String formatUnknown(List<String> unknown, List<String> allIds) {
        StringBuilder msg = new StringBuilder();
        msg.append("§cUnknown ability ID(s): ").append(String.join(", ", unknown)).append("\n");
        for (String bad : unknown) {
            String closest = FuzzyMatcher.closest(bad, allIds);
            if (closest != null) {
                msg.append("§eDid you mean §f").append(closest).append("§e?\n");
            }
        }
        msg.append("§7Valid IDs: §f").append(String.join("§7, §f", allIds));
        return msg.toString();
    }
}
