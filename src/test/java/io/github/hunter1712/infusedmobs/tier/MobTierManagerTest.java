package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;

import net.minecraft.world.entity.Entity;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * First Evaluation outcomes through the {@link FirstEvaluation} interface:
 * judged-once permanence, stamp migration, summon-over-blacklist restore,
 * split-copy inheritance, removal per reason, dimension-change carry, and
 * both query semantics — with stand-in stores, no Minecraft bootstrap.
 */
class MobTierManagerTest {

    private static final Rolled.Tiered LIVE = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));
    private static final Rolled.Nothing LEGACY_PLAIN = new Rolled.Nothing();

    private static FirstEvaluation evaluationWith(Rolled live, UUID id) {
        InfusedRegistry registry = new InfusedRegistry();
        if (live != null) registry.put(id, live);
        return new FirstEvaluation(registry);
    }

    private static FirstEvaluation.Input input(UUID id, Rolled persisted, boolean stamped,
                                               boolean blacklisted, boolean monster,
                                               InfusionGate.Status gate, double roll,
                                               ModConfig.Instance config,
                                               ToIntFunction<AbilityRegistry.Recipient> eligibleCounts) {
        return new FirstEvaluation.Input(id, persisted, stamped, blacklisted, monster, gate,
                "minecraft:overworld", () -> roll, config, eligibleCounts,
                (tier, count, cfg) -> List.of());
    }

    private static FirstEvaluation.Input input(UUID id, Rolled persisted, boolean blacklisted,
                                               InfusionGate.Status gate, boolean monster) {
        return input(id, persisted, false, blacklisted, monster, gate, 0.0,
                ModConfig.Instance.defaults(), recipient -> 99);
    }

    // ---- needsEvaluation — the cheap skip for unrolled non-monsters ----

    @Test
    void unrolledNonMonsterNeedsNoEvaluation() {
        assertFalse(MobTierManager.needsEvaluation(null, null, false, false));
    }

    @Test
    void freshMonsterNeedsEvaluation() {
        assertTrue(MobTierManager.needsEvaluation(null, null, false, true));
    }

    @Test
    void stampedMobNeedsEvaluation() {
        assertTrue(MobTierManager.needsEvaluation(null, null, true, false));
    }

    @Test
    void liveOrPersistedRollNeedsEvaluation() {
        assertTrue(MobTierManager.needsEvaluation(LIVE, null, false, false));
        assertTrue(MobTierManager.needsEvaluation(null, LIVE, false, false));
        assertTrue(MobTierManager.needsEvaluation(null, LEGACY_PLAIN, false, false));
    }

    private static FirstEvaluation.Judgement decide(Rolled live, Rolled persisted,
                                                    boolean blacklisted,
                                                    InfusionGate.Status gate,
                                                    boolean monster) {
        UUID id = UUID.randomUUID();
        return evaluationWith(live, id).evaluate(input(id, persisted, blacklisted, gate, monster));
    }

    // ========================================
    // Tier roll — fresh monster in an active, unblocked level
    // ========================================

    private static MobTier rolledTier(double roll, ModConfig.Instance config) {
        UUID id = UUID.randomUUID();
        FirstEvaluation.Input facts = input(id, null, false, false, true,
                InfusionGate.Status.ACTIVE, roll, config, recipient -> 99);
        // Full draw: honour the requested count so interval tests measure the
        // roll itself, not the short-drawer degrade.
        FirstEvaluation.Input fullDraw = new FirstEvaluation.Input(
                facts.uuid(), facts.persisted(), facts.stamped(), facts.blacklisted(),
                facts.monster(), facts.gate(), facts.dimensionId(), facts.roll(),
                facts.config(), facts.eligibleCounts(),
                (tier, count, cfg) -> {
                    List<io.github.hunter1712.infusedmobs.ability.Ability> abilities = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        abilities.add(new io.github.hunter1712.infusedmobs.ability.Ability(
                                "filler-" + i, "Filler", io.github.hunter1712.infusedmobs.ability.TriggerType.TICK,
                                (mob, target, damage) -> {}));
                    }
                    return abilities;
                });
        return evaluationWith(null, id).evaluate(fullDraw).tier();
    }

    @Test
    void tierRollFollowsDefaultIntervals() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        assertEquals(MobTier.VOID, rolledTier(0.01, config));
        assertEquals(MobTier.DOOM, rolledTier(0.05, config));
        assertEquals(MobTier.SHADE, rolledTier(0.1, config));
        assertEquals(MobTier.CINDER, rolledTier(0.3, config));
        assertNull(rolledTier(0.9, config));
    }

    @Test
    void tierRollIntervalBoundaries() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        // Void [0,0.025), Doom [0.025,0.075), Shade [0.075,0.175), Cinder [0.175,0.375), nothing [0.375,1).
        // Probes sit a hair inside each interval — exact decimal edges can land
        // within one double ulp of the accumulated sums and flip buckets.
        assertEquals(MobTier.DOOM, rolledTier(0.025001, config));
        assertEquals(MobTier.SHADE, rolledTier(0.075001, config));
        assertEquals(MobTier.CINDER, rolledTier(0.175001, config));
        assertNull(rolledTier(0.375001, config));
    }

    @Test
    void tierRollZeroChancesRollNothing() {
        var zeroTier = new ModConfig.TierConfig(0.0, 1, 1.0, 1.0);
        ModConfig.Instance config = ModConfig.Instance.defaults().toBuilder()
                .cinder(zeroTier).shade(zeroTier).doom(zeroTier).voidTier(zeroTier).build();

        assertNull(rolledTier(0.0, config));
        assertNull(rolledTier(0.5, config));
    }

    @Test
    void tierRollEffectiveSharesMatchContractByEnumeration() {
        ModConfig.Instance config = ModConfig.Instance.defaults();
        int voidTier = 0;
        int doom = 0;
        int shade = 0;
        int cinder = 0;
        int nothing = 0;
        int buckets = 1000;
        for (int i = 0; i < buckets; i++) {
            double roll = (i + 0.5) / buckets;
            MobTier tier = rolledTier(roll, config);
            if (tier == MobTier.VOID) voidTier++;
            else if (tier == MobTier.DOOM) doom++;
            else if (tier == MobTier.SHADE) shade++;
            else if (tier == MobTier.CINDER) cinder++;
            else nothing++;
        }
        assertEquals(25, voidTier, "Void effective share drifted from 2.5%");
        assertEquals(50, doom, "Doom effective share drifted from 5%");
        assertEquals(100, shade, "Shade effective share drifted from 10%");
        assertEquals(200, cinder, "Cinder effective share drifted from 20%");
        assertEquals(625, nothing, "Nothing share drifted from 62.5%");
    }

    /** All tiers at 10% each with the given dimension chance multiplier. */
    private static ModConfig.Instance tenPercentTiers(double multiplier) {
        var tier = new ModConfig.TierConfig(0.1, 1, 1.0, 1.0);
        return ModConfig.Instance.defaults().toBuilder()
                .cinder(tier).shade(tier).doom(tier).voidTier(tier)
                .worldChanceMultipliers(Map.of("minecraft:overworld", multiplier))
                .build();
    }

    @Test
    void chanceMultiplierScalesTotalRateAndKeepsTierRatios() {
        // 0.5 halves the 40% total to 20%: intervals 5% / 5% / 5% / 5%.
        ModConfig.Instance halved = tenPercentTiers(0.5);
        assertEquals(MobTier.VOID, rolledTier(0.04, halved));
        assertEquals(MobTier.DOOM, rolledTier(0.07, halved));
        assertEquals(MobTier.SHADE, rolledTier(0.12, halved));
        assertEquals(MobTier.CINDER, rolledTier(0.18, halved));
        assertNull(rolledTier(0.21, halved));

        // 2.0 doubles it to 80%.
        assertEquals(MobTier.CINDER, rolledTier(0.7, tenPercentTiers(2.0)));
    }

    @Test
    void chanceMultiplierCapsScaledTotalAtHundredPercent() {
        // 10× of a 40% total would be 400% — renormalised to 100%, ratios intact.
        ModConfig.Instance config = tenPercentTiers(10.0);
        assertEquals(MobTier.VOID, rolledTier(0.2, config));
        assertEquals(MobTier.DOOM, rolledTier(0.4, config));
        assertEquals(MobTier.SHADE, rolledTier(0.6, config));
        assertEquals(MobTier.CINDER, rolledTier(0.9, config));
    }

    @Test
    void chanceMultiplierZeroRollsNothing() {
        assertNull(rolledTier(0.0, tenPercentTiers(0.0)));
        assertNull(rolledTier(0.5, tenPercentTiers(0.0)));
    }

    // ========================================
    // First Evaluation — carry + gate ordering outcomes
    // ========================================

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenBlacklisted() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, null, true, InfusionGate.Status.ACTIVE, true);

        assertTrue(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenGatedOff() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, null, false, InfusionGate.Status.RULE_DISABLED, true);

        assertTrue(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void matchingLiveAndPersistedRollsAreNotCarried() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void blacklistedFreshMonsterStampsPlainWithoutCarrying() {
        FirstEvaluation.Judgement judgement = decide(
                null, null, true, InfusionGate.Status.ACTIVE, true);

        assertFalse(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.STAMP_PLAIN, judgement.action());
    }

    @Test
    void gatedFreshMonsterStampsPlain() {
        for (InfusionGate.Status gate : List.of(
                InfusionGate.Status.WORLD_BLACKLISTED, InfusionGate.Status.RULE_DISABLED)) {
            FirstEvaluation.Judgement judgement = decide(null, null, false, gate, true);

            assertFalse(judgement.carryLive());
            assertEquals(FirstEvaluation.Action.STAMP_PLAIN, judgement.action(),
                    "first sighting while gated must be plain forever: " + gate);
        }
    }

    @Test
    void gatedLevelRestoresPersistedRollQuietly() {
        // A mob that chunk-loads while gated must still register its roll
        // (silently — triggers check the gate at fire time), or carrying it
        // onward to an active level would re-roll it and stack its health.
        FirstEvaluation.Judgement judgement = decide(
                null, LIVE, false, InfusionGate.Status.RULE_DISABLED, true);

        assertFalse(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.RESTORE_QUIET, judgement.action());
        assertTrue(judgement.action().register());
        assertFalse(judgement.action().applyStats());
    }

    @Test
    void activeLevelRestoresPersistedRollWithoutApplyingStats() {
        FirstEvaluation.Judgement judgement = decide(
                null, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.RESTORE, judgement.action());
        assertTrue(judgement.action().register());
        assertFalse(judgement.action().applyStats());
    }

    @Test
    void activeLevelWithNoStateRollsFreshMonster() {
        FirstEvaluation.Judgement judgement = decide(
                null, null, false, InfusionGate.Status.ACTIVE, true);

        assertEquals(FirstEvaluation.Action.ROLL, judgement.action());
    }

    @Test
    void liveRollEnteringGatedLevelStaysLive() {
        // Dropping live state here made a later hop to an active level
        // re-roll the mob. The gate is enforced at fire time instead.
        FirstEvaluation.Judgement gated = decide(
                LIVE, null, false, InfusionGate.Status.WORLD_BLACKLISTED, true);
        FirstEvaluation.Judgement blacklisted = decide(
                LIVE, null, true, InfusionGate.Status.ACTIVE, true);

        assertEquals(FirstEvaluation.Action.SKIP, gated.action());
        assertEquals(FirstEvaluation.Action.SKIP, blacklisted.action(),
                "a live roll (e.g. from summon) must survive the blacklist check on load");
    }

    @Test
    void blacklistedPersistedRollStillRestores() {
        // The Mob Blacklist gates fresh natural rolls only — a roll that
        // already exists (summon bypass, or blacklisted after rolling)
        // restores like the MONSTER category gate lets passive rolls restore.
        FirstEvaluation.Judgement judgement = decide(
                null, LIVE, true, InfusionGate.Status.ACTIVE, true);

        assertEquals(FirstEvaluation.Action.RESTORE, judgement.action());
    }

    @Test
    void liveRollInActiveLevelStaysLive() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void passiveMobWithSavedRollStillRestores() {
        FirstEvaluation.Judgement tiered = decide(
                null, LIVE, false, InfusionGate.Status.ACTIVE, false);
        FirstEvaluation.Judgement split = decide(
                null, new Rolled.Split(List.of("bane")), false, InfusionGate.Status.ACTIVE, false);

        assertEquals(FirstEvaluation.Action.RESTORE, tiered.action(),
                "summoned passive mob must restore its saved roll on reload");
        assertEquals(FirstEvaluation.Action.RESTORE, split.action());
    }

    @Test
    void passiveMobNeverRollsOrStampsFresh() {
        assertEquals(FirstEvaluation.Action.SKIP,
                decide(null, null, false, InfusionGate.Status.ACTIVE, false).action());
        assertEquals(FirstEvaluation.Action.SKIP,
                decide(null, null, true, InfusionGate.Status.ACTIVE, false).action(),
                "blacklisted fresh passive mob must not be stamped");
        for (InfusionGate.Status gate : List.of(
                InfusionGate.Status.WORLD_BLACKLISTED, InfusionGate.Status.RULE_DISABLED)) {
            assertEquals(FirstEvaluation.Action.SKIP,
                    decide(null, null, false, gate, false).action(),
                    "gated fresh passive mob must not be stamped: " + gate);
        }
    }

    @Test
    void passiveMobWithLiveRollStaysTracked() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void plainStampShortCircuitsEvaluationBeforeAnyRoll() {
        // Even in an active unblocked level where a fresh monster would
        // ROLL, an existing plain stamp skips with no carry or re-roll.
        UUID id = UUID.randomUUID();
        FirstEvaluation evaluation = evaluationWith(null, id);
        FirstEvaluation.Judgement active = evaluation.evaluate(input(
                id, null, true, false, true, InfusionGate.Status.ACTIVE, 0.0,
                ModConfig.Instance.defaults(), recipient -> 99));

        assertFalse(active.carryLive());
        assertEquals(FirstEvaluation.Action.SKIP, active.action());

        FirstEvaluation.Judgement gated = evaluation.evaluate(input(
                id, null, true, false, true, InfusionGate.Status.WORLD_BLACKLISTED, 0.0,
                ModConfig.Instance.defaults(), recipient -> 99));
        assertEquals(FirstEvaluation.Action.SKIP, gated.action());
    }

    @Test
    void stampedMobWithStaleLegacyPlainEntryStaysPlainAndCleansUp() {
        // A crash between writing the stamp and dropping the legacy central
        // entry must not leave that entry behind, and must never re-roll.
        UUID id = UUID.randomUUID();
        FirstEvaluation.Judgement judgement = evaluationWith(null, id).evaluate(input(
                id, LEGACY_PLAIN, true, false, true, InfusionGate.Status.ACTIVE, 0.0,
                ModConfig.Instance.defaults(), recipient -> 99));

        assertFalse(judgement.carryLive());
        assertEquals(FirstEvaluation.Action.STAMP_PLAIN, judgement.action());
    }

    @Test
    void legacyPersistedPlainMigratesToStampInsteadOfRerolling() {
        // Older saves stored plain outcomes centrally as Rolled.Nothing.
        // On first load under the stamp design the mob gets stamped and the
        // central entry is cleared; it must never be rolled again.
        for (InfusionGate.Status gate : List.of(
                InfusionGate.Status.ACTIVE,
                InfusionGate.Status.WORLD_BLACKLISTED,
                InfusionGate.Status.RULE_DISABLED)) {
            FirstEvaluation.Judgement judgement = decide(null, LEGACY_PLAIN, false, gate, true);

            assertFalse(judgement.carryLive());
            assertEquals(FirstEvaluation.Action.STAMP_PLAIN, judgement.action(),
                    "legacy plain entry must migrate to a stamp: " + gate);
        }
    }

    @Test
    void legacyPersistedPlainNeverStampsNonMonster() {
        FirstEvaluation.Judgement judgement = decide(
                null, LEGACY_PLAIN, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(FirstEvaluation.Action.SKIP, judgement.action());
    }

    @Test
    void stampedMobWithPoweredPersistedRollRestoresAndClearsStamp() {
        // Legacy adoption can write a powered attachment onto a stamped mob;
        // the powered roll must win and the stamp clear, never SKIP forever.
        UUID id = UUID.randomUUID();
        FirstEvaluation.Judgement judgement = evaluationWith(null, id).evaluate(input(
                id, LIVE, true, false, true, InfusionGate.Status.ACTIVE, 0.0,
                ModConfig.Instance.defaults(), recipient -> 99));

        assertTrue(judgement.action().register(),
                "powered persisted roll must restore over a stale stamp");
        assertEquals(FirstEvaluation.Action.RESTORE, judgement.action());
    }

    @Test
    void freshRollWithShortDrawerDegradesToPlain() {
        // The test drawer returns an empty list even when recall is asked for
        // more; the judgement must not mint an under-filled Tiered roll.
        UUID id = UUID.randomUUID();
        ModConfig.Instance config = ModConfig.Instance.defaults().toBuilder()
                .doom(new ModConfig.TierConfig(1.0, 3, 3.0, 3.0))
                .shade(new ModConfig.TierConfig(0.0, 2, 2.0, 2.0))
                .cinder(new ModConfig.TierConfig(0.0, 1, 1.0, 1.0))
                .voidTier(new ModConfig.TierConfig(0.0, 4, 4.0, 4.0))
                .build();
        // roll 0.0 hits the first interval with a positive chance: Doom at 1.0.
        FirstEvaluation.Judgement judgement = evaluationWith(null, id).evaluate(input(
                id, null, false, false, true, InfusionGate.Status.ACTIVE, 0.0,
                config, recipient -> 99));

        assertEquals(FirstEvaluation.Action.ROLL, judgement.action());
        assertNull(judgement.rolled(),
                "under-filled draw must not store a Tiered roll");
    }

    @Test
    void liveRollOverridesLegacyPlainEntry() {
        FirstEvaluation.Judgement judgement = decide(
                LIVE, LEGACY_PLAIN, false, InfusionGate.Status.ACTIVE, true);

        assertTrue(judgement.carryLive(),
                "powered live roll must carry over a stale legacy plain entry");
        assertEquals(FirstEvaluation.Action.SKIP, judgement.action(),
                "legacy plain must never displace a powered live roll");
    }

    // ========================================
    // Roll queries — live-with-fallback vs live-only semantics
    // ========================================

    @Test
    void fallbackQueryPrefersLiveState() {
        UUID id = UUID.randomUUID();
        FirstEvaluation evaluation = evaluationWith(LIVE, id);

        assertEquals(LIVE, evaluation.rollWithPersistedFallback(id,
                new Rolled.Tiered(MobTier.DOOM, List.of("chill"))));
        assertEquals(LIVE, evaluation.liveRoll(id));
    }

    @Test
    void fallbackQueryFallsBackToPersistedWhenLiveIsMissing() {
        UUID id = UUID.randomUUID();
        FirstEvaluation evaluation = evaluationWith(null, id);
        Rolled split = new Rolled.Split(List.of("ward"));

        assertEquals(split, evaluation.rollWithPersistedFallback(id, split));
        assertEquals(LIVE, evaluation.rollWithPersistedFallback(id, LIVE));
        assertNull(evaluation.liveRoll(id),
                "live-only stays empty for a mob that only persisted state knows");
    }

    @Test
    void queriesAreNullWhenNeitherStoreKnowsTheMob() {
        UUID id = UUID.randomUUID();
        FirstEvaluation evaluation = evaluationWith(null, id);

        assertNull(evaluation.rollWithPersistedFallback(id, null));
        assertNull(evaluation.liveRoll(id));
    }

    // ========================================
    // Removal — reason → live + persisted through the module
    // ========================================

    @Test
    void despawnClearsBothStoresThroughTheModule() {
        InfusedRegistry live = new InfusedRegistry();
        UUID id = UUID.randomUUID();
        live.put(id, new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        List<UUID> persistedCleared = new ArrayList<>();
        FirstEvaluation evaluation = new FirstEvaluation(live);

        FirstEvaluation.RemovalPlan plan = evaluation.remove(
                id, Entity.RemovalReason.DISCARDED, persistedCleared::add);

        assertTrue(plan.clearLive());
        assertTrue(plan.clearPersisted());
        assertNull(live.get(id));
        assertEquals(List.of(id), persistedCleared);
    }

    @Test
    void unloadClearsLiveButNotPersistedThroughTheModule() {
        InfusedRegistry live = new InfusedRegistry();
        UUID id = UUID.randomUUID();
        live.put(id, new Rolled.Split(List.of("ward")));
        List<UUID> persistedCleared = new ArrayList<>();
        FirstEvaluation evaluation = new FirstEvaluation(live);

        FirstEvaluation.RemovalPlan plan = evaluation.remove(
                id, Entity.RemovalReason.UNLOADED_TO_CHUNK, persistedCleared::add);

        assertTrue(plan.clearLive());
        assertFalse(plan.clearPersisted());
        assertNull(live.get(id));
        assertTrue(persistedCleared.isEmpty());
    }

    @Test
    void dimensionChangeKeepsLiveButClearsOriginLegacyThroughTheModule() {
        // The entity-side roll travels with the mob, but the persisted
        // clear still runs (wired to the origin level's legacy central
        // entry in production) so that entry cannot orphan.
        InfusedRegistry live = new InfusedRegistry();
        UUID id = UUID.randomUUID();
        Rolled rolled = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));
        live.put(id, rolled);
        List<UUID> persistedCleared = new ArrayList<>();
        FirstEvaluation evaluation = new FirstEvaluation(live);

        FirstEvaluation.RemovalPlan plan = evaluation.remove(
                id, Entity.RemovalReason.CHANGED_DIMENSION, persistedCleared::add);

        assertFalse(plan.clearLive());
        assertTrue(plan.clearPersisted());
        assertEquals(rolled, live.get(id),
                "a dimension change keeps the live roll for the destination level");
        assertEquals(List.of(id), persistedCleared,
                "the origin level's legacy entry is cleared so it cannot orphan");
    }

    @Test
    void killedClearsBothStoresThroughTheModule() {
        // /kill removes with KILLED without ever firing death, so cleanup
        // cannot wait for the death path or the roll leaks forever.
        InfusedRegistry live = new InfusedRegistry();
        UUID id = UUID.randomUUID();
        live.put(id, new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        List<UUID> persistedCleared = new ArrayList<>();
        FirstEvaluation evaluation = new FirstEvaluation(live);

        FirstEvaluation.RemovalPlan plan = evaluation.remove(
                id, Entity.RemovalReason.KILLED, persistedCleared::add);

        assertTrue(plan.clearLive());
        assertTrue(plan.clearPersisted());
        assertNull(live.get(id));
        assertEquals(List.of(id), persistedCleared);
    }

    // ---- preservedFraction: health share only reachable via a live Mob ----

    @Test
    void preservedFractionKeepsCurrentHealthShare() {
        // Bequest conversion must not heal: a mob at 10% health converts at
        // 10% of its boosted max, like a fresh summon converting at 100%.
        assertEquals(0.1, MobTierManager.preservedFraction(2f, 20f), 1e-9);
        assertEquals(1.0, MobTierManager.preservedFraction(20f, 20f), 1e-9);
        assertEquals(1.0, MobTierManager.preservedFraction(30f, 20f), 1e-9,
                "overheal clamps to full");
        assertEquals(0.0, MobTierManager.preservedFraction(0f, 20f), 1e-9);
        assertEquals(1.0, MobTierManager.preservedFraction(5f, 0f), 1e-9,
                "unknown max falls back to full, the fresh-spawn case");
        assertEquals(1.0, MobTierManager.preservedFraction(Float.NaN, 20f), 1e-9);
    }
}
