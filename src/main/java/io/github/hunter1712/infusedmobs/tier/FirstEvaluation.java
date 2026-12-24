package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;

import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * First Evaluation behind one interface (spec 029): the one permanent
 * judgement of a monster Mob's UUID — eligibility, Tier roll or Plain
 * Verdict, stamp/store/clear ordering, restore, removal cleanup, and both
 * roll queries with their semantics named here.
 * <p>
 * Callers supply plain facts (an {@link Input} gathered from the mob, the
 * platform hooks and one config snapshot) and receive a {@link Judgement}
 * outcome; they never compose track/stamp/store sequences themselves, and
 * tests drive this interface with in-memory stand-ins instead of pinning
 * extracted pure cores. The live registry dies with the mob; the persisted
 * roll lives on the mob's own saved data — this module reads live state
 * from its injected registry and takes the persisted roll as part of the
 * input facts.
 * <p>
 * Query semantics are interface facts: {@link #rollWithPersistedFallback}
 * prefers live state and falls back to the persisted roll (for answering
 * "what is this mob?" — Bequest's ally scan answers it this way), while
 * {@link #liveRoll} reads live state only.
 */
final class FirstEvaluation {

    /** Draws a rolled Tier's abilities; production wires the Ability pool. */
    @FunctionalInterface
    interface TierDrawer {
        List<Ability> draw(MobTier tier, int count, ModConfig.Instance config);
    }

    /**
     * The facts one judgement reads. {@code dimensionId} resolves the
     * chance multiplier inside {@link #evaluate}; {@code eligibleCounts}
     * answers pool-starvation questions for one recipient kind against the
     * same config snapshot.
     */
    record Input(UUID uuid, Rolled persisted, boolean stamped, boolean blacklisted,
                 boolean monster, InfusionGate.Status gate, String dimensionId,
                 java.util.function.DoubleSupplier roll,
                 ModConfig.Instance config,
                 ToIntFunction<AbilityRegistry.Recipient> eligibleCounts,
                 TierDrawer drawer) {}

    /**
     * What a judgement decided: whether a live roll carries into the level,
     * the registration action, and — for a fresh roll — the drawn roll to
     * track and store (null when the roll came up plain; its Tier is the
     * roll's own).
     */
    record Judgement(boolean carryLive, Action action, Rolled rolled) {

        /** The rolled Tier of a fresh powered roll, else null. */
        MobTier tier() {
            return Rolled.tierOf(rolled);
        }
    }

    /**
     * What a judgement does: register the roll and/or apply stats. Restore
     * registers but never applies stats — the entity save already carries
     * the boosted attribute bases. RESTORE_QUIET is the gated-load restore:
     * tracked live (so the roll can carry onward) but with no nametag,
     * because abilities must not fire while gated.
     */
    enum Action {
        SKIP(false, false, false),
        RESTORE(true, false, false),
        RESTORE_QUIET(true, false, true),
        ROLL(true, true, false),
        STAMP_PLAIN(false, false, false);

        private final boolean register;
        private final boolean applyStats;
        private final boolean quiet;

        Action(boolean register, boolean applyStats, boolean quiet) {
            this.register = register;
            this.applyStats = applyStats;
            this.quiet = quiet;
        }

        boolean register() {
            return register;
        }

        boolean applyStats() {
            return applyStats;
        }

        /** True for the gated-load restore: track live, write no nametag. */
        boolean quiet() {
            return quiet;
        }
    }

    /** What a removal reason clears from the live and persisted stores. */
    record RemovalPlan(boolean clearLive, boolean clearPersisted) {}

    private final InfusedRegistry live;

    FirstEvaluation(InfusedRegistry live) {
        this.live = live;
    }

    /**
     * The one judgement: decides carry, stamp, restore or fresh roll for
     * {@code input}'s UUID from its live roll (this module's registry), the
     * persisted roll, and the supplied facts — all against the one config
     * snapshot in the input. A fresh Tier roll draws its abilities through
     * the input's drawer in the same call, so eligibility and grant cannot
     * observe different pools. Side-effect-free: the caller applies the
     * judgement (stamp, store, clear, track, stats) to the real mob.
     */
    Judgement evaluate(Input input) {
        Rolled liveRoll = live.get(input.uuid());
        // A plain stamp short-circuits before any carry (see decideAction).
        boolean carryLive = !input.stamped() && carryLiveFor(liveRoll, input.persisted());
        Action action = decideAction(liveRoll, input);
        if (action != Action.ROLL) {
            return new Judgement(carryLive, action, null);
        }
        double chanceMultiplier = input.config().chanceMultiplier(input.dimensionId());
        MobTier tier = decideTier(input.roll().getAsDouble(), chanceMultiplier, input.config(),
                naturalTierEligibility(input.config(), input.eligibleCounts()));
        if (tier == null) {
            return new Judgement(carryLive, Action.ROLL, null);
        }
        int wanted = input.config().forTier(tier).abilityCount();
        List<Ability> drawn = input.drawer().draw(tier, wanted, input.config());
        // A drawer shortfall (pool/config divergence) must not mint an
        // under-filled Tiered roll — degrade to plain instead.
        if (drawn == null || drawn.size() < wanted) {
            return new Judgement(carryLive, Action.ROLL, null);
        }
        List<String> ids = drawn.stream().map(Ability::id).toList();
        return new Judgement(carryLive, Action.ROLL, new Rolled.Tiered(tier, ids));
    }

    /** Live-only query: the tracked roll, or null when not live-tracked. */
    Rolled liveRoll(UUID uuid) {
        return live.get(uuid);
    }

    /**
     * Live-with-persisted-fallback query: live state wins; the persisted
     * roll fills in when the mob is not live-tracked — or null when neither does.
     */
    Rolled rollWithPersistedFallback(UUID uuid, Rolled persisted) {
        Rolled liveRoll = live.get(uuid);
        return liveRoll != null ? liveRoll : persisted;
    }

    /**
     * Removal cleanup through the production reason path: applies the
     * reason's plan to the live registry (forgetting the nametag record
     * when live state clears) and the caller-supplied persisted clear.
     * Returns the plan applied. Chunk/player unload clears live only;
     * despawn and kill clear both; a dimension change keeps live state and
     * the entity-side roll (it travels with the mob) but still runs the
     * persisted clear, which production wires to the origin level's legacy
     * central entry only — so that entry cannot orphan.
     */
    RemovalPlan remove(UUID uuid, Entity.RemovalReason reason, Consumer<UUID> clearPersisted) {
        RemovalPlan plan = removalPlan(reason);
        // Bookkeeping lifecycle is presentation-owned: state the fact here,
        // let that module decide what to forget.
        NametagPresentation.forgetIfLiveRemoved(uuid, plan.clearLive());
        if (plan.clearLive()) {
            live.remove(uuid);
        }
        if (plan.clearPersisted()) {
            clearPersisted.accept(uuid);
        }
        return plan;
    }

    private static boolean carryLiveFor(Rolled live, Rolled persisted) {
        return live != null && !live.equals(persisted);
    }

    /**
     * Carry + gate ordering behind {@link #evaluate}. A plain stamp
     * short-circuits every later evaluation before any roll. The live roll
     * is carried across a dimension change before the gate decides — so a
     * gated destination still keeps its copy. A persisted powered roll
     * loading into a gated level registers quietly, so its next hop onward
     * carries rather than re-rolls. Fresh MONSTER mobs roll only in an
     * active, non-blacklisted level; every other first evaluation (Mob
     * Blacklist, World Blacklist, gamerule off) stamps plain forever. A
     * legacy persisted plain outcome migrates to that stamp once. Non-
     * MONSTER mobs are never evaluated or stamped; persisted powered rolls
     * still restore and live rolls still carry.
     */
    private static Action decideAction(Rolled live, Input input) {
        Rolled persisted = input.persisted();
        if (input.stamped()) {
            // Already judged plain: never roll again; drop a legacy plain
            // entry if a save interrupted its cleanup after writing the stamp.
            // A powered persisted roll (legacy adoption onto a stamped mob,
            // edited save) wins over the stamp — fall through to restore.
            if (persisted instanceof Rolled.Nothing) return Action.STAMP_PLAIN;
            if (persisted == null) return Action.SKIP;
            // fall through: powered persisted restore below
        }
        boolean realPersisted = persisted != null && !(persisted instanceof Rolled.Nothing);

        if (live == null && persisted instanceof Rolled.Nothing) {
            return input.monster() ? Action.STAMP_PLAIN : Action.SKIP;
        }

        if (input.gate() != InfusionGate.Status.ACTIVE) {
            if (live != null) return Action.SKIP;
            if (realPersisted) return Action.RESTORE_QUIET;
            return input.monster() ? Action.STAMP_PLAIN : Action.SKIP;
        }

        if (live != null) return Action.SKIP;
        if (realPersisted) return Action.RESTORE;
        if (!input.monster()) return Action.SKIP;
        if (input.blacklisted()) return Action.STAMP_PLAIN;
        return Action.ROLL;
    }

    /**
     * Pure natural-Tier eligibility rule: a Tier is rollable only when the
     * recipient pool (after recipient exclusions and the Ability Blacklist)
     * can supply its configured Ability count, so every rolled Tier is
     * filled in full and always has at least one Ability. Cinder draws from
     * {@code NATURAL_CINDER}; the higher Tiers draw from
     * {@code NATURAL_HIGHER}.
     */
    private static Predicate<MobTier> naturalTierEligibility(
            ModConfig.Instance config,
            ToIntFunction<AbilityRegistry.Recipient> eligibleCount) {
        return tier -> {
            AbilityRegistry.Recipient recipient = tier == MobTier.CINDER
                    ? AbilityRegistry.Recipient.NATURAL_CINDER
                    : AbilityRegistry.Recipient.NATURAL_HIGHER;
            return eligibleCount.applyAsInt(recipient) >= config.forTier(tier).abilityCount();
        };
    }

    /**
     * Pure Tier-roll decision: one uniform roll in {@code [0,1)} is compared
     * against disjoint intervals sized by each eligible Tier's configured
     * spawn chance, so the effective share of each eligible Tier equals its
     * configured chance and the remainder rolls nothing. Ineligible Tiers
     * get a zero interval and are excluded from the total, so scaling and
     * renormalisation operate only over the remaining Tiers. Rarest first
     * (Void, Doom, Shade, then Cinder).
     * <p>
     * The caller's dimension chance multiplier scales every interval
     * together, so the Tier ratios stay intact. When the scaled total would
     * pass 100% the intervals are proportionally renormalised to total
     * exactly 100%; a multiplier of {@code 1.0} leaves the distribution
     * untouched.
     */
    private static MobTier decideTier(double roll, double chanceMultiplier, ModConfig.Instance config,
                                      Predicate<MobTier> eligible) {
        // Rarest first: each eligible Tier owns an interval of its chance.
        MobTier[] rarestFirst = {MobTier.VOID, MobTier.DOOM, MobTier.SHADE, MobTier.CINDER};
        double[] chances = new double[rarestFirst.length];
        double total = 0.0;
        for (int i = 0; i < rarestFirst.length; i++) {
            chances[i] = eligible.test(rarestFirst[i])
                    ? config.forTier(rarestFirst[i]).spawnChance() : 0.0;
            total += chances[i];
        }
        double scale = total > 0.0 && total * chanceMultiplier > 1.0
                ? 1.0 / total : chanceMultiplier;
        double edge = 0.0;
        for (int i = 0; i < rarestFirst.length; i++) {
            edge += chances[i] * scale;
            if (roll < edge) return rarestFirst[i];
        }
        return null;
    }

    /** Removal policy per reason (see {@link #remove}). */
    private static RemovalPlan removalPlan(Entity.RemovalReason reason) {
        if (reason == null) return new RemovalPlan(true, false);
        return switch (reason) {
            case UNLOADED_TO_CHUNK, UNLOADED_WITH_PLAYER -> new RemovalPlan(true, false);
            case DISCARDED, KILLED -> new RemovalPlan(true, true);
            case CHANGED_DIMENSION -> new RemovalPlan(false, true);
        };
    }
}
