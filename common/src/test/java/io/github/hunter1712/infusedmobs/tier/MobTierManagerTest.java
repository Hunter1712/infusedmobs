package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.ModConfig;

import net.minecraft.world.entity.Entity;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Coordinator-adjacent tests for {@link MobTierManager}.
 * <p>
 * The full assign/restore paths need Minecraft bootstrap, so this pins the
 * pure decisions behind them — Mob Blacklist, Tier roll, restore/tracking,
 * and removal cleanup — with no {@code Mob} or level required.
 */
class MobTierManagerTest {

    @Test
    void listedEntityKeyIsBlacklisted() {
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("minecraft:spider"));

        assertTrue(MobTierManager.isMobBlacklisted("minecraft:spider", config));
    }

    @Test
    void unlistedEntityKeyIsNotBlacklisted() {
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("minecraft:spider"));

        assertFalse(MobTierManager.isMobBlacklisted("minecraft:zombie", config));
    }

    @Test
    void nullEntityKeyNeverMatches() {
        ModConfig.Instance config = ModConfig.Instance.defaults()
                .withMobBlacklist(List.of("minecraft:spider"));

        assertFalse(MobTierManager.isMobBlacklisted(null, config));
    }

    @Test
    void emptyBlacklistMatchesNothing() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        assertFalse(MobTierManager.isMobBlacklisted("minecraft:spider", config));
    }

    // ========================================
    // decideTier — roll-to-Tier mapping from config chances
    // ========================================

    @Test
    void decideTierFollowsDefaultIntervals() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.01, 1.0, config, tier -> true));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.05, 1.0, config, tier -> true));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.1, 1.0, config, tier -> true));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.3, 1.0, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.9, 1.0, config, tier -> true));
    }

    @Test
    void decideTierIntervalBoundaries() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        // Void [0,0.025), Doom [0.025,0.075), Shade [0.075,0.175), Cinder [0.175,0.375), nothing [0.375,1).
        // Probes sit a hair inside each interval — exact decimal edges can land
        // within one double ulp of the accumulated sums and flip buckets.
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.025001, 1.0, config, tier -> true));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.075001, 1.0, config, tier -> true));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.175001, 1.0, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.375001, 1.0, config, tier -> true));
    }

    @Test
    void decideTierZeroChancesRollNothing() {
        var zeroTier = new ModConfig.TierConfig(0.0, 1, 1.0, 1.0);
        ModConfig.Instance config = new ModConfig.Instance(
                zeroTier, zeroTier, zeroTier, zeroTier,
                ModConfig.AbilityConfigs.defaults(), 20, 10.0, "on", null,
                List.of(), List.of(), List.of(), java.util.Map.of(), 7);

        assertNull(MobTierManager.decideTier(0.0, 1.0, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.5, 1.0, config, tier -> true));
    }

    @Test
    void decideTierEffectiveSharesMatchContractByEnumeration() {
        ModConfig.Instance config = ModConfig.Instance.defaults();
        int voidTier = 0;
        int doom = 0;
        int shade = 0;
        int cinder = 0;
        int nothing = 0;
        int buckets = 1000;
        for (int i = 0; i < buckets; i++) {
            double roll = (i + 0.5) / buckets;
            MobTier tier = MobTierManager.decideTier(roll, 1.0, config, t -> true);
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

    /** All tiers at 10% each, so the unscaled total is 40%. */
    private static ModConfig.Instance tenPercentTiers() {
        var tier = new ModConfig.TierConfig(0.1, 1, 1.0, 1.0);
        return ModConfig.Instance.defaults().toBuilder()
                .cinder(tier).shade(tier).doom(tier).voidTier(tier).build();
    }

    @Test
    void chanceMultiplierScalesTotalRateAndKeepsTierRatios() {
        ModConfig.Instance config = tenPercentTiers();

        // 0.5 halves the total to 20%: intervals 5% / 5% / 5% / 5%.
        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.04, 0.5, config, tier -> true));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.07, 0.5, config, tier -> true));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.12, 0.5, config, tier -> true));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.18, 0.5, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.21, 0.5, config, tier -> true));

        // 2.0 doubles it to 80%.
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.7, 2.0, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.81, 2.0, config, tier -> true));
    }

    @Test
    void chanceMultiplierCapsScaledTotalAtHundredPercent() {
        // 10× of a 40% total would be 400% — renormalised to 100%, ratios intact.
        ModConfig.Instance config = tenPercentTiers();
        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.2, 10.0, config, tier -> true));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.4, 10.0, config, tier -> true));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.6, 10.0, config, tier -> true));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.9, 10.0, config, tier -> true));
    }

    @Test
    void chanceMultiplierZeroRollsNothing() {
        ModConfig.Instance config = ModConfig.Instance.defaults().toBuilder().build();
        assertNull(MobTierManager.decideTier(0.0, 0.0, config, tier -> true));
        assertNull(MobTierManager.decideTier(0.5, 0.0, config, tier -> true));
    }

    // ========================================
    // removalPlan — cleanup policy
    // ========================================

    @Test
    void chunkUnloadClearsLiveOnly() {
        MobTierManager.RemovalPlan plan =
                MobTierManager.removalPlan(Entity.RemovalReason.UNLOADED_TO_CHUNK);

        assertTrue(plan.clearLive());
        assertFalse(plan.clearPersisted());
    }

    @Test
    void despawnClearsBoth() {
        MobTierManager.RemovalPlan plan =
                MobTierManager.removalPlan(Entity.RemovalReason.DISCARDED);

        assertTrue(plan.clearLive());
        assertTrue(plan.clearPersisted());
    }

    @Test
    void killedClearsBothLikeDespawn() {
        // /kill removes with KILLED without ever firing death, so cleanup
        // cannot wait for the death path or the roll leaks forever.
        MobTierManager.RemovalPlan plan =
                MobTierManager.removalPlan(Entity.RemovalReason.KILLED);

        assertTrue(plan.clearLive());
        assertTrue(plan.clearPersisted());
    }

    @Test
    void dimensionChangeClearsPersistedOnly() {
        // The live roll carries into the destination level; the origin
        // level's saved copy must go or it leaks per visited dimension.
        MobTierManager.RemovalPlan plan =
                MobTierManager.removalPlan(Entity.RemovalReason.CHANGED_DIMENSION);

        assertFalse(plan.clearLive());
        assertTrue(plan.clearPersisted());
    }

    // ========================================
    // decideRoll — first evaluation, carry + gate ordering behind assignTier
    // ========================================

    private static final Rolled.Tiered LIVE = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));
    private static final Rolled.Nothing LEGACY_PLAIN = new Rolled.Nothing();

    private static MobTierManager.RollDecision decide(Rolled live, Rolled persisted,
                                                      boolean blacklisted,
                                                      InfusionGate.Status gate,
                                                      boolean monster) {
        return MobTierManager.decideRoll(live, persisted, blacklisted, gate, monster, false);
    }

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenBlacklisted() {
        MobTierManager.RollDecision decision = decide(
                LIVE, null, true, InfusionGate.Status.ACTIVE, true);

        assertTrue(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenGatedOff() {
        MobTierManager.RollDecision decision = decide(
                LIVE, null, false, InfusionGate.Status.RULE_DISABLED, true);

        assertTrue(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void matchingLiveAndPersistedRollsAreNotCarried() {
        MobTierManager.RollDecision decision = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void blacklistedFreshMonsterStampsPlainWithoutCarrying() {
        MobTierManager.RollDecision decision = decide(
                null, null, true, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.STAMP_PLAIN, decision.action());
    }

    @Test
    void gatedFreshMonsterStampsPlain() {
        for (InfusionGate.Status gate : List.of(
                InfusionGate.Status.WORLD_BLACKLISTED, InfusionGate.Status.RULE_DISABLED)) {
            MobTierManager.RollDecision decision = decide(null, null, false, gate, true);

            assertFalse(decision.carryLive());
            assertEquals(MobTierManager.TrackAction.STAMP_PLAIN, decision.action(),
                    "first sighting while gated must be plain forever: " + gate);
        }
    }

    @Test
    void gatedLevelRestoresPersistedRollQuietly() {
        // A mob that chunk-loads while gated must still register its roll
        // (silently — triggers check the gate at fire time), or carrying it
        // onward to an active level would re-roll it and stack its health.
        MobTierManager.RollDecision decision = decide(
                null, LIVE, false, InfusionGate.Status.RULE_DISABLED, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.RESTORE_QUIET, decision.action());
        assertTrue(decision.action().register());
        assertFalse(decision.action().applyStats());
    }

    @Test
    void activeLevelRestoresPersistedRollWithoutApplyingStats() {
        MobTierManager.RollDecision decision = decide(
                null, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.RESTORE, decision.action());
        assertTrue(decision.action().register());
        assertFalse(decision.action().applyStats());
    }

    @Test
    void activeLevelWithNoStateRollsFreshMonster() {
        MobTierManager.RollDecision decision = decide(
                null, null, false, InfusionGate.Status.ACTIVE, true);

        assertEquals(MobTierManager.TrackAction.ROLL, decision.action());
    }

    @Test
    void liveRollEnteringGatedLevelStaysLive() {
        // Dropping live state here made a later hop to an active level
        // re-roll the mob. The gate is enforced at fire time instead.
        MobTierManager.RollDecision gated = decide(
                LIVE, null, false, InfusionGate.Status.WORLD_BLACKLISTED, true);
        MobTierManager.RollDecision blacklisted = decide(
                LIVE, null, true, InfusionGate.Status.ACTIVE, true);

        assertEquals(MobTierManager.TrackAction.SKIP, gated.action());
        assertEquals(MobTierManager.TrackAction.SKIP, blacklisted.action(),
                "a live roll (e.g. from summon) must survive the blacklist check on load");
    }

    @Test
    void blacklistedPersistedRollStillRestores() {
        // The Mob Blacklist gates fresh natural rolls only — a roll that
        // already exists (summon bypass, or blacklisted after rolling)
        // restores like the MONSTER category gate lets passive rolls restore.
        MobTierManager.RollDecision decision = decide(
                null, LIVE, true, InfusionGate.Status.ACTIVE, true);

        assertEquals(MobTierManager.TrackAction.RESTORE, decision.action());
    }

    @Test
    void liveRollInActiveLevelStaysLive() {
        MobTierManager.RollDecision decision = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void passiveMobWithSavedRollStillRestores() {
        MobTierManager.RollDecision tiered = decide(
                null, LIVE, false, InfusionGate.Status.ACTIVE, false);
        MobTierManager.RollDecision split = decide(
                null, new Rolled.Split(List.of("bane")), false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.RESTORE, tiered.action(),
                "summoned passive mob must restore its saved roll on reload");
        assertEquals(MobTierManager.TrackAction.RESTORE, split.action());
    }

    @Test
    void passiveMobNeverRollsOrStampsFresh() {
        assertEquals(MobTierManager.TrackAction.SKIP,
                decide(null, null, false, InfusionGate.Status.ACTIVE, false).action());
        assertEquals(MobTierManager.TrackAction.SKIP,
                decide(null, null, true, InfusionGate.Status.ACTIVE, false).action(),
                "blacklisted fresh passive mob must not be stamped");
        for (InfusionGate.Status gate : List.of(
                InfusionGate.Status.WORLD_BLACKLISTED, InfusionGate.Status.RULE_DISABLED)) {
            assertEquals(MobTierManager.TrackAction.SKIP,
                    decide(null, null, false, gate, false).action(),
                    "gated fresh passive mob must not be stamped: " + gate);
        }
    }

    @Test
    void passiveMobWithLiveRollStaysTracked() {
        MobTierManager.RollDecision decision = decide(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void plainStampShortCircuitsEvaluationBeforeAnyRoll() {
        // Even in an active unblocked level where a fresh monster would
        // ROLL, an existing plain stamp skips with no carry or re-roll.
        MobTierManager.RollDecision active = MobTierManager.decideRoll(
                null, null, false, InfusionGate.Status.ACTIVE, true, true);

        assertFalse(active.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, active.action());

        MobTierManager.RollDecision gated = MobTierManager.decideRoll(
                null, null, false, InfusionGate.Status.WORLD_BLACKLISTED, true, true);
        assertEquals(MobTierManager.TrackAction.SKIP, gated.action());
    }

    @Test
    void stampedMobWithStaleLegacyPlainEntryStaysPlainAndCleansUp() {
        // A crash between writing the stamp and dropping the legacy central
        // entry must not leave that entry behind, and must never re-roll.
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, LEGACY_PLAIN, false, InfusionGate.Status.ACTIVE, true, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.STAMP_PLAIN, decision.action());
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
            MobTierManager.RollDecision decision = decide(null, LEGACY_PLAIN, false, gate, true);

            assertFalse(decision.carryLive());
            assertEquals(MobTierManager.TrackAction.STAMP_PLAIN, decision.action(),
                    "legacy plain entry must migrate to a stamp: " + gate);
        }
    }

    @Test
    void legacyPersistedPlainNeverStampsNonMonster() {
        MobTierManager.RollDecision decision = decide(
                null, LEGACY_PLAIN, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void liveRollOverridesLegacyPlainEntry() {
        MobTierManager.RollDecision decision = decide(
                LIVE, LEGACY_PLAIN, false, InfusionGate.Status.ACTIVE, true);

        assertTrue(decision.carryLive(),
                "powered live roll must carry over a stale legacy plain entry");
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action(),
                "legacy plain must never displace a powered live roll");
    }

    // ========================================
    // effectiveRoll — live wins, persisted fills in behind it
    // ========================================

    @Test
    void effectiveRollPrefersLiveState() {
        Rolled live = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));

        assertEquals(live, MobTierManager.effectiveRoll(live, LIVE));
    }

    @Test
    void effectiveRollFallsBackToPersistedWhenLiveIsMissing() {
        Rolled split = new Rolled.Split(List.of("ward"));

        assertEquals(split, MobTierManager.effectiveRoll(null, split));
        assertEquals(LIVE, MobTierManager.effectiveRoll(null, LIVE));
    }

    @Test
    void effectiveRollIsNullWhenNeitherStoreKnowsTheMob() {
        assertNull(MobTierManager.effectiveRoll(null, null));
    }

    @Test
    void despawnClearsBothStoresThroughOneSeam() {
        InfusedRegistry live = new InfusedRegistry();
        java.util.UUID id = java.util.UUID.randomUUID();
        live.put(id, new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        java.util.List<java.util.UUID> persistedCleared = new java.util.ArrayList<>();
        java.util.List<java.util.UUID> forgotten = new java.util.ArrayList<>();

        MobTierManager.applyRemoval(
                Entity.RemovalReason.DISCARDED, id, live, persistedCleared::add, forgotten::add);

        assertNull(live.get(id));
        assertEquals(List.of(id), persistedCleared);
        assertEquals(List.of(id), forgotten);
    }

    @Test
    void unloadClearsLiveButNotPersistedThroughOneSeam() {
        InfusedRegistry live = new InfusedRegistry();
        java.util.UUID id = java.util.UUID.randomUUID();
        live.put(id, new Rolled.Split(List.of("ward")));
        java.util.List<java.util.UUID> persistedCleared = new java.util.ArrayList<>();
        java.util.List<java.util.UUID> forgotten = new java.util.ArrayList<>();

        MobTierManager.applyRemoval(
                Entity.RemovalReason.UNLOADED_TO_CHUNK, id, live, persistedCleared::add, forgotten::add);

        assertNull(live.get(id));
        assertTrue(persistedCleared.isEmpty());
        assertEquals(List.of(id), forgotten, "chunk unload must forget the live nametag record");
    }

    @Test
    void dimensionChangeKeepsLiveButClearsPersistedThroughOneSeam() {
        InfusedRegistry live = new InfusedRegistry();
        java.util.UUID id = java.util.UUID.randomUUID();
        Rolled rolled = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));
        live.put(id, rolled);
        java.util.List<java.util.UUID> persistedCleared = new java.util.ArrayList<>();
        java.util.List<java.util.UUID> forgotten = new java.util.ArrayList<>();

        MobTierManager.applyRemoval(
                Entity.RemovalReason.CHANGED_DIMENSION, id, live, persistedCleared::add, forgotten::add);

        assertEquals(rolled, live.get(id));
        assertEquals(List.of(id), persistedCleared);
        assertTrue(forgotten.isEmpty(), "a dimension change keeps the live nametag record");
    }

    @Test
    void killedClearsBothStoresThroughOneSeam() {
        InfusedRegistry live = new InfusedRegistry();
        java.util.UUID id = java.util.UUID.randomUUID();
        live.put(id, new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        java.util.List<java.util.UUID> persistedCleared = new java.util.ArrayList<>();
        java.util.List<java.util.UUID> forgotten = new java.util.ArrayList<>();

        MobTierManager.applyRemoval(
                Entity.RemovalReason.KILLED, id, live, persistedCleared::add, forgotten::add);

        assertNull(live.get(id));
        assertEquals(List.of(id), persistedCleared);
        assertEquals(List.of(id), forgotten);
    }

    // ---- attemptSpawn ordering: spawn -> place -> assign -> add ----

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

    @Test
    void attemptSpawnRunsStepsInOrderAndReportsSpawned() {
        java.util.List<String> calls = new java.util.ArrayList<>();

        MobTierManager.SpawnOutcome outcome = MobTierManager.attemptSpawn(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return true; },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(MobTierManager.SpawnOutcome.SPAWNED, outcome);
        assertEquals(List.of("spawn", "place", "finalize", "assign", "add"), calls);
    }

    @Test
    void attemptSpawnReportsNoSpawnWithoutFurtherSteps() {
        java.util.List<String> calls = new java.util.ArrayList<>();

        MobTierManager.SpawnOutcome outcome = MobTierManager.attemptSpawn(
                () -> { calls.add("spawn"); return null; },
                mob -> { calls.add("place"); return true; },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(MobTierManager.SpawnOutcome.NO_SPAWN, outcome);
        assertEquals(List.of("spawn"), calls);
    }

    @Test
    void attemptSpawnReportsPlaceFailureBeforeAssign() {
        java.util.List<String> calls = new java.util.ArrayList<>();

        MobTierManager.SpawnOutcome outcome = MobTierManager.attemptSpawn(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return false; },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return true; },
                mob -> calls.add("cleanup"));

        assertEquals(MobTierManager.SpawnOutcome.PLACE_FAILED, outcome);
        assertEquals(List.of("spawn", "place"), calls,
                "a mob that was never placed is never assigned, so no cleanup runs");
    }

    @Test
    void attemptSpawnCleansUpAfterFailedAdd() {
        java.util.List<String> calls = new java.util.ArrayList<>();

        MobTierManager.SpawnOutcome outcome = MobTierManager.attemptSpawn(
                () -> { calls.add("spawn"); return "mob"; },
                mob -> { calls.add("place"); return true; },
                mob -> calls.add("finalize"),
                mob -> calls.add("assign"),
                mob -> { calls.add("add"); return false; },
                mob -> calls.add("cleanup"));

        assertEquals(MobTierManager.SpawnOutcome.ADD_FAILED, outcome);
        assertEquals(List.of("spawn", "place", "finalize", "assign", "add", "cleanup"), calls);
    }
}
