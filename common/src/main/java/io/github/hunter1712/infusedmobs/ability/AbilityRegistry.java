package io.github.hunter1712.infusedmobs.ability;

import io.github.hunter1712.infusedmobs.ability.effect.BequestEffect;
import io.github.hunter1712.infusedmobs.ability.effect.CombustEffect;
import io.github.hunter1712.infusedmobs.ability.effect.SplitEffect;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * Global Ability pool: registration, id lookup in input order,
 * random draw with exclusions, and id listing.
 * <p>
 * Live code uses the shared static facade for one-liner call sites; tests
 * instantiate a fresh registry per case with no manual reset.
 */
public final class AbilityRegistry {

    private final List<Ability> all = new ArrayList<>();
    private final Map<String, Ability> byId = new HashMap<>();
    private final Map<String, Set<Recipient>> excludedRecipients = new HashMap<>();

    private static final AbilityRegistry SHARED = new AbilityRegistry();

    // ========================================
    // Registration
    // ========================================

    /** The Thorns Ability id, shared by registration and both HURT trigger branches. */
    public static final String THORNS_ID = "thorns";

    /** The Rupture Ability id, excluded from split-copy draws so copies never split further. */
    public static final String RUPTURE_ID = "rupture";

    /** The Bequest Ability id, excluded from Cinder and split-copy draws so support always has threat to migrate. */
    public static final String BEQUEST_ID = "bequest";

    /**
     * Who receives a grant. Callers choose the recipient kind; the pool
     * owns which Abilities may go to that kind, declared once at
     * registration — no caller re-filters by Ability id.
     */
    public enum Recipient {
        /** Natural roll for a Cinder Infused Mob (single Ability). */
        NATURAL_CINDER,
        /** Natural roll for a Shade/Doom/Void Infused Mob. */
        NATURAL_HIGHER,
        /** Rupture split copy (Cinder stats, never splits, no Bequest). */
        SPLIT_COPY,
        /** Vanilla mob converted by Bequest (exactly one Ability). */
        CONVERSION
    }

    /** Fraction of incoming damage reflected by the Thorns Ability. */
    private static final float THORNS_REFLECT_FRACTION = 0.15f;

    /**
     * Populates the global ability pool. Must be called during mod init.
     * All abilities use vanilla effects — no custom status effects needed.
     * <p>
     * Effect lambdas read {@link ModConfig#get()} at fire time, so values
     * changed via {@code /infusedmobs reload} apply without a restart.
     * HURT Abilities fire on damage: offensive HURT Abilities fire when an
     * Infused Mob damages a player (melee or projectile); Thorns fires
     * reactively when an Infused Mob is damaged by a player, reflecting a
     * fraction back. TICK refreshes every second; DEATH fires on death.
     */
    public static void registerAll() {
        // ---- HURT abilities (fire when an Infused Mob hits a player — melee or projectile) ----

        registerHurtEffect("bane",     "Bane",     Platform.hooks().effectToken("poison"));
        registerHurtEffect("chill",    "Chill",    Platform.hooks().effectToken("slowness"));
        registerHurtEffect("decay",    "Decay",    Platform.hooks().effectToken("wither"));
        registerHurtEffect("hex",      "Hex",      Platform.hooks().effectToken("weakness"));

        register("hellfire", "Hellfire", TriggerType.HURT, (mob, target, damage) ->
                Platform.hooks().ignite(target, ModConfig.get().infernoFireSeconds()));

        register("siphon", "Siphon", TriggerType.HURT, (mob, target, damage) -> {
            if (damage > 0) mob.heal(damage);
        });

        register("vitriol", "Vitriol", TriggerType.HURT, AbilityRegistry::damageArmor);

        register(THORNS_ID, "Thorns", TriggerType.HURT, AbilityRegistry::reflectThorns);

        // ---- TICK abilities (passive, refresh every 1 second while alive) ----

        registerTickEffect("ward",    "Ward",    Platform.hooks().effectToken("resistance"));
        registerTickEffect("frenzy",   "Frenzy",  Platform.hooks().effectToken("strength"));
        registerTickEffect("wraith",   "Wraith",  Platform.hooks().effectToken("speed"));
        registerTickEffect("blight",   "Blight",  Platform.hooks().effectToken("regeneration"));

        // ---- DEATH abilities ----

        register(RUPTURE_ID, "Rupture", TriggerType.DEATH, (mob, target, damage) -> SplitEffect.apply(mob),
                Set.of(Recipient.SPLIT_COPY));

        register("combust", "Combust", TriggerType.DEATH, (mob, target, damage) -> CombustEffect.apply(mob));

        // Bequest: support with nothing to migrate as a lone Cinder Ability,
        // dead weight on a split copy, and consumed — never inherited — by
        // a Bequest conversion.
        register(BEQUEST_ID, "Bequest", TriggerType.DEATH, (mob, target, damage) -> BequestEffect.apply(mob),
                Set.of(Recipient.NATURAL_CINDER, Recipient.SPLIT_COPY, Recipient.CONVERSION));
    }

    /**
     * Registers a HURT ability that applies a status effect to the target.
     * Duration/amplifier are read from config at fire time.
     * The token is opaque (see {@link io.github.hunter1712.infusedmobs.platform.PlatformHooks}):
     * always obtained from the platform seam, never constructed directly.
     */
    private static void registerHurtEffect(String id, String name, EffectToken effect) {
        register(id, name, TriggerType.HURT, (mob, target, damage) ->
                effect.applyHurt(target,
                        ModConfig.get().hurtEffectDuration(),
                        ModConfig.get().hurtEffectAmplifier()));
    }

    /**
     * Registers a TICK ability that applies a status effect to the mob itself.
     * Duration/amplifier are read from config at fire time.
     */
    private static void registerTickEffect(String id, String name, EffectToken effect) {
        register(id, name, TriggerType.TICK, (mob, target, damage) ->
                effect.applyTick(mob,
                        ModConfig.get().tickEffectDuration(),
                        ModConfig.get().tickEffectAmplifier()));
    }

    /**
     * Damages all 4 armor slots by the configurable durability amount.
     * Delegates to the platform seam so per-version item handling is isolated.
     */
    private static void damageArmor(Mob mob, LivingEntity target, float damage) {
        if (!(target instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        int armorDamage = ModConfig.get().acidArmorDamage();
        Platform.hooks().damageArmor(player, level, armorDamage);
    }

    /**
     * Reflects a fraction of incoming damage back at the attacker.
     * Fired reactively when an Infused Mob is damaged by a player;
     * reflection damage uses {@code THORNS} type so it never re-triggers
     * Abilities. Called through the Ability effect so the TriggerType
     * listing stays honest — no cross-trigger side-channel.
     */
    private static void reflectThorns(Mob mob, LivingEntity target, float damage) {
        if (!(target instanceof Player player)) return;
        float reflected = damage * THORNS_REFLECT_FRACTION;
        if (reflected > 0.0f && mob.level() instanceof ServerLevel level) {
            Platform.hooks().reflectThorns(player, mob, reflected, level);
        }
    }

    /**
     * Builds and registers a single ability on the shared pool. Fails fast on
     * duplicate ids. Package-private: tests use it to populate the pool without
     * initialising Minecraft.
     */
    static void register(String id, String name, TriggerType trigger,
                         AbilityEffect effect) {
        SHARED.add(id, name, trigger, effect);
    }

    /**
     * Registers an Ability with recipient exclusions declared once: the
     * pool never grants it to those recipients, whichever caller asks.
     */
    static void register(String id, String name, TriggerType trigger,
                         AbilityEffect effect, Set<Recipient> excludedFrom) {
        SHARED.add(id, name, trigger, effect, excludedFrom);
    }

    /**
     * Test hook — clears the shared pool. Not for production use.
     * Public so shared test extensions can isolate state without reflection.
     */
    public static void resetForTests() {
        SHARED.clear();
    }

    // ========================================
    // Query
    // ========================================

    /**
     * Returns {@code count} random abilities drawn from the unified
     * ability pool (all trigger types mixed together).
     * <p>
     * IDs in {@code excludedIds} are removed from the pool before drawing —
     * e.g. Rupture split copies draw with {@link #RUPTURE_ID} (and
     * {@link #BEQUEST_ID}) excluded so a copy can never split further; any other ability (including Combust)
     * is still available. There is no retry loop; the draw is filtered at
     * the pool level. Abilities on the live config's Ability Blacklist are
     * removed the same way.
     *
     * @return a shuffled, unmodifiable list (may be shorter than {@code count})
     */
    static List<Ability> getRandomAbilities(int count, String... excludedIds) {
        return getRandomAbilities(count, ThreadLocalRandom.current(), ModConfig.get(), excludedIds);
    }

    /**
     * Seeded draw behind {@link #getRandomAbilities(int, String...)}: the
     * same seed draws the same set, so distribution tests pin the
     * exclusion rule without flakiness. Live code uses the unseeded
     * overload. Pure: no config, no Ability Blacklist.
     */
    static List<Ability> getRandomAbilities(int count, Random random, String... excludedIds) {
        return SHARED.random(count, random, excludedIds);
    }

    /**
     * Live draw that also excludes every Ability disabled in {@code config}.
     * The caller supplies the instance so the exclusion matrix is testable
     * with an explicit config; the seeded overload below stays pure.
     */
    public static List<Ability> getRandomAbilities(int count, ModConfig.Instance config, String... excludedIds) {
        return getRandomAbilities(count, ThreadLocalRandom.current(), config, excludedIds);
    }

    /** Seeded Ability-Blacklist draw behind {@link #getRandomAbilities(int, ModConfig.Instance, String...)}. */
    static List<Ability> getRandomAbilities(int count, Random random, ModConfig.Instance config,
                                            String... excludedIds) {
        return SHARED.random(count, random, grantable(config), excludedIds);
    }

    /**
     * The one grant rule: a disabled Ability is never granted to a new mob —
     * by natural roll, split copy or Bequest conversion. All three paths ask
     * this question instead of deciding the disabled case themselves.
     */
    public static Predicate<String> grantable(ModConfig.Instance config) {
        // shortcut: the blacklist only gates new grants, existing rolls keep their abilities, upgrade when a strip-existing mode is requested.
        return config == null ? id -> true : id -> !config.isAbilityDisabled(id);
    }

    /**
     * Draws Abilities for one recipient kind: the pool's declared
     * exclusions for that recipient plus the Ability Blacklist rule in
     * {@code config}. Callers name the recipient; eligibility lives here.
     */
    public static List<Ability> draw(Recipient recipient, int count, ModConfig.Instance config) {
        return SHARED.randomFor(recipient, count, ThreadLocalRandom.current(), grantable(config));
    }

    /** Seeded draw behind {@link #draw(Recipient, int, ModConfig.Instance)} for deterministic tests. */
    public static List<Ability> draw(Recipient recipient, int count, Random random, ModConfig.Instance config) {
        return SHARED.randomFor(recipient, count, random, grantable(config));
    }

    /**
     * The one eligibility rule for one recipient kind: Ability Blacklist
     * plus the exclusions declared at registration. Bequest conversions
     * ask this instead of filtering Ability ids themselves.
     */
    public static Predicate<String> eligibleFor(Recipient recipient, ModConfig.Instance config) {
        return SHARED.eligibility(recipient, grantable(config));
    }

    /**
     * Draws the single random Ability for a Rupture split copy through
     * {@link Recipient#SPLIT_COPY}: Rupture and Bequest declare themselves
     * excluded for copies at registration, so a copy can never split
     * further and never draws dead-weight support, while every other
     * Ability (including Combust) stays available. Ability-Blacklist
     * entries are excluded as well.
     *
     * @return one-element or empty unmodifiable list
     */
    public static List<Ability> getSplitCopyAbilities(ModConfig.Instance config) {
        return draw(Recipient.SPLIT_COPY, 1, config);
    }

    /**
     * Looks up abilities by their unique ID from the global pool.
     *
     * @param ids the ability IDs to look up
     * @return list of matching abilities in input order (skips unknown IDs)
     */
    public static List<Ability> getAbilitiesByIds(List<String> ids) {
        return SHARED.byIds(ids);
    }

    /** Returns the ability with the given id, or null if unknown. */
    public static Ability getById(String id) {
        return SHARED.byId(id);
    }

    /**
     * Returns the abilities in {@code abilities} matching the given trigger,
     * in order. Pure list filter behind trigger queries — no registry state.
     */
    static List<Ability> forTrigger(List<Ability> abilities, TriggerType trigger) {
        List<Ability> result = new ArrayList<>(abilities.size());
        for (Ability ability : abilities) {
            if (ability.trigger() == trigger) result.add(ability);
        }
        return result;
    }

    /**
     * Returns the offensive HURT abilities in {@code abilities}: HURT trigger
     * minus reactive Thorns. Behind the Ability seam so HURT triggers never
     * branch on the Thorns id themselves.
     *
     * @return an unmodifiable list, like {@link #getRandomAbilities}
     */
    static List<Ability> offensiveHurtAbilities(List<Ability> abilities) {
        List<Ability> result = new ArrayList<>(abilities.size());
        for (Ability ability : forTrigger(abilities, TriggerType.HURT)) {
            if (!isThorns(ability)) result.add(ability);
        }
        return Collections.unmodifiableList(result);
    }

    /** The one place that knows Thorns is the reactive HURT Ability. */
    private static boolean isThorns(Ability ability) {
        return ability.id().equals(THORNS_ID);
    }

    /**
     * Returns true when the given Ability ids include at least one TICK
     * Ability. Behind the Ability seam so the live-roll scan never filters
     * triggers itself — unknown ids resolve to nothing.
     */
    public static boolean hasTickAbilities(List<String> ids) {
        return !forTrigger(getAbilitiesByIds(ids), TriggerType.TICK).isEmpty();
    }

    // ========================================
    // Firing — one seam per trigger direction
    // ========================================

    /**
     * Fires the abilities in {@code abilities} matching the given trigger.
     * Single dispatch behind the per-direction fire methods below, so each
     * TriggerType direction is one fact behind this seam instead of a
     * query-plus-fire pair recomposed by every trigger. HURT fires the
     * offensive partition (minus reactive Thorns) against players only;
     * TICK fires on the mob itself; DEATH passes the killer (or null)
     * through. Firing on an empty match is a no-op.
     */
    public static void fireForTrigger(List<Ability> abilities, TriggerType trigger,
                                      Mob mob, LivingEntity target, float damage) {
        switch (trigger) {
            case HURT -> {
                for (Ability ability : offensiveHurtAbilities(abilities)) {
                    ability.effect().apply(mob, target, damage);
                }
            }
            case TICK -> {
                for (Ability ability : forTrigger(abilities, TriggerType.TICK)) {
                    ability.effect().apply(mob, null, 0f);
                }
            }
            case DEATH -> {
                for (Ability ability : forTrigger(abilities, TriggerType.DEATH)) {
                    ability.effect().apply(mob, target, 0f);
                }
            }
        }
    }

    /**
     * Fires the Thorns Ability from the mob's rolled HURT abilities, reflecting
     * a fraction back at the attacker. No-op when the mob has no Thorns, so
     * callers never gate on possession across the seam.
     */
    public static void fireThorns(List<Ability> abilities, Mob mob, Player target, float damage) {
        for (Ability ability : forTrigger(abilities, TriggerType.HURT)) {
            if (isThorns(ability)) ability.effect().apply(mob, target, damage);
        }
    }

    /**
     * Returns all registered ability IDs (e.g., "bane", "thorns", "rupture").
     * Useful for command tab-completions.
     */
    public static List<String> getAllAbilityIds() {
        return SHARED.allIds();
    }

    // ========================================
    // Instance core — a fresh registry per test, no manual reset
    // ========================================

    public void add(String id, String name, TriggerType trigger, AbilityEffect effect) {
        add(id, name, trigger, effect, Set.of());
    }

    /** Adds an Ability with recipient exclusions declared once (null means none). */
    public void add(String id, String name, TriggerType trigger, AbilityEffect effect,
                    Set<Recipient> excludedFrom) {
        if (byId.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate ability id: '" + id + "'");
        }
        Ability ability = new Ability(id, name, trigger, effect);
        all.add(ability);
        byId.put(id, ability);
        if (excludedFrom != null && !excludedFrom.isEmpty()) {
            excludedRecipients.put(id, Set.copyOf(excludedFrom));
        }
    }

    public void clear() {
        all.clear();
        byId.clear();
        excludedRecipients.clear();
    }

    /**
     * The eligibility rule for one recipient: grantable under the given
     * rule and not declared excluded for this recipient at registration.
     */
    public Predicate<String> eligibility(Recipient recipient, Predicate<String> grantable) {
        return id -> grantable.test(id)
                && !excludedRecipients.getOrDefault(id, Set.of()).contains(recipient);
    }

    /**
     * Draw core for one recipient: the pool minus that recipient's
     * declared exclusions, grantable-filtered, shuffled with the given
     * source, unmodifiable prefix — like {@link #random}.
     */
    public List<Ability> randomFor(Recipient recipient, int count, Random random,
                                   Predicate<String> grantable) {
        String[] excluded = excludedRecipients.entrySet().stream()
                .filter(entry -> entry.getValue().contains(recipient))
                .map(Map.Entry::getKey)
                .toArray(String[]::new);
        return random(count, random, grantable, excluded);
    }

    public List<Ability> random(int count, String... excludedIds) {
        return random(count, ThreadLocalRandom.current(), excludedIds);
    }

    /**
     * Draw core: filters exclusions at the pool level, shuffles with the
     * given source, returns an unmodifiable prefix. Seeded sources make
     * the draw deterministic for tests.
     */
    public List<Ability> random(int count, Random random, String... excludedIds) {
        return random(count, random, id -> true, excludedIds);
    }

    /** Draw core with the shared grant rule applied on top of explicit exclusions. */
    public List<Ability> random(int count, Random random, Predicate<String> grantable,
                                String... excludedIds) {
        if (count <= 0 || all.isEmpty()) return List.of();
        Set<String> excluded = new HashSet<>(List.of(excludedIds));
        List<Ability> pool = new ArrayList<>(all);
        pool.removeIf(a -> excluded.contains(a.id()) || !grantable.test(a.id()));
        if (pool.isEmpty()) return List.of();
        Collections.shuffle(pool, random);
        return Collections.unmodifiableList(pool.subList(0, Math.min(count, pool.size())));
    }

    public List<Ability> byIds(List<String> ids) {
        List<Ability> result = new ArrayList<>(ids.size());
        for (String id : ids) {
            Ability ability = byId.get(id);
            if (ability != null) result.add(ability);
        }
        return result;
    }

    public Ability byId(String id) {
        return byId.get(id);
    }

    public List<String> allIds() {
        return all.stream().map(Ability::id).toList();
    }
}
