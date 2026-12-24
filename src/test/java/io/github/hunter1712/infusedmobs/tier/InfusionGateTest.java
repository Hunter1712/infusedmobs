package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.ModConfig;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Protocol tests for {@link InfusionGate} (spec 030).
 * <p>
 * Covers the pure Gamerule Gate + World Blacklist decision per dimension
 * (blacklist dominates, otherwise the per-save gamerule decides) and the
 * application protocol at its seam: gated fire silence, DEATH
 * cleanup-always dispatch, and the removal-only ungate refresh condition.
 * No Minecraft bootstrap needed.
 */
class InfusionGateTest {

    // ========================================
    // status — blacklist + enabled rule → Status
    // ========================================

    @Test
    void activeWhenNotBlacklistedAndRuleOn() {
        assertEquals(InfusionGate.Status.ACTIVE,
                InfusionGate.status(false, true));
    }

    @Test
    void blacklistedWinsRegardlessOfRule() {
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(true, true));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(true, false));
    }

    @Test
    void ruleOffDisablesWhenNotBlacklisted() {
        assertEquals(InfusionGate.Status.RULE_DISABLED,
                InfusionGate.status(false, false));
    }

    @Test
    void worldBlacklistBlocksOnlyListedDimensions() {
        // World Blacklist is per-dimension (CONTEXT.md: World Blacklist); Gamerule Gate is per-world (CONTEXT.md: Gamerule Gate).
        // Nether-only (blacklist overworld+end) is one example; logic is generic for any dimension id, including modded.
        var vanillaCfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld", "minecraft:the_end"));

        assertTrue(vanillaCfg.isWorldBlacklisted("minecraft:overworld"));
        assertTrue(vanillaCfg.isWorldBlacklisted("minecraft:the_end"));
        assertTrue(!vanillaCfg.isWorldBlacklisted("minecraft:the_nether"));

        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(vanillaCfg.isWorldBlacklisted("minecraft:overworld"), true));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(vanillaCfg.isWorldBlacklisted("minecraft:the_end"), true));
        assertEquals(InfusionGate.Status.ACTIVE,
                InfusionGate.status(vanillaCfg.isWorldBlacklisted("minecraft:the_nether"), true));

        // Modded dimension: same per-dimension semantics (e.g. twilightforest, aether)
        var moddedCfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("twilightforest:twilight_forest"));
        assertTrue(moddedCfg.isWorldBlacklisted("twilightforest:twilight_forest"));
        assertTrue(!moddedCfg.isWorldBlacklisted("minecraft:overworld"));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(moddedCfg.isWorldBlacklisted("twilightforest:twilight_forest"), true));
        assertEquals(InfusionGate.Status.ACTIVE,
                InfusionGate.status(moddedCfg.isWorldBlacklisted("minecraft:overworld"), true));
        assertEquals(InfusionGate.Status.ACTIVE,
                InfusionGate.status(moddedCfg.isWorldBlacklisted("aether:the_aether"), true));
    }

    @Test
    void worldBlacklistDominatesRegardlessOfGamerule() {
        // World Blacklist (per-dimension) dominates even if Gamerule Gate (per-world) is true (spec story 12)
        var cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld", "twilightforest:twilight_forest"));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(cfg.isWorldBlacklisted("minecraft:overworld"), true));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(cfg.isWorldBlacklisted("minecraft:overworld"), false));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(cfg.isWorldBlacklisted("twilightforest:twilight_forest"), true));
        assertEquals(InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.status(cfg.isWorldBlacklisted("twilightforest:twilight_forest"), true));
    }

    @Test
    void gameruleGateOffDisablesAllNonBlacklistedDimensions() {        // Gamerule Gate is per-world (not per-dimension); when off, any non-blacklisted dimension is RULE_DISABLED (spec story 11: !blacklisted && gamerule)
        var cfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld", "minecraft:the_end"));
        assertEquals(InfusionGate.Status.RULE_DISABLED,
                InfusionGate.status(cfg.isWorldBlacklisted("minecraft:the_nether"), false));
        var moddedCfg = ModConfig.Instance.defaults()
                .withWorldBlacklist(List.of("minecraft:overworld"));
        assertEquals(InfusionGate.Status.RULE_DISABLED,
                InfusionGate.status(moddedCfg.isWorldBlacklisted("twilightforest:twilight_forest"), false));
        assertEquals(InfusionGate.Status.RULE_DISABLED,
                InfusionGate.status(moddedCfg.isWorldBlacklisted("aether:the_aether"), false));
    }

    // ========================================
    // summon refusal messages — one seam for the command
    // ========================================

    @Test
    void activeStatusHasNoRefusalMessage() {
        assertTrue(InfusionGate.refusalMessage(
                InfusionGate.Status.ACTIVE, "minecraft:overworld").isEmpty());
    }

    @Test
    void blacklistedMessageNamesWorldAndFix() {
        assertEquals("§cThis world is on the infused-mobs blacklist. "
                + "Remove it with §f/infusedmobs world remove minecraft:overworld§c to summon here.",
                InfusionGate.refusalMessage(
                        InfusionGate.Status.WORLD_BLACKLISTED, "minecraft:overworld").orElseThrow());
    }

    // ========================================
    // Gate application protocol — fire, death dispatch, ungate refresh
    // ========================================

    @Test
    void gatedFireRunsNothing() {
        AtomicBoolean ran = new AtomicBoolean(false);

        InfusionGate.fireIfActive(false, () -> ran.set(true));

        assertFalse(ran.get(), "gated HURT/TICK firing must stay silent");
    }

    @Test
    void activeFireRunsOnce() {
        AtomicBoolean ran = new AtomicBoolean(false);

        InfusionGate.fireIfActive(true, () -> ran.set(true));

        assertTrue(ran.get(), "active HURT/TICK firing must run");
    }

    @Test
    void gatedOffDeathSkipsFireButStillCleansUp() {
        List<String> calls = new ArrayList<>();

        InfusionGate.dispatchDeath(false,
                () -> calls.add("fire"),
                () -> calls.add("cleanup"));

        assertEquals(List.of("cleanup"), calls,
                "a gated-off death must not leak its tracked roll");
    }

    @Test
    void activeDeathFiresBeforeCleanup() {
        List<String> calls = new ArrayList<>();

        InfusionGate.dispatchDeath(true,
                () -> calls.add("fire"),
                () -> calls.add("cleanup"));

        assertEquals(List.of("fire", "cleanup"), calls);
    }

    @Test
    void throwingDeathFireStillCleansUpAndPropagates() {
        List<String> calls = new ArrayList<>();

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                InfusionGate.dispatchDeath(true,
                        () -> {
                            calls.add("fire");
                            throw new RuntimeException("boom");
                        },
                        () -> calls.add("cleanup")));

        assertEquals("boom", thrown.getMessage());
        assertEquals(List.of("fire", "cleanup"), calls,
                "a throwing DEATH effect must not skip tracking cleanup");
    }

    @Test
    void nestedDeathIsQueuedUntilOuterDispatchCompletes() {
        List<String> calls = new ArrayList<>();

        InfusionGate.dispatchDeath(true,
                () -> {
                    calls.add("fire-outer-start");
                    // A domino: this death happens inside the outer fire.
                    InfusionGate.dispatchDeath(true,
                            () -> calls.add("fire-inner"),
                            () -> calls.add("cleanup-inner"));
                    calls.add("fire-outer-end");
                },
                () -> calls.add("cleanup-outer"));

        assertEquals(List.of("fire-outer-start", "fire-outer-end", "cleanup-outer",
                        "fire-inner", "cleanup-inner"), calls,
                "a nested death must queue and fire only after the outer unit completes");
    }

    @Test
    void queuedDeathsStillDrainWhenOuterFireThrows() {
        List<String> calls = new ArrayList<>();

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                InfusionGate.dispatchDeath(true,
                        () -> {
                            InfusionGate.dispatchDeath(true,
                                    () -> calls.add("fire-inner"),
                                    () -> calls.add("cleanup-inner"));
                            throw new RuntimeException("boom");
                        },
                        () -> calls.add("cleanup-outer")));

        assertEquals("boom", thrown.getMessage());
        assertEquals(List.of("cleanup-outer", "fire-inner", "cleanup-inner"), calls,
                "queued deaths must not be stranded by a throwing outer effect");
    }

    @Test
    void gatedNestedDeathSkipsFireButStillCleansUpWhenDrained() {
        List<String> calls = new ArrayList<>();

        InfusionGate.dispatchDeath(true,
                () -> InfusionGate.dispatchDeath(false,
                        () -> calls.add("fire-inner"),
                        () -> calls.add("cleanup-inner")),
                () -> calls.add("cleanup-outer"));

        assertEquals(List.of("cleanup-outer", "cleanup-inner"), calls);
    }

    @Test
    void secondQueuedFailureIsSuppressedOntoFirst() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second");
        List<String> calls = new ArrayList<>();

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                InfusionGate.dispatchDeath(true,
                        () -> {
                            InfusionGate.dispatchDeath(true,
                                    () -> { calls.add("fire-inner"); throw second; },
                                    () -> calls.add("cleanup-inner"));
                            throw first;
                        },
                        () -> calls.add("cleanup-outer")));

        assertEquals("first", thrown.getMessage());
        assertEquals(1, thrown.getSuppressed().length,
                "later queued failures must ride as suppressed, never vanish");
        assertEquals("second", thrown.getSuppressed()[0].getMessage());
        assertEquals(List.of("cleanup-outer", "fire-inner", "cleanup-inner"), calls);
    }

    @Test
    void deathBudgetCapsOneDispatchAndDefersTheRest() {
        // 40 nested dominoes: the outer dispatch resolves at most the budget
        // (32 units including the outer itself) inline; the rest stay queued
        // for the next tick's drain.
        List<String> calls = new ArrayList<>();
        InfusionGate.dispatchDeath(true,
                () -> {
                    calls.add("outer");
                    for (int i = 0; i < 40; i++) {
                        int n = i;
                        InfusionGate.dispatchDeath(true,
                                () -> calls.add("inner-" + n),
                                () -> calls.add("cleanup-" + n));
                    }
                },
                () -> calls.add("cleanup-outer"));

        int inlineFires = (int) calls.stream().filter(c -> c.startsWith("inner-")).count();
        assertEquals(31, inlineFires,
                "one dispatch must cap inline death work at the budget (outer counts)");
        assertEquals(9, InfusionGate.queuedDeathCountForTests(),
                "the remainder queues for the next tick instead of stalling this one");

        InfusionGate.drainQueuedDeathsForTests();
        assertEquals(0, InfusionGate.queuedDeathCountForTests());
        assertEquals(40, calls.stream().filter(c -> c.startsWith("inner-")).count());
    }

    @Test
    void blacklistRemovalRefreshIsRemovalOnly() {
        // The historical ungate-refresh regression pin: no entry removed →
        // no refresh pathway taken (a null server would fail inside a
        // refresh, so completing silently proves the guard fired).
        InfusionGate.refreshAfterBlacklistRemoval(null, false);
    }

    @Test
    void ruleDisabledMessageNamesGameruleFix() {
        assertEquals("§cInfused mobs are disabled in this world. "
                + "Enable them with §f/gamerule infusedmobs:enabled true§c.",
                InfusionGate.refusalMessage(
                        InfusionGate.Status.RULE_DISABLED, "minecraft:the_nether").orElseThrow());
    }
}
