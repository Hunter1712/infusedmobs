package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;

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

/**
 * Rolls Tiers for hostile mobs and restores persisted rolls on reload.
 * <p>
 * Each hostile mob can be assigned a Tier on spawn, which grants it
 * a random subset of Abilities and stat multipliers. The full roll
 * (Tier, abilities, or split-copy status) is persisted in the mob's own
 * saved data — the same file as its boosted health — and restored exactly
 * on world/chunk reloads; plain first evaluations carry an invisible
 * stamp in entity data instead. Legacy central {@link TierSavedData}
 * entries are adopted on first load.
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

    /** The First Evaluation judgement module over the shared live registry. */
    private static final FirstEvaluation EVALUATION = new FirstEvaluation(SHARED);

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
     * is persisted on the mob's own saved data, and every other outcome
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
        ModConfig.Instance config = ModConfig.get();
        Rolled persisted = Platform.hooks().loadRoll(mob);
        boolean stamped = Platform.hooks().hasPlainStamp(mob);
        boolean monster = mob.getType().getCategory() == MobCategory.MONSTER;
        // Unrolled non-monsters skip the blacklist/gate facts entirely.
        if (!needsEvaluation(EVALUATION.liveRoll(uuid), persisted, stamped, monster)) return;
        // Production adapter: gather the judgement facts from the mob, the
        // platform hooks and the one config snapshot, then apply the outcome.
        // Category and Mob Blacklist gate fresh rolls only — a summoned mob
        // carries a saved roll, and restoring it must depend on neither.
        FirstEvaluation.Judgement judgement = EVALUATION.evaluate(new FirstEvaluation.Input(
                uuid, persisted, stamped, isMobBlacklisted(mob),
                monster, InfusionGate.status(serverLevel),
                Platform.hooks().dimensionId(serverLevel), mob.getRandom()::nextDouble, config,
                recipient -> AbilityRegistry.eligibleCount(recipient, config),
                MobTierManager::drawTierAbilities));

        // Dimension change: the live roll is authoritative, so carry it into
        // the destination level even when infusion is gated there. This also
        // replaces a stale roll from an earlier visit.
        if (judgement.carryLive()) {
            Platform.hooks().storeRoll(mob, SHARED.get(uuid));
        }

        FirstEvaluation.Action action = judgement.action();
        if (action == FirstEvaluation.Action.STAMP_PLAIN) {
            Platform.hooks().markPlain(mob);
            if (persisted instanceof Rolled.Nothing) {
                // Legacy central plain outcome: migrate it onto the mob once.
                Platform.hooks().clearRoll(mob);
            }
            return;
        }
        if (action == FirstEvaluation.Action.SKIP) {
            // Already live-tracked (e.g. crossing gated -> active): present
            // the powered roll so its nametag lands here, not at next refresh.
            Rolled live = SHARED.get(uuid);
            if (live != null && live.isPowered()) {
                register(mob, live);
            }
        }
        if (!action.register()) return;  // Already live-tracked — prevents stacking

        if (!action.applyStats()) {
            if (action.quiet()) {
                // Gated load: track the roll so it survives the next hop,
                // but write no nametag — triggers check the gate per fire.
                SHARED.put(uuid, persisted);
            } else {
                // Restore: the entity save already carries the boosted
                // attribute bases, so re-applying stats would compound them.
                register(mob, persisted);
            }
            if (stamped) {
                // A powered persisted roll won over a stale plain stamp.
                Platform.hooks().clearPlainStamp(mob);
            }
            return;
        }

        MobTier tier = judgement.tier();
        if (tier != null) {
            ModConfig.TierConfig tierConfig = config.forTier(tier);
            track(mob, judgement.rolled(), tierConfig.healthMultiplier(), 1.0);
            // Persist right after track(). NOTE: a crash between these two
            // statements leaves a boosted base with no roll in entity data —
            // the same order this call site has always used. The roll and the
            // boosted base live in the same entity file, and both flush on
            // the server thread, so in practice they save together; the
            // store-before-track order used by assignSpecificTier is the
            // crash-safe shape if this window ever matters.
            Platform.hooks().storeRoll(mob, judgement.rolled());
            return;
        }

        // Failed roll: plain forever, stored on the mob rather than the store.
        Platform.hooks().markPlain(mob);
    }

    /**
     * The effective roll for a mob — live state wins, persisted fills in
     * when not live-tracked — or null when untracked. Callers answering
     * "what is this mob?" ask once here ({@link FirstEvaluation#rollWithPersistedFallback})
     * and discriminate on the result, instead of composing the per-kind queries.
     */
    public static Rolled rollOf(Mob mob) {
        Rolled persisted = EVALUATION.liveRoll(mob.getUUID()) == null
                ? Platform.hooks().loadRoll(mob)
                : null;
        return EVALUATION.rollWithPersistedFallback(mob.getUUID(), persisted);
    }

    /**
     * Assigns a specific tier and ability list to a mob, bypassing random rolls.
     * Used by the summon command where the player chooses the tier and abilities.
     * <p>
     * Skips the MONSTER category restriction so any summoned mob can receive a tier.
     * Already-powered mobs (live or persisted) are refused — a second
     * conversion would multiply the boosted health base again.
     * <p>
     * The assignment is persisted on the mob's own saved data so the exact summon
     * (tier + abilities) is restored on chunk reload or world restart — without
     * this the mob would be re-rolled randomly on load.
     * <p>
     * The Gamerule Gate guarantee lives at the seam: production callers
     * cross {@link InfusionGate#assignSpecificTier}, which delegates here
     * only when active — this method itself assumes the gate already passed.
     * Package-private: the gate is the only production door.
     */
    static void assignSpecificTier(Mob mob, MobTier tier, List<Ability> abilities) {
        // Already powered (live or persisted): never re-boost — multiplying
        // the boosted base again would compound health permanently.
        Rolled liveRoll = SHARED.get(mob.getUUID());
        if (liveRoll != null && liveRoll.isPowered()) return;
        Rolled existing = Platform.hooks().loadRoll(mob);
        if (existing != null && existing.isPowered()) return;
        // Preserve the current health share: a fresh summon is at full, a
        // Bequest convert is an already-damaged mob and must not be healed.
        double healthFraction = preservedFraction(mob.getHealth(), mob.getMaxHealth());
        Rolled rolled = new Rolled.Tiered(tier, idsOf(abilities));
        // Store before tracking/boosting, so a crash cannot leave a boosted
        // base with no roll; explicit conversion overrides a plain verdict.
        Platform.hooks().clearPlainStamp(mob);
        Platform.hooks().storeRoll(mob, rolled);
        track(mob, rolled,
                ModConfig.get().forTier(tier).healthMultiplier(), healthFraction);
    }

    /**
     * Tracks a roll: registry entry, health multiplier, nametag. One sync
     * point for tiered rolls and Rupture split copies alike; only the
     * multiplier, health fraction and nametag source differ between callers.
     */
    private static Rolled track(Mob mob, Rolled rolled, double multiplier, double healthFraction) {
        register(mob, rolled);
        applyHealthBoost(mob, multiplier, healthFraction);
        return rolled;
    }

    /**
     * Registers a roll and its nametag without touching stats. Presentation
     * composition (gate, abilities, text, mode) lives in
     * {@link NametagPresentation#present}; the manager composes none of it.
     */
    private static void register(Mob mob, Rolled rolled) {
        SHARED.put(mob.getUUID(), rolled);
        NametagPresentation.present(mob, rolled);
    }

    /**
     * True when a load needs the full judgement: a stamped mob, a live or
     * persisted roll, or a fresh monster. An unrolled non-monster with
     * nothing stored skips every later fact (blacklist, gate) entirely.
     */
    static boolean needsEvaluation(Rolled live, Rolled persisted, boolean stamped, boolean monster) {
        return stamped || live != null || persisted != null || monster;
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
     * entity-key lookup stays in the caller; the match itself is the config's.
     */
    private static boolean isMobBlacklisted(String entityKey, ModConfig.Instance config) {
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
    /**
     * Applies split-copy assignment against one config snapshot: Rupture
     * captures the snapshot it eligibility-checked, so the copy's draw
     * cannot observe a config swapped in between the check and the grant.
     */
    public static void applySplitCopyTier(Mob copy, MobTier parentTier, ModConfig.Instance config) {
        List<Ability> abilities = AbilityRegistry.draw(AbilityRegistry.Recipient.SPLIT_COPY, 1, config);

        Rolled rolled = track(copy, new Rolled.Split(parentTier, idsOf(abilities)),
                config.forTier(parentTier).healthMultiplier(), 1.0);
        Platform.hooks().storeRoll(copy, rolled);
    }

    // ========================================
    // Cleanup
    // ========================================

    /** Removes all tracking for this mob (called on death). */
    public static void removeMob(Mob mob) {
        applyRemoval(mob, Entity.RemovalReason.DISCARDED);
    }

    /** Applies the First Evaluation removal policy for a mob leaving a level. */
    public static void applyRemoval(Mob mob, Entity.RemovalReason reason) {
        if (reason == Entity.RemovalReason.CHANGED_DIMENSION) {
            // Dimension change: keep the entity roll (it travels); clear only
            // the origin legacy entry. The mixin normally routes here with
            // the level overload — this guards any other caller.
            if (mob.level() instanceof ServerLevel level) {
                applyRemoval(mob, reason, level);
                return;
            }
        }
        EVALUATION.remove(mob.getUUID(), reason, persistedClear(mob));
    }

    /**
     * Applies the removal policy with the origin level given explicitly
     * (the entity-unload event's level): clears that level's legacy
     * central entry so it cannot orphan, while the entity-side roll
     * travels with the mob.
     */
    public static void applyRemoval(Mob mob, Entity.RemovalReason reason, ServerLevel level) {
        EVALUATION.remove(mob.getUUID(), reason, persistedClear(mob, level));
    }

    /** Production adapter for the persisted half of removal: clear the roll on the mob. */
    private static Consumer<UUID> persistedClear(Mob mob) {
        return uuid -> Platform.hooks().clearRoll(mob);
    }

    /** Origin-aware clear: legacy central entry in the origin level, entity roll untouched. */
    private static Consumer<UUID> persistedClear(Mob mob, ServerLevel origin) {
        return uuid -> {
            if (origin != null) {
                Platform.hooks().clearLegacyRoll(origin, uuid);
            }
        };
    }

    /** Clears all live tracking on server stop; persisted rolls stay. */
    public static void clearLiveState() {
        SHARED.clear();
        NametagPresentation.onServerStop();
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
        if (trigger == TriggerType.TICK) {
            return SHARED.tickAbilities(mob.getUUID());
        }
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

    /**
     * Clears all tracking. Test-only — live code untracks per mob.
     * shortcut: shared-instance reset retained for legacy suites that still
     * cross the static facade; upgrade to per-instance seams when they migrate.
     */
    public static void clearForTests() {
        clearLiveState();
    }

    /**
     * Tracked snapshot bound into the nametag presentation seam at mod init
     * (see {@link NametagPresentation#bind}) — the one read of this state
     * presentation makes, through its own wiring.
     */
    public static Map<UUID, Rolled> trackedSnapshot() {
        return SHARED.snapshot();
    }
}
