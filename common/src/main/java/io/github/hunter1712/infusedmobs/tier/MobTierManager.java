package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Rolls Tiers for hostile mobs and restores persisted rolls on reload.
 * <p>
 * Each hostile mob can be assigned a Tier on spawn, which grants it
 * a random subset of Abilities and stat multipliers. The full roll
 * (Tier, abilities, or split-copy status) is persisted via
 * {@link TierSavedData} and restored exactly on world/chunk reloads; plain
 * first evaluations carry an invisible stamp in entity data instead.
 * <p>
 * Rolls are a single uniform decision (Void, Doom, Shade, then Cinder
 * intervals), so the effective shares equal the configured spawn chances —
 * 20% Cinder / 10% Shade / 5% Doom / 2.5% Void with 62.5% vanilla at defaults.
 * <p>
 * Gating decisions live in {@link InfusionGate}; this module is the single
 * Infusion interface callers cross (rolls, persistence, health, queries,
 * nametags), backed by a shared {@link InfusedRegistry}. In-memory state is
 * cleared when the mob dies, despawns, unloads, or the server stops; persisted
 * rolls survive unloads and server stops, while death and despawn clear both.
 */
public final class MobTierManager {

    private static final InfusedRegistry SHARED = new InfusedRegistry();

    private MobTierManager() {}

    // ========================================
    // Tier assignment
    // ========================================

    /**
     * Evaluates a mob on load and restores or assigns its tier. A fresh
     * roll selects random abilities, multiplies health, and fully heals the
     * mob to its new max. A persisted powered roll is only re-registered
     * (Tier, abilities, nametag) — its stats come from the saved entity, so
     * they are never multiplied twice.
     * <p>
     * First evaluation of a {@code MONSTER} mob is permanent: a Tiered roll
     * is persisted via {@link TierSavedData}, and every other outcome
     * (failed roll, Mob Blacklist, World Blacklist or gamerule off) writes
     * the plain stamp into the mob's own entity data. A stamped mob skips
     * all later evaluation; a legacy persisted plain entry migrates to the
     * stamp and is cleared once.
     * <p>
     * Rupture split copies hold a persisted {@link Rolled.Split}
     * entry, so they are skipped here and never become Infused Mobs.
     * <p>
     * New rolls are skipped entirely in worlds where the mod is inactive — no
     * tier, no abilities, no nametag. A live roll crossing dimensions is still
     * copied into the destination level before that check.
     */
    public static void assignTier(Mob mob) {
        if (!(mob.level() instanceof ServerLevel serverLevel)) return;

        UUID uuid = mob.getUUID();
        boolean stamped = Platform.hooks().hasPlainStamp(mob);
        Rolled live = SHARED.get(uuid);
        Rolled persisted = Platform.hooks().loadRoll(serverLevel, uuid);
        // Category and Mob Blacklist gate fresh rolls only: a summoned mob
        // carries a saved roll, and restoring it must depend on neither.
        RollDecision decision = decideRoll(live, persisted,
                isMobBlacklisted(mob), InfusionGate.status(serverLevel),
                mob.getType().getCategory() == MobCategory.MONSTER, stamped);

        // Dimension change: the live roll is authoritative, so carry it into
        // the destination level even when infusion is gated there. This also
        // replaces a stale roll from an earlier visit.
        if (decision.carryLive()) {
            Platform.hooks().storeRoll(serverLevel, uuid, live);
        }

        TrackAction action = decision.action();
        if (action == TrackAction.STAMP_PLAIN) {
            Platform.hooks().markPlain(mob);
            if (persisted instanceof Rolled.Nothing) {
                // Legacy central plain outcome: migrate it onto the mob once.
                Platform.hooks().clearRoll(serverLevel, uuid);
            }
            return;
        }
        if (!action.register()) return;  // Already live-tracked — prevents stacking

        ModConfig.Instance config = ModConfig.get();
        if (!action.applyStats()) {
            if (action.quiet()) {
                // Gated load: track the roll so it survives the next hop,
                // but write no nametag — triggers check the gate per fire.
                SHARED.put(uuid, persisted);
            } else {
                // Restore: the entity save already carries the boosted
                // attribute bases, so re-applying stats would compound them.
                register(mob, persisted, config);
            }
            return;
        }

        double chanceMultiplier = config.chanceMultiplier(Platform.hooks().dimensionId(serverLevel));
        MobTier tier = decideTier(mob.getRandom().nextDouble(), chanceMultiplier, config,
                naturalTierEligibility(config,
                        recipient -> AbilityRegistry.eligibleCount(recipient, config)));
        if (tier != null) {
            ModConfig.TierConfig tierConfig = config.forTier(tier);
            List<Ability> abilities = drawTierAbilities(tier, tierConfig.abilityCount(), config);
            Platform.hooks().storeRoll(serverLevel, uuid, track(mob, new Rolled.Tiered(tier, idsOf(abilities)),
                    tierConfig.healthMultiplier(), 1.0, config));
            return;
        }

        // Failed roll: plain forever, stored on the mob rather than the store.
        Platform.hooks().markPlain(mob);
    }

    /**
     * What a Tier assignment does: register the roll and/or apply stats.
     * Restore registers but never applies stats — the entity save already
     * carries the boosted attribute bases. RESTORE_QUIET is the gated-load
     * restore: tracked live (so the roll can carry onward) but with no
     * nametag, because abilities must not fire while gated.
     */
    enum TrackAction {
        SKIP(false, false, false),
        RESTORE(true, false, false),
        RESTORE_QUIET(true, false, true),
        ROLL(true, true, false),
        STAMP_PLAIN(false, false, false);

        private final boolean register;
        private final boolean applyStats;
        private final boolean quiet;

        TrackAction(boolean register, boolean applyStats, boolean quiet) {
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

    /** Carry flag and registration decision behind {@link #assignTier}. */
    record RollDecision(boolean carryLive, TrackAction action) {}

    /**
     * Pure carry + gate ordering behind {@link #assignTier}. A plain stamp
     * short-circuits every later evaluation before any roll. The live roll
     * is carried across a dimension change before the gate decides — so a
     * gated destination still keeps its copy, and the live entry is never
     * dropped: triggers check the gate per fire instead. A persisted powered
     * roll loading into a gated level registers quietly, so its next hop
     * onward carries rather than re-rolls.
     * <p>
     * Fresh MONSTER mobs roll only in an active, non-blacklisted level;
     * every other first evaluation (failed roll handled after {@code ROLL},
     * Mob Blacklist, World Blacklist, gamerule off) stamps plain forever.
     * A legacy persisted plain outcome migrates to that stamp once. Non-
     * MONSTER mobs are never evaluated or stamped; persisted powered rolls
     * still restore and live rolls still carry.
     */
    static RollDecision decideRoll(Rolled live, Rolled persisted, boolean blacklisted,
                                   InfusionGate.Status gate, boolean monsterCategory,
                                   boolean stamped) {
        if (stamped) {
            // Already judged plain: never roll again; drop a legacy plain
            // entry if a save interrupted its cleanup after writing the stamp.
            return new RollDecision(false, persisted instanceof Rolled.Nothing
                    ? TrackAction.STAMP_PLAIN : TrackAction.SKIP);
        }

        boolean carryLive = live != null && !live.equals(persisted);
        boolean realPersisted = persisted != null && !(persisted instanceof Rolled.Nothing);

        if (live == null && persisted instanceof Rolled.Nothing) {
            return new RollDecision(false,
                    monsterCategory ? TrackAction.STAMP_PLAIN : TrackAction.SKIP);
        }

        if (gate != InfusionGate.Status.ACTIVE) {
            TrackAction gated;
            if (live != null) {
                gated = TrackAction.SKIP;
            } else if (realPersisted) {
                gated = TrackAction.RESTORE_QUIET;
            } else if (monsterCategory) {
                gated = TrackAction.STAMP_PLAIN;
            } else {
                gated = TrackAction.SKIP;
            }
            return new RollDecision(carryLive, gated);
        }

        if (live != null) return new RollDecision(carryLive, TrackAction.SKIP);
        if (realPersisted) return new RollDecision(false, TrackAction.RESTORE);
        if (!monsterCategory) return new RollDecision(false, TrackAction.SKIP);
        if (blacklisted) return new RollDecision(false, TrackAction.STAMP_PLAIN);
        return new RollDecision(false, TrackAction.ROLL);
    }

    /**
     * The roll a query should see: live state wins, the persisted roll fills
     * in when the mob is not live-tracked (e.g. it loaded while gated off).
     * Pure core behind {@link #rollOf}.
     */
    static Rolled effectiveRoll(Rolled live, Rolled persisted) {
        return live != null ? live : persisted;
    }

    /**
     * The effective roll for a mob — live state wins, persisted fills in
     * when not live-tracked — or null when untracked. Callers answering
     * "what is this mob?" ask once here and discriminate on the result,
     * instead of composing the per-kind queries.
     */
    public static Rolled rollOf(Mob mob) {
        Rolled live = SHARED.get(mob.getUUID());
        Rolled persisted = live == null && mob.level() instanceof ServerLevel level
                ? Platform.hooks().loadRoll(level, mob.getUUID())
                : null;
        return effectiveRoll(live, persisted);
    }

    /**
     * Assigns a specific tier and ability list to a mob, bypassing random rolls.
     * Used by the summon command where the player chooses the tier and abilities.
     * <p>
     * Skips the MONSTER category restriction so any summoned mob can receive a tier.
     * Also skips the "already assigned" check since this is for fresh command-spawned mobs.
     * <p>
     * The assignment is persisted via {@link TierSavedData} so the exact summon
     * (tier + abilities) is restored on chunk reload or world restart — without
     * this the mob would be re-rolled randomly on load.
     * <p>
     * The Gamerule Gate / World Blacklist decision is owned by
     * {@link InfusionGate}; both production callers (summon and Bequest) gate
     * before reaching this method, so no second decision lives here.
     */
    public static void assignSpecificTier(Mob mob, MobTier tier, List<Ability> abilities) {
        // Preserve the current health share: a fresh summon is at full, a
        // Bequest convert is an already-damaged mob and must not be healed.
        double healthFraction = preservedFraction(mob.getHealth(), mob.getMaxHealth());
        Rolled rolled = track(mob, new Rolled.Tiered(tier, idsOf(abilities)),
                ModConfig.get().forTier(tier).healthMultiplier(), healthFraction, ModConfig.get());

        // Explicit conversion (Bequest) overrides a prior plain verdict.
        Platform.hooks().clearPlainStamp(mob);
        if (mob.level() instanceof ServerLevel serverLevel) {
            Platform.hooks().storeRoll(serverLevel, mob.getUUID(), rolled);
        }
    }

    /**
     * Pure natural-Tier eligibility rule: a Tier is rollable only when the
     * recipient pool (after recipient exclusions and the Ability Blacklist)
     * can supply its configured Ability count, so every rolled Tier is
     * filled in full and always has at least one Ability. Cinder draws from
     * {@code NATURAL_CINDER}; the higher Tiers draw from
     * {@code NATURAL_HIGHER}.
     */
    static Predicate<MobTier> naturalTierEligibility(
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
     * Pure Tier-roll decision behind {@link #assignTier}: one uniform roll in
     * {@code [0,1)} is compared against disjoint intervals sized by each
     * eligible Tier's configured spawn chance, so the effective share of each
     * eligible Tier equals its configured chance and the remainder rolls
     * nothing. Ineligible Tiers get a zero interval and are excluded from the
     * total, so scaling and renormalisation operate only over the remaining
     * Tiers. Rarest first (Void, Doom, Shade, then Cinder).
     * <p>
     * The caller's dimension chance multiplier scales every interval
     * together, so the Tier ratios stay intact. When the scaled total would
     * pass 100% the intervals are proportionally renormalised to total
     * exactly 100%; a multiplier of {@code 1.0} leaves the distribution
     * untouched.
     *
     * @param chanceMultiplier the dimension's configured multiplier
     * @param eligible         which Tiers have enough eligible Abilities
     * @return the rolled Tier, or null for nothing
     */
    static MobTier decideTier(double roll, double chanceMultiplier, ModConfig.Instance config,
                              Predicate<MobTier> eligible) {
        double voidChance = eligible.test(MobTier.VOID)
                ? config.forTier(MobTier.VOID).spawnChance() : 0.0;
        double doom = eligible.test(MobTier.DOOM)
                ? config.forTier(MobTier.DOOM).spawnChance() : 0.0;
        double shade = eligible.test(MobTier.SHADE)
                ? config.forTier(MobTier.SHADE).spawnChance() : 0.0;
        double cinder = eligible.test(MobTier.CINDER)
                ? config.forTier(MobTier.CINDER).spawnChance() : 0.0;
        double total = voidChance + doom + shade + cinder;
        double scale = chanceMultiplier;
        if (total > 0.0 && total * scale > 1.0) scale = 1.0 / total;
        voidChance *= scale;
        doom *= scale;
        shade *= scale;
        cinder *= scale;
        if (roll < voidChance) return MobTier.VOID;
        if (roll < voidChance + doom) return MobTier.DOOM;
        if (roll < voidChance + doom + shade) return MobTier.SHADE;
        if (roll < voidChance + doom + shade + cinder) return MobTier.CINDER;
        return null;
    }

    /**
     * Tracks a roll: registry entry, health multiplier, nametag. One sync
     * point for tiered rolls and Rupture split copies alike; only the
     * multiplier, health fraction and nametag source differ between callers.
     */
    private static Rolled track(Mob mob, Rolled rolled, double multiplier, double healthFraction,
                               ModConfig.Instance config) {
        register(mob, rolled, config);
        applyHealthBoost(mob, multiplier, healthFraction);
        return rolled;
    }

    /** Registers a roll and its nametag without touching stats. */
    private static void register(Mob mob, Rolled rolled, ModConfig.Instance config) {
        SHARED.put(mob.getUUID(), rolled);
        if (!NametagPresentation.shouldPresent(InfusionGate.isActive(mob), rolled)) return;
        List<Ability> abilities = AbilityRegistry.getAbilitiesByIds(rolled.abilityIds());
        NametagPresentation.setNametag(mob, NametagPresentation.text(rolled,
                NametagPresentation.abilityNames(abilities), NametagPresentation.entityTypeName(mob)),
                config.effectiveNametagMode());
    }

    /**
     * Current health as a share of max, clamped to [0, 1]. An unknown max
     * (or NaN health) falls back to full — the fresh-spawn case.
     */
    static double preservedFraction(float health, float maxHealth) {
        if (!(maxHealth > 0) || Float.isNaN(health)) return 1.0;
        double fraction = (double) health / maxHealth;
        return fraction < 0.0 ? 0.0 : Math.min(fraction, 1.0);
    }

    private static List<String> idsOf(List<Ability> abilities) {
        return abilities.stream().map(Ability::id).toList();
    }

    /** True when the mob's entity type is on the config Mob Blacklist (unregistered types never match). */
    private static boolean isMobBlacklisted(Mob mob) {
        String key = Platform.hooks().entityKey(mob.getType());
        return isMobBlacklisted(key, ModConfig.get());
    }

    /**
     * Pure Mob Blacklist decision behind {@link #isMobBlacklisted(Mob)}: the
     * entity-key lookup and config read stay in the caller, so unit tests pin
     * the match matrix without Minecraft bootstrap.
     */
    static boolean isMobBlacklisted(String entityKey, ModConfig.Instance config) {
        return entityKey != null && config.isMobBlacklisted(entityKey);
    }

    /**
     * Single health-boost routine behind both Tier assignment and split-copy
     * handling: scales max health by {@code multiplier}, then sets health to
     * {@code healthFraction} of the boosted max. Tiered mobs and split copies
     * both pass 1.0 (full heal); a restoration never calls this.
     */
    private static void applyHealthBoost(Mob mob, double multiplier, double healthFraction) {
        var attribute = mob.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null) return;
        attribute.setBaseValue(attribute.getBaseValue() * multiplier);
        mob.setHealth((float) (mob.getMaxHealth() * healthFraction));
    }

    // ========================================
    // Spawn-and-register sequence
    // ========================================

    /** How one spawn-and-register attempt ended. */
    public enum SpawnOutcome {
        /** Placed, assigned and entered the world. */
        SPAWNED,
        /** The spawner produced nothing spawnable (null / not a mob). */
        NO_SPAWN,
        /** No acceptable placement — never assigned, never tracked. */
        PLACE_FAILED,
        /** Assigned but refused entry to the world; cleanup ran. */
        ADD_FAILED
    }

    /**
     * The one spawn-and-register sequence behind summon and Rupture split
     * copies: spawn → place → finalize spawn state → assign → add to the
     * world, in that order. Finalising before add is load-bearing (brain-
     * driven mobs seed spawn-time state there — see
     * {@link PlatformHooks#finalizeSpawn}); assign-before-add keeps the
     * spawn handler from rolling a fresh Tier for the new mob; a failed
     * add routes to {@code onAddFailure} so an assigned mob never leaks
     * its tracking, while a placement failure needs no cleanup (nothing
     * was assigned or finalised). Generic over the spawned holder so unit
     * tests pin the ordering with fakes, no Minecraft bootstrap.
     *
     * @return how the attempt ended
     */
    public static <M> SpawnOutcome attemptSpawn(Supplier<? extends M> spawner,
                                                Predicate<? super M> placer,
                                                Consumer<? super M> finalizer,
                                                Consumer<? super M> assigner,
                                                Predicate<? super M> adder,
                                                Consumer<? super M> onAddFailure) {
        M spawned = spawner.get();
        if (spawned == null) return SpawnOutcome.NO_SPAWN;
        if (!placer.test(spawned)) return SpawnOutcome.PLACE_FAILED;
        finalizer.accept(spawned);
        assigner.accept(spawned);
        if (adder.test(spawned)) return SpawnOutcome.SPAWNED;
        onAddFailure.accept(spawned);
        return SpawnOutcome.ADD_FAILED;
    }

    // ========================================
    // Rupture copy handling
    // ========================================

    /**
     * Applies parent-Tier stats and one ability to a Rupture split copy:
     * <ul>
     *   <li>the parent Tier's health multiplier, applied once at creation</li>
     *   <li>full health after the boost</li>
     *   <li>1 random ability — Rupture, Bequest and disabled Ability ids
     *       excluded at the draw, so a copy can never split further and
     *       never draws dead-weight support; every other ability (including
     *       Combust) is still possible</li>
     *   <li>the parent Tier's colour for the nametag</li>
     * </ul>
     * The copy's status is persisted as {@link Rolled.Split} with the
     * parent Tier BEFORE it enters the world, so the spawn handler skips it
     * and chunk reloads restore it as a copy — it can never be re-rolled
     * into an Infused Mob, and restore never re-applies health.
     */
    public static void applySplitCopyTier(Mob copy, MobTier parentTier) {
        applySplitCopyTier(copy, parentTier, ModConfig.get());
    }

    /**
     * {@link #applySplitCopyTier(Mob, MobTier)} against one config snapshot:
     * Rupture captures the snapshot it eligibility-checked, so the copy's
     * draw cannot observe a config swapped in between the check and the grant.
     */
    public static void applySplitCopyTier(Mob copy, MobTier parentTier, ModConfig.Instance config) {
        List<Ability> abilities = AbilityRegistry.draw(AbilityRegistry.Recipient.SPLIT_COPY, 1, config);

        Rolled rolled = track(copy, new Rolled.Split(parentTier, idsOf(abilities)),
                config.forTier(parentTier).healthMultiplier(), 1.0, config);
        if (copy.level() instanceof ServerLevel serverLevel) {
            Platform.hooks().storeRoll(serverLevel, copy.getUUID(), rolled);
        }
    }

    // ========================================
    // Cleanup
    // ========================================

    /** Removes all tracking for this mob (called on death). */
    public static void removeMob(Mob mob) {
        applyRemoval(mob, Entity.RemovalReason.DISCARDED);
    }

    /** What a removal reason clears from the live and persisted stores. */
    record RemovalPlan(boolean clearLive, boolean clearPersisted) {}

    /**
     * Pure removal policy behind {@link #applyRemoval}. Chunk/player unloads
     * clear live state only; despawn and kill clear both (/kill removes with
     * KILLED without firing death, so it cannot wait for that path); a
     * dimension change clears the origin level's saved copy only — the live
     * roll carries into the destination level and is stored there on load.
     */
    static RemovalPlan removalPlan(Entity.RemovalReason reason) {
        if (reason == null) return new RemovalPlan(true, false);
        return switch (reason) {
            case UNLOADED_TO_CHUNK, UNLOADED_WITH_PLAYER -> new RemovalPlan(true, false);
            case DISCARDED, KILLED -> new RemovalPlan(true, true);
            case CHANGED_DIMENSION -> new RemovalPlan(false, true);
        };
    }

    /**
     * The roll-tracking seam: one removal decision applied to both stores.
     * Package-private so tests drive reason → live + persisted through the
     * same interface production uses. Lifetimes stay separate per ADR-0003.
     */
    static void applyRemoval(Entity.RemovalReason reason, UUID uuid,
                             InfusedRegistry live, Consumer<UUID> clearPersisted,
                             Consumer<UUID> forgetNametag) {
        RemovalPlan plan = removalPlan(reason);
        if (plan.clearLive()) {
            live.remove(uuid);
            // Live removal (unload or terminal) drops the nametag record.
            // A dimension change keeps live state, so its record stays.
            forgetNametag.accept(uuid);
        }
        if (plan.clearPersisted()) {
            clearPersisted.accept(uuid);
        }
    }

    /** Applies the removal policy for a mob leaving a level. */
    public static void applyRemoval(Mob mob, Entity.RemovalReason reason) {
        applyRemoval(reason, mob.getUUID(), SHARED, persistedClear(mob,
                mob.level() instanceof ServerLevel level ? level : null), NametagPresentation::forget);
    }

    /**
     * Applies the removal policy with the level the mob is leaving given
     * explicitly — the entity-unload event's level, so a dimension change
     * clears the origin level's saved roll even if event ordering differs
     * from the remove mixin.
     */
    public static void applyRemoval(Mob mob, Entity.RemovalReason reason, ServerLevel level) {
        applyRemoval(reason, mob.getUUID(), SHARED, persistedClear(mob, level), NametagPresentation::forget);
    }

    /** Production adapter for the persisted half of removal. */
    private static Consumer<UUID> persistedClear(Mob mob, ServerLevel level) {
        ServerLevel target = level != null ? level
                : mob.level() instanceof ServerLevel serverLevel ? serverLevel : null;
        return uuid -> {
            if (target != null) {
                Platform.hooks().clearRoll(target, uuid);
            }
        };
    }

    /** Clears all live tracking on server stop; persisted rolls stay. */
    public static void clearLiveState() {
        SHARED.clear();
        NametagPresentation.clearRecords();
    }

    // ========================================
    // Queries
    // ========================================

    /** Resolves the tracked roll's ability ids to live objects (empty when untracked). */
    private static List<Ability> liveAbilities(UUID uuid) {
        Rolled rolled = SHARED.get(uuid);
        return rolled == null ? List.of() : AbilityRegistry.getAbilitiesByIds(rolled.abilityIds());
    }

    /** Returns abilities assigned to this mob matching the given trigger type. */
    public static List<Ability> getAbilitiesByTrigger(Mob mob, TriggerType trigger) {
        return liveAbilities(mob.getUUID()).stream()
                .filter(ability -> ability.trigger() == trigger)
                .toList();
    }

    /**
     * Draws a Tier's natural-roll abilities through the Ability pool.
     * This side of the seam maps Tier to recipient kind (Cinder is a
     * single-Ability support with nothing to migrate); which Abilities
     * each recipient may receive is the pool's declared matrix, and
     * Abilities on the Ability Blacklist are never drawn.
     */
    public static List<Ability> drawTierAbilities(MobTier tier, int count, ModConfig.Instance config) {
        return AbilityRegistry.draw(
                tier == MobTier.CINDER ? AbilityRegistry.Recipient.NATURAL_CINDER
                        : AbilityRegistry.Recipient.NATURAL_HIGHER,
                count, config);
    }

    /**
     * Stored ability ids of a Tiered roll, else empty. Split copies and
     * untracked mobs hold no Tier, so they never source or receive Bequest
     * migration — the glossary's Infused Mob is Tier plus abilities.
     */
    public static List<String> abilityIdsOf(Mob mob) {
        Rolled rolled = SHARED.get(mob.getUUID());
        return rolled instanceof Rolled.Tiered tiered ? tiered.abilityIds() : List.of();
    }

    /**
     * Returns the UUIDs of tracked mobs that have at least one TICK ability.
     * The TICK trigger crosses this single seam once per second instead of
     * composing get-UUIDs / find-mob / resolve-and-fire through the coordinator.
     */
    public static Set<UUID> tickCapableMobUUIDs() {
        return SHARED.tickMobUUIDs();
    }

    /**
     * Looks up a mob by UUID across all loaded server levels.
     * Returns null if the mob is not found or dead.
     */
    public static Mob findMob(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(uuid) instanceof Mob mob && mob.isAlive()) {
                return mob;
            }
        }
        return null;
    }

    /** Clears all tracking. Test-only — live code untracks per mob. */
    public static void clearForTests() {
        clearLiveState();
    }

    /** Tracked snapshot handed to the nametag presentation seam. */
    static Map<UUID, Rolled> trackedSnapshot() {
        return SHARED.snapshot();
    }
}
