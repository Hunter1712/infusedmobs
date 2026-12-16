package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.InstanceBuilder;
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

        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.01, 1.0, config));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.05, 1.0, config));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.1, 1.0, config));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.3, 1.0, config));
        assertNull(MobTierManager.decideTier(0.9, 1.0, config));
    }

    @Test
    void decideTierIntervalBoundaries() {
        ModConfig.Instance config = ModConfig.Instance.defaults();

        // Void [0,0.025), Doom [0.025,0.075), Shade [0.075,0.175), Cinder [0.175,0.375), nothing [0.375,1).
        // Probes sit a hair inside each interval — exact decimal edges can land
        // within one double ulp of the accumulated sums and flip buckets.
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.025001, 1.0, config));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.075001, 1.0, config));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.175001, 1.0, config));
        assertNull(MobTierManager.decideTier(0.375001, 1.0, config));
    }

    @Test
    void decideTierZeroChancesRollNothing() {
        ModConfig.Instance config = new ModConfig.Instance(
                new ModConfig.TierConfig(0.0, 1, 1.0, 1.0),
                new ModConfig.TierConfig(0.0, 1, 1.0, 1.0),
                new ModConfig.TierConfig(0.0, 1, 1.0, 1.0),
                new ModConfig.TierConfig(0.0, 1, 1.0, 1.0),
                60, 0, 60, 0, 5, 4, 4.0f, true, List.of(), List.of(), List.of(), java.util.Map.of(), 6);

        assertNull(MobTierManager.decideTier(0.0, 1.0, config));
        assertNull(MobTierManager.decideTier(0.5, 1.0, config));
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
            MobTier tier = MobTierManager.decideTier(roll, 1.0, config);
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

    @Test
    void chanceMultiplierScalesTotalRateAndKeepsTierRatios() {
        // Filler tiers are 10% each, so the unscaled total is 40%.
        ModConfig.Instance config = InstanceBuilder.valid().build();

        // 0.5 halves the total to 20%: intervals 5% / 5% / 5% / 5%.
        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.04, 0.5, config));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.07, 0.5, config));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.12, 0.5, config));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.18, 0.5, config));
        assertNull(MobTierManager.decideTier(0.21, 0.5, config));

        // 2.0 doubles it to 80%.
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.7, 2.0, config));
        assertNull(MobTierManager.decideTier(0.81, 2.0, config));
    }

    @Test
    void chanceMultiplierCapsScaledTotalAtHundredPercent() {
        // 10× of a 40% total would be 400% — renormalised to 100%, ratios intact.
        ModConfig.Instance config = InstanceBuilder.valid().build();
        assertEquals(MobTier.VOID, MobTierManager.decideTier(0.2, 10.0, config));
        assertEquals(MobTier.DOOM, MobTierManager.decideTier(0.4, 10.0, config));
        assertEquals(MobTier.SHADE, MobTierManager.decideTier(0.6, 10.0, config));
        assertEquals(MobTier.CINDER, MobTierManager.decideTier(0.9, 10.0, config));
    }

    @Test
    void chanceMultiplierZeroRollsNothing() {
        ModConfig.Instance config = InstanceBuilder.valid().build();
        assertNull(MobTierManager.decideTier(0.0, 0.0, config));
        assertNull(MobTierManager.decideTier(0.5, 0.0, config));
    }

    // ========================================
    // trackAction / removalPlan — restore and cleanup policy
    // ========================================

    @Test
    void persistedRollRestoresWithoutApplyingStats() {
        MobTierManager.TrackAction action = MobTierManager.trackAction(false,
                new Rolled.Tiered(MobTier.SHADE, List.of("bane")));

        assertTrue(action.register(), "persisted roll must be registered");
        assertFalse(action.applyStats(), "restore must not multiply health again");
    }

    @Test
    void persistedNothingSkipsAssignment() {
        assertEquals(MobTierManager.TrackAction.SKIP,
                MobTierManager.trackAction(false, new Rolled.Nothing()));
    }

    @Test
    void liveStateSkipsAssignment() {
        assertEquals(MobTierManager.TrackAction.SKIP, MobTierManager.trackAction(true, null));
        assertEquals(MobTierManager.TrackAction.SKIP,
                MobTierManager.trackAction(true, new Rolled.Nothing()));
    }

    @Test
    void noStateRollsAndAppliesStats() {
        assertEquals(MobTierManager.TrackAction.ROLL, MobTierManager.trackAction(false, null));
    }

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
    void deathAndDimensionChangeLeaveCleanupToTheirPaths() {
        for (Entity.RemovalReason reason : List.of(
                Entity.RemovalReason.KILLED, Entity.RemovalReason.CHANGED_DIMENSION)) {
            MobTierManager.RemovalPlan plan = MobTierManager.removalPlan(reason);

            assertFalse(plan.clearLive(), reason + " must not clear live state");
            assertFalse(plan.clearPersisted(), reason + " must not clear persisted state");
        }
    }

    // ========================================
    // decideRoll — carry + gate ordering behind assignTier
    // ========================================

    private static final Rolled.Tiered LIVE = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));
    private static final Rolled.Nothing PERSISTED_NONE = new Rolled.Nothing();

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenBlacklisted() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                LIVE, PERSISTED_NONE, true, InfusionGate.Status.ACTIVE, true);

        assertTrue(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void liveRollIsCarriedIntoTheLevelEvenWhenGatedOff() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                LIVE, PERSISTED_NONE, false, InfusionGate.Status.RULE_DISABLED, true);

        assertTrue(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void matchingLiveAndPersistedRollsAreNotCarried() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void blacklistedFreshMobSkipsWithoutCarrying() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, null, true, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void disabledRuleSkipsBeforeAnyRestore() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, LIVE, false, InfusionGate.Status.RULE_DISABLED, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void activeLevelRestoresPersistedRollWithoutApplyingStats() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.carryLive());
        assertEquals(MobTierManager.TrackAction.RESTORE, decision.action());
    }

    @Test
    void activeLevelWithNoStateRolls() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, null, false, InfusionGate.Status.ACTIVE, true);

        assertEquals(MobTierManager.TrackAction.ROLL, decision.action());
    }

    @Test
    void liveRollEnteringGatedLevelIsDroppedFromLiveState() {
        MobTierManager.RollDecision gated = MobTierManager.decideRoll(
                LIVE, PERSISTED_NONE, false, InfusionGate.Status.WORLD_BLACKLISTED, true);
        MobTierManager.RollDecision blacklisted = MobTierManager.decideRoll(
                LIVE, PERSISTED_NONE, true, InfusionGate.Status.ACTIVE, true);

        assertTrue(gated.dropLive(), "carried mob must stop firing in a gated level");
        assertTrue(blacklisted.dropLive(), "carried mob must stop firing when its type is blacklisted");
    }

    @Test
    void liveRollInActiveLevelStaysLive() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, true);

        assertFalse(decision.dropLive());
    }

    @Test
    void passiveMobWithSavedRollStillRestores() {
        MobTierManager.RollDecision tiered = MobTierManager.decideRoll(
                null, LIVE, false, InfusionGate.Status.ACTIVE, false);
        MobTierManager.RollDecision split = MobTierManager.decideRoll(
                null, new Rolled.Split(List.of("bane")), false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.RESTORE, tiered.action(),
                "summoned passive mob must restore its saved roll on reload");
        assertEquals(MobTierManager.TrackAction.RESTORE, split.action());
    }

    @Test
    void passiveMobNeverRollsFresh() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                null, null, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
    }

    @Test
    void passiveMobWithLiveRollStaysTracked() {
        MobTierManager.RollDecision decision = MobTierManager.decideRoll(
                LIVE, LIVE, false, InfusionGate.Status.ACTIVE, false);

        assertEquals(MobTierManager.TrackAction.SKIP, decision.action());
        assertFalse(decision.dropLive());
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

        MobTierManager.applyRemoval(
                Entity.RemovalReason.DISCARDED, id, live, persistedCleared::add);

        assertNull(live.get(id));
        assertEquals(List.of(id), persistedCleared);
    }

    @Test
    void unloadClearsLiveButNotPersistedThroughOneSeam() {
        InfusedRegistry live = new InfusedRegistry();
        java.util.UUID id = java.util.UUID.randomUUID();
        live.put(id, new Rolled.Nothing());
        java.util.List<java.util.UUID> persistedCleared = new java.util.ArrayList<>();

        MobTierManager.applyRemoval(
                Entity.RemovalReason.UNLOADED_TO_CHUNK, id, live, persistedCleared::add);

        assertNull(live.get(id));
        assertTrue(persistedCleared.isEmpty());
    }

    // ---- attemptSpawn ordering: spawn -> place -> assign -> add ----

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
