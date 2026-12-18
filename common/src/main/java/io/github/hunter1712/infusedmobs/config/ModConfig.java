package io.github.hunter1712.infusedmobs.config;

import io.github.hunter1712.infusedmobs.tier.MobTier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonSyntaxException;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.loader.api.FabricLoader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * JSON-driven config loaded from {@code config/infusedmobs.json}.
 * <p>
 * Auto-creates with defaults on first run. All values are readable
 * at any time via {@link #get()}. The config is loaded during mod
 * initialisation and can be reloaded at runtime via {@link #load()}
 * or mutated via {@link #swapInstance(Instance)}.
 */
public final class ModConfig {

    /**
     * The outcome of a config lifecycle action (load or swap). One interface
     * carries both the repair/read state and the persistence result, and owns
     * the player-facing failure wording so callers never repeat it.
     */
    public enum ConfigOutcome {
        /** A valid config was read (or a fresh one was created) and persisted. */
        OK("§aConfig reloaded from disk.", true),
        /** A malformed file was moved to {@code .bak} and replaced with defaults. */
        REPAIRED("§cConfig file was invalid — defaults are active. Your old file is at config/infusedmobs.json.bak.", false),
        /** The file could not be read; it was left untouched and defaults are in memory. */
        UNREADABLE("§cConfig file could not be read — defaults are active and the file was left untouched. Check the server log.", false),
        /** The new value is active in memory but could not be persisted. */
        WRITE_FAILED("§cConfig change is active now but could not be saved — it will be lost on restart. Check the server log and the config file's permissions.", false);

        private final String message;
        private final boolean success;

        ConfigOutcome(String message, boolean success) {
            this.message = message;
            this.success = success;
        }

        /** Player-facing text for this outcome. */
        public String message() {
            return message;
        }

        /** True when the action completed and was persisted. */
        public boolean success() {
            return success;
        }
    }

    private static Instance instance;

    /**
     * True when the last load could not read an existing file. Saves are
     * refused so a transient read failure cannot overwrite recoverable data.
     */
    private static boolean readOnly;

    private static final Logger LOGGER = LoggerFactory.getLogger("infusedmobs");
    private static final Type CHANCE_MULTIPLIER_MAP = new TypeToken<Map<String, Double>>() {}.getType();
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            // Wrong-typed numbers (e.g. "spawnChance": "high" from a hand edit)
            // read as 0 = missing, so backfill substitutes the default and the
            // rest of the file survives. Gson otherwise lets NumberFormatException
            // escape fromJson, which would crash startup.
            .registerTypeAdapter(double.class, (JsonDeserializer<Double>) (json, type, ctx) -> {
                try {
                    return json.getAsDouble();
                } catch (RuntimeException malformed) {
                    return 0.0;
                }
            })
            .registerTypeAdapter(float.class, (JsonDeserializer<Float>) (json, type, ctx) -> {
                try {
                    return json.getAsFloat();
                } catch (RuntimeException malformed) {
                    return 0.0f;
                }
            })
            .registerTypeAdapter(int.class, (JsonDeserializer<Integer>) (json, type, ctx) -> {
                try {
                    return json.getAsInt();
                } catch (RuntimeException malformed) {
                    return 0;
                }
            })
            // Non-numeric multiplier values become null, then clamped() drops
            // them with a warning — one bad number must not discard the file.
            .registerTypeAdapter(CHANCE_MULTIPLIER_MAP, (JsonDeserializer<Map<String, Double>>) (json, type, ctx) -> {
                if (!json.isJsonObject()) {
                    throw new JsonSyntaxException("worldChanceMultipliers must be an object");
                }
                Map<String, Double> parsed = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
                    try {
                        parsed.put(entry.getKey(), entry.getValue().getAsDouble());
                    } catch (RuntimeException malformed) {
                        parsed.put(entry.getKey(), null);
                    }
                }
                return parsed;
            })
            .create();

    private ModConfig() {}

    // ========================================
    // Lifecycle
    // ========================================

    /**
     * Loads config from disk or creates defaults.
     * Must be called during mod init before any other config reads.
     * <p>
     * Missing fields in an existing config file (e.g. when upgrading from a
     * previous version) are backfilled from {@link Instance#defaults()} so
     * users keep their existing tier settings across upgrades.
     *
     * @param knownAbilityIds live Ability ids. The count is the upper bound
     *                        for per-Tier ability counts and the list is the
     *                        Ability-Blacklist allowlist. Passed in by the
     *                        caller (which owns pool-then-config init order)
     *                        so this module never pulls the pool itself.
     */
    public static ConfigOutcome load(List<String> knownAbilityIds) {
        return load(knownAbilityIds, FabricLoader.getInstance().getConfigDir().resolve("infusedmobs.json"));
    }

    /**
     * Path-taking loader behind {@link #load(List)}, so the read-failure path
     * is testable without a Fabric config directory.
     */
    static ConfigOutcome load(List<String> knownAbilityIds, Path configPath) {
        int abilityPoolSize = knownAbilityIds == null ? 0 : knownAbilityIds.size();
        boolean repaired = false;
        if (Files.exists(configPath)) {
            try {
                String json = Files.readString(configPath);
                Instance parsed = parseOrNull(json);
                if (parsed != null) {
                    // Backfill before clamping so missing fields (parsed as
                    // 0) take their defaults instead of the clamp bound.
                    Instance fixed = parsed.backfillFromDefaults().clamped(abilityPoolSize, knownAbilityIds);
                    instance = fixed;
                    readOnly = false;
                    if (!fixed.equals(parsed) && !save(configPath)) {
                        return ConfigOutcome.WRITE_FAILED;
                    }
                    return ConfigOutcome.OK;
                }
                // Malformed JSON: keep the original file for the user to inspect,
                // mark it as a backup, and fall back to in-memory defaults.
                // Never clobber an earlier backup: ".bak", then ".bak.1", ...
                Path backup = configPath.resolveSibling(configPath.getFileName() + ".bak");
                for (int i = 1; Files.exists(backup); i++) {
                    backup = configPath.resolveSibling(configPath.getFileName() + ".bak." + i);
                }
                Files.move(configPath, backup);
                readOnly = false;
                LOGGER.error("Config file {} is malformed — moved to {} and replaced with defaults.", configPath, backup);
                repaired = true;
            } catch (IOException e) {
                // Never save over a file we could not read — the user's
                // settings may still be recoverable by hand.
                LOGGER.error("Could not read or back up config file {} — leaving it untouched and using defaults.", configPath, e);
                readOnly = true;
                instance = Instance.defaults();
                return ConfigOutcome.UNREADABLE;
            }
        }

        readOnly = false;
        instance = Instance.defaults();
        if (!save(configPath)) {
            return ConfigOutcome.WRITE_FAILED;
        }
        return repaired ? ConfigOutcome.REPAIRED : ConfigOutcome.OK;
    }

    /**
     * Parses a config JSON document without touching disk: raw Gson parse,
     * no clamping or backfill. Returns null for null input, malformed JSON,
     * or a {@code null} literal — the corrupt-file path behind
     * {@link #load(List)}, exercised without a disk harness.
     */
    static Instance parseOrNull(String json) {
        if (json == null) return null;
        try {
            return GSON.fromJson(json, Instance.class);
        } catch (RuntimeException malformed) {
            // RuntimeException covers parsers that escape Gson's own wrapping
            // (e.g. NumberFormatException from a numeric field) — a corrupt
            // file must take the repair path, never crash the caller.
            return null;
        }
    }

    /** Serialises the given instance for round-trip tests without touching disk. */
    static String toJson(Instance value) {
        return GSON.toJson(value);
    }

    /** Returns the current config instance. Never null after {@link #load(List)}. */
    public static Instance get() {
        return instance;
    }

    /**
     * Test hook — restores fresh in-memory state. Public so the shared
     * isolation extension can clear this global without reflection.
     */
    public static void resetForTests() {
        instance = Instance.defaults();
        readOnly = false;
    }

    /**
     * Atomically swaps the in-memory instance and persists to disk.
     * Used by runtime commands to modify live config values.
     * The in-memory value changes even when the write fails; callers report
     * the returned outcome so the failure is never silent.
     */
    public static ConfigOutcome swapInstance(Instance newInstance) {
        return swapInstance(newInstance, FabricLoader.getInstance().getConfigDir().resolve("infusedmobs.json"));
    }

    /** Path-taking swap behind {@link #swapInstance(Instance)}, for disk-backed tests. */
    static ConfigOutcome swapInstance(Instance newInstance, Path configPath) {
        instance = newInstance;
        return save(configPath) ? ConfigOutcome.OK : ConfigOutcome.WRITE_FAILED;
    }

    /** Persists the current config to disk atomically. Returns false if the write was refused or failed. */
    static boolean save(Path configPath) {
        if (readOnly) {
            LOGGER.warn("Config file could not be read earlier — refusing to overwrite {}; fix or delete it and reload.",
                    configPath);
            return false;
        }
        Path temp = null;
        try {
            Files.createDirectories(configPath.getParent());
            String json = GSON.toJson(instance);
            temp = Files.createTempFile(configPath.getParent(), configPath.getFileName().toString(), ".tmp");
            Files.writeString(temp, json);
            try {
                Files.move(temp, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                // Filesystem cannot move atomically; a plain replace still
                // keeps the write from depending on atomic-move support.
                Files.move(temp, configPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            // Non-critical — in-memory config is still correct, but log at
            // error so silent disk failures cannot be missed.
            LOGGER.error("Could not write config file {} — in-memory values remain active.", configPath, e);
            return false;
        } finally {
            // A failed write must not leave orphan temp files behind. After
            // a successful move the temp path no longer exists, so this is
            // a no-op then.
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException cleanupFailure) {
                    LOGGER.warn("Could not delete temp config file {}", temp, cleanupFailure);
                }
            }
        }
    }

    // ========================================
    // Config data records
    // ========================================

    /**
     * Per-tier tunables. Defaults derive from the matching {@link MobTier}
     * enum getters — the enum owns the numbers, this module owns clamping.
     */
    public record TierConfig(
            double spawnChance,
            int abilityCount,
            double healthMultiplier,
            double xpMultiplier
    ) {}

    /** Root config object serialised to / from JSON. */
    public record Instance(
            TierConfig cinder,
            TierConfig shade,
            TierConfig doom,
            // JSON key "void" — "voidTier" because `void` is a Java keyword.
            @SerializedName("void") TierConfig voidTier,
            int hurtEffectDuration,
            int hurtEffectAmplifier,
            int tickEffectDuration,
            int tickEffectAmplifier,
            int infernoFireSeconds,
            int acidArmorDamage,
            float combustExplosionPower,
            boolean showNametags,
            List<String> worldBlacklist,
            List<String> mobBlacklist,
            List<String> disabledAbilities,
            Map<String, Double> worldChanceMultipliers,
            int configVersion
    ) {
        /**
         * Copy-builder behind every {@code withX} reconstruction: seeded
         * from an existing Instance, each setter names one changed field,
         * {@link #build()} assembles the record. Adding a field touches
         * this builder once, not every reconstruction site.
         */
        static final class Builder {
            private TierConfig cinder;
            private TierConfig shade;
            private TierConfig doom;
            private TierConfig voidTier;
            private int hurtEffectDuration;
            private int hurtEffectAmplifier;
            private int tickEffectDuration;
            private int tickEffectAmplifier;
            private int infernoFireSeconds;
            private int acidArmorDamage;
            private float combustExplosionPower;
            private boolean showNametags;
            private List<String> worldBlacklist;
            private List<String> mobBlacklist;
            private List<String> disabledAbilities;
            private Map<String, Double> worldChanceMultipliers;
            private int configVersion;

            private Builder(Instance src) {
                cinder = src.cinder;
                shade = src.shade;
                doom = src.doom;
                voidTier = src.voidTier;
                hurtEffectDuration = src.hurtEffectDuration;
                hurtEffectAmplifier = src.hurtEffectAmplifier;
                tickEffectDuration = src.tickEffectDuration;
                tickEffectAmplifier = src.tickEffectAmplifier;
                infernoFireSeconds = src.infernoFireSeconds;
                acidArmorDamage = src.acidArmorDamage;
                combustExplosionPower = src.combustExplosionPower;
                showNametags = src.showNametags;
                worldBlacklist = src.worldBlacklist;
                mobBlacklist = src.mobBlacklist;
                disabledAbilities = src.disabledAbilities;
                worldChanceMultipliers = src.worldChanceMultipliers;
                configVersion = src.configVersion;
            }

            Builder cinder(TierConfig value) { cinder = value; return this; }
            Builder shade(TierConfig value) { shade = value; return this; }
            Builder doom(TierConfig value) { doom = value; return this; }
            Builder voidTier(TierConfig value) { voidTier = value; return this; }
            Builder hurtEffectDuration(int value) { hurtEffectDuration = value; return this; }
            Builder hurtEffectAmplifier(int value) { hurtEffectAmplifier = value; return this; }
            Builder tickEffectDuration(int value) { tickEffectDuration = value; return this; }
            Builder tickEffectAmplifier(int value) { tickEffectAmplifier = value; return this; }
            Builder infernoFireSeconds(int value) { infernoFireSeconds = value; return this; }
            Builder acidArmorDamage(int value) { acidArmorDamage = value; return this; }
            Builder combustExplosionPower(float value) { combustExplosionPower = value; return this; }
            Builder showNametags(boolean value) { showNametags = value; return this; }
            Builder worldBlacklist(List<String> value) { worldBlacklist = value; return this; }
            Builder mobBlacklist(List<String> value) { mobBlacklist = value; return this; }
            Builder disabledAbilities(List<String> value) { disabledAbilities = value; return this; }
            Builder worldChanceMultipliers(Map<String, Double> value) { worldChanceMultipliers = value; return this; }
            Builder configVersion(int value) { configVersion = value; return this; }

            Instance build() {
                return new Instance(cinder, shade, doom, voidTier,
                        hurtEffectDuration, hurtEffectAmplifier,
                        tickEffectDuration, tickEffectAmplifier,
                        infernoFireSeconds, acidArmorDamage,
                        combustExplosionPower, showNametags,
                        worldBlacklist, mobBlacklist, disabledAbilities, worldChanceMultipliers, configVersion);
            }
        }

        /** Starts a copy-builder seeded from this Instance. */
        Builder toBuilder() {
            return new Builder(this);
        }

        /** Bump when config fields change so {@link #backfillFromDefaults()} knows what to fill. */
        private static final int CURRENT_CONFIG_VERSION = 6;  // v1 = 2.6.0, v2 = 2.7.0 (worldBlacklist), v3 = announcements removed, v4 = mobBlacklist, v5 = void tier, v6 = ability blacklist + chance multipliers

        /**
         * Returns true if {@code id} is a usable blacklist entry: an exact
         * resource id ({@code namespace:path}), a namespace wildcard
         * ({@code namespace:*} matching every id under that namespace), or
         * the global wildcard ({@code *} matching everything).
         * Used by the blacklist clamp to drop malformed World Blacklist and
         * Mob Blacklist entries.
         */
        public static boolean isValidBlacklistEntry(String id) {
            String trimmed = trimmedEntry(id);
            if (trimmed == null) return false;
            if (trimmed.equals("*")) return true;
            // Ids never contain whitespace — a greedy command remainder with
            // spaces (e.g. `backrooms:* junk`) is a typo, not an id.
            for (int i = 0; i < trimmed.length(); i++) {
                if (Character.isWhitespace(trimmed.charAt(i))) return false;
            }
            // Exact ids keep the historical rule — one colon with non-empty
            // halves — plus a star check so partial wildcards
            // (e.g. `backrooms:level*`, `*:overworld`) are dropped.
            // Extra colons (e.g. `a:b:c`) are dropped too: no real dimension
            // or entity id contains them, so they could never match.
            int colon = trimmed.indexOf(':');
            if (colon <= 0 || colon >= trimmed.length() - 1) return false;
            if (trimmed.indexOf(':', colon + 1) != -1) return false;
            String namespace = trimmed.substring(0, colon);
            String path = trimmed.substring(colon + 1);
            if (namespace.contains("*")) return false;
            return path.equals("*") || !path.contains("*");
        }

        /** HURT/TICK effect amplifier range — vanilla caps at V (4), one headroom. */
        private static final int MAX_AMPLIFIER = 5;

        /** Health/XP multiplier ceiling — far above any sane tuning, low enough to avoid overflow. */
        private static final double MAX_MULTIPLIER = 1000.0;

        /** Per-dimension chance multiplier ceiling — 10× the default rate is already extreme. */
        private static final double MAX_CHANCE_MULTIPLIER = 10.0;

        /**
         * Duration/damage ceilings — far above sane tuning (an hour of ticks,
         * an hour of fire, more durability than any armor has), low enough
         * that one extra zero cannot make an effect effectively permanent.
         */
        private static final int MAX_EFFECT_DURATION = 72_000;
        private static final int MAX_FIRE_SECONDS = 3_600;
        private static final int MAX_ARMOR_DAMAGE = 10_000;

        /** Combust explosion power range — 0.5 is a pop, 10 dwarfs TNT (4.0). */
        private static final float MIN_EXPLOSION_POWER = 0.5f;
        private static final float MAX_EXPLOSION_POWER = 10.0f;

        /**
         * Returns a copy with every out-of-range value clamped to its nearest
         * bound, logging one warning per fix naming the field with old and new
         * values. A single bad field no longer discards the whole file.
         * <p>
         * Bounds: Tier spawn chance in (0, 1] (non-positive falls back to the
         * Tier default — the open bound has no nearest valid value),
         * per-Tier ability count in [1, {@code abilityPoolSize}], multipliers
         * in [1, 1000] (non-finite clamps to the nearest bound), HURT/TICK
         * amplifiers in [0, 5], Combust power in [0.5, 10]. Positive
         * durations and colon-shaped World Blacklist ids (including
         * {@code namespace:*} and {@code *} wildcards) keep their existing
         * rules; malformed ids are dropped. Ability-Blacklist ids missing
         * from the live pool are dropped; chance multipliers clamp to
         * {@code [0.0, 10.0]} with NaN falling back to {@code 1.0}.
         *
         * @param abilityPoolSize live Ability pool size (upper count bound)
         * @param knownAbilityIds live Ability ids, the Ability-Blacklist allowlist
         */
        Instance clamped(int abilityPoolSize, List<String> knownAbilityIds) {
            List<String> warnings = new ArrayList<>();
            Instance fixed = clamped(abilityPoolSize, knownAbilityIds, warnings);
            for (String warning : warnings) {
                LOGGER.warn(warning);
            }
            return fixed;
        }

        /**
         * Clamp worker collecting warnings instead of logging, so tests pin
         * the warnings without a log harness. Idempotent: clamping a clamped
         * instance changes nothing and warns nothing.
         */
        Instance clamped(int abilityPoolSize, List<String> knownAbilityIds, List<String> warnings) {
            int upperCount = Math.max(1, abilityPoolSize);
            TierConfig cinderFixed = clampedTier("cinder", cinder, MobTier.CINDER, upperCount, warnings);
            TierConfig shadeFixed = clampedTier("shade", shade, MobTier.SHADE, upperCount, warnings);
            TierConfig doomFixed = clampedTier("doom", doom, MobTier.DOOM, upperCount, warnings);
            TierConfig voidFixed = clampedTier("void", voidTier, MobTier.VOID, upperCount, warnings);
            double total = voidFixed.spawnChance() + doomFixed.spawnChance()
                    + shadeFixed.spawnChance() + cinderFixed.spawnChance();
            if (total > 1.0) {
                warnings.add("Config field 'spawnChance' tiers sum to " + total
                        + " — exceeds 1.0; these chances are renormalised by the roller to a 100% total. "
                        + "Roll order is void, doom, shade, cinder.");
            }
            return toBuilder()
                    .cinder(cinderFixed).shade(shadeFixed).doom(doomFixed).voidTier(voidFixed)
                    .hurtEffectDuration(clampRange("hurtEffectDuration", hurtEffectDuration, 1, MAX_EFFECT_DURATION, warnings))
                    .hurtEffectAmplifier(clampRange("hurtEffectAmplifier", hurtEffectAmplifier, 0, MAX_AMPLIFIER, warnings))
                    .tickEffectDuration(clampRange("tickEffectDuration", tickEffectDuration, 1, MAX_EFFECT_DURATION, warnings))
                    .tickEffectAmplifier(clampRange("tickEffectAmplifier", tickEffectAmplifier, 0, MAX_AMPLIFIER, warnings))
                    .infernoFireSeconds(clampRange("infernoFireSeconds", infernoFireSeconds, 1, MAX_FIRE_SECONDS, warnings))
                    .acidArmorDamage(clampRange("acidArmorDamage", acidArmorDamage, 1, MAX_ARMOR_DAMAGE, warnings))
                    .combustExplosionPower(clampExplosion(combustExplosionPower, warnings))
                    .worldBlacklist(clampedBlacklist("worldBlacklist", worldBlacklist, warnings))
                    .mobBlacklist(clampedBlacklist("mobBlacklist", mobBlacklist, warnings))
                    .disabledAbilities(clampedAbilities(knownAbilityIds, warnings))
                    .worldChanceMultipliers(clampedChanceMultipliers(worldChanceMultipliers, warnings))
                    .build();
        }

        private static TierConfig clampedTier(String name, TierConfig tier, MobTier fallback,
                                              int upperCount, List<String> warnings) {
            if (tier == null) {
                warnings.add("Config field '" + name + "' is missing — using defaults " + tierDefaults(fallback) + ".");
                return tierDefaults(fallback);
            }
            double chance = tier.spawnChance();
            if (Double.isNaN(chance) || chance <= 0) {
                warnings.add("Config field '" + name + ".spawnChance' out of range (" + chance
                        + ") — using default " + fallback.spawnChance() + ".");
                chance = fallback.spawnChance();
            } else if (chance > 1) {
                warnings.add("Config field '" + name + ".spawnChance' out of range (" + chance
                        + ") — clamped to 1.0.");
                chance = 1.0;
            }
            int count = Math.min(Math.max(tier.abilityCount(), 1), upperCount);
            if (count != tier.abilityCount()) {
                warnings.add("Config field '" + name + ".abilityCount' out of range (" + tier.abilityCount()
                        + ") — clamped to " + count + ".");
            }
            double health = clampMultiplier(name + ".healthMultiplier", tier.healthMultiplier(), warnings);
            double xp = clampMultiplier(name + ".xpMultiplier", tier.xpMultiplier(), warnings);
            return new TierConfig(chance, count, health, xp);
        }

        private static double clampMultiplier(String field, double value, List<String> warnings) {
            if (Double.isNaN(value) || value < 1.0) {
                warnings.add("Config field '" + field + "' out of range (" + value
                        + ") — clamped to 1.0.");
                return 1.0;
            }
            if (value > MAX_MULTIPLIER) {
                warnings.add("Config field '" + field + "' out of range (" + value
                        + ") — clamped to " + MAX_MULTIPLIER + ".");
                return MAX_MULTIPLIER;
            }
            return value;
        }

        private static int clampRange(String field, int value, int min, int max, List<String> warnings) {
            if (value < min || value > max) {
                int fixed = Math.min(Math.max(value, min), max);
                warnings.add("Config field '" + field + "' out of range (" + value
                        + ") — clamped to " + fixed + ".");
                return fixed;
            }
            return value;
        }

        private static float clampExplosion(float power, List<String> warnings) {
            if (Float.isNaN(power) || power < MIN_EXPLOSION_POWER || power > MAX_EXPLOSION_POWER) {
                float fixed = Float.isNaN(power) ? MIN_EXPLOSION_POWER
                        : Math.min(Math.max(power, MIN_EXPLOSION_POWER), MAX_EXPLOSION_POWER);
                warnings.add("Config field 'combustExplosionPower' out of range (" + power
                        + ") — clamped to " + fixed + ".");
                return fixed;
            }
            return power;
        }

        private static List<String> clampedBlacklist(String field, List<String> blacklist, List<String> warnings) {
            List<String> normalised = normaliseEntries(blacklist);
            List<String> kept = normalised.stream().filter(Instance::isValidBlacklistEntry).toList();
            if (kept.size() != normalised.size()) {
                warnings.add("Config field '" + field + "' dropped malformed ids " + normalised
                        + " — kept " + kept + ".");
            }
            return kept;
        }

        /**
         * Drops Ability ids that are not registered in the live pool — a typo
         * must not silently change nothing. Valid entries are kept; warnings
         * name the dropped ids.
         */
        private List<String> clampedAbilities(List<String> knownAbilityIds, List<String> warnings) {
            List<String> normalised = normaliseEntries(disabledAbilities);
            if (normalised.isEmpty()) return List.of();
            Set<String> known = knownAbilityIds == null ? Set.of() : Set.copyOf(knownAbilityIds);
            List<String> kept = normalised.stream().filter(known::contains).toList();
            if (kept.size() != normalised.size()) {
                warnings.add("Config field 'disabledAbilities' dropped unknown ids "
                        + normalised.stream().filter(id -> !known.contains(id)).toList()
                        + " — kept " + kept + ".");
            }
            return kept;
        }

        /**
         * Normalises the per-dimension multiplier map: malformed dimension ids
         * and non-numeric values are dropped with one warning, values clamp to
         * {@code [0.0, 10.0]}, and NaN falls back to the neutral {@code 1.0}.
         * Keys deliberately share the blacklist entry grammar
         * ({@link #isValidBlacklistEntry}): dimension ids are resource ids,
         * and wildcard keys ({@code namespace:*}, {@code *}) are what
         * {@link #candidateKeys} precedence matches against.
         */
        private static Map<String, Double> clampedChanceMultipliers(
                Map<String, Double> multipliers, List<String> warnings) {
            if (multipliers == null || multipliers.isEmpty()) return Map.of();
            Map<String, Double> kept = new LinkedHashMap<>();
            for (Map.Entry<String, Double> entry : multipliers.entrySet()) {
                String key = entry.getKey() == null ? "" : entry.getKey().trim();
                if (!isValidBlacklistEntry(key) || entry.getValue() == null) {
                    warnings.add("Config field 'worldChanceMultipliers' dropped malformed entry '"
                            + entry.getKey() + "'.");
                    continue;
                }
                double value = entry.getValue();
                double fixed = Double.isNaN(value) ? 1.0
                        : Math.min(Math.max(value, 0.0), MAX_CHANCE_MULTIPLIER);
                if (fixed != value) {
                    warnings.add("Config field 'worldChanceMultipliers." + key + "' out of range ("
                            + value + ") — clamped to " + fixed + ".");
                }
                kept.put(key, fixed);
            }
            return Collections.unmodifiableMap(kept);
        }

        /** Returns a copy with a new showNametags value. */
        public Instance withShowNametags(boolean show) {
            return toBuilder().showNametags(show).build();
        }

        /**
         * Returns a copy with a new world blacklist.
         * The list is defensively copied and normalised (trimmed, blanks
         * removed, duplicates collapsed preserving first-seen order).
         */
        public Instance withWorldBlacklist(List<String> blacklist) {
            return withLists(normaliseEntries(blacklist), mobBlacklist, disabledAbilities);
        }

        /**
         * Returns true if the given world identifier is on the blacklist.
         * {@code worldId} should be the string form of a dimension's
         * resource location (e.g. {@code "minecraft:overworld"}).
         * Exact entries match themselves; a {@code namespace:*} entry
         * matches every dimension under that namespace (e.g.
         * {@code "backrooms:*"} covers all 72 Backrooms dimensions) and
         * {@code "*"} matches every dimension.
         * Matching is case-sensitive and trims the input.
         */
        public boolean isWorldBlacklisted(String worldId) {
            return isListed(worldBlacklist, worldId);
        }

        /**
         * Returns a copy with a new Mob Blacklist.
         * The list is defensively copied and normalised (trimmed, blanks
         * removed, duplicates collapsed preserving first-seen order).
         */
        public Instance withMobBlacklist(List<String> blacklist) {
            return withLists(worldBlacklist, normaliseEntries(blacklist), disabledAbilities);
        }

        /**
         * Returns true if the given entity type id is on the Mob Blacklist.
         * {@code entityId} should be the string form of an entity type's
         * resource location (e.g. {@code "minecraft:spider"}).
         * Exact entries match themselves; {@code namespace:*} matches every
         * type under that namespace and {@code "*"} matches every type.
         * Matching is case-sensitive and trims the input.
         */
        public boolean isMobBlacklisted(String entityId) {
            return isListed(mobBlacklist, entityId);
        }

        /**
         * Returns true if the given Ability id is on the Ability Blacklist.
         * Disabled Abilities are never newly drawn — natural rolls, Rupture
         * split copies and Bequest migration skip them; already-rolled mobs
         * keep theirs. Matching is case-sensitive and trims the input.
         */
        public boolean isAbilityDisabled(String id) {
            return isListedExact(disabledAbilities, id);
        }

        /**
         * Returns a copy with a new Ability Blacklist.
         * The list is defensively copied and normalised (trimmed, blanks
         * removed, duplicates collapsed preserving first-seen order).
         */
        public Instance withDisabledAbilities(List<String> ids) {
            return withLists(worldBlacklist, mobBlacklist, normaliseEntries(ids));
        }

        /**
         * Returns the chance multiplier for the given dimension id:
         * exact matches win over a {@code namespace:*} wildcard, which wins
         * over {@code *}; an absent dimension uses the neutral {@code 1.0}.
         */
        public double chanceMultiplier(String worldId) {
            if (worldId == null || worldChanceMultipliers == null) return 1.0;
            for (String key : candidateKeys(worldId.trim())) {
                Double value = worldChanceMultipliers.get(key);
                if (value != null) return value;
            }
            return 1.0;
        }

        /** Returns the tier config matching the given enum member. */
        public TierConfig forTier(MobTier tier) {
            return switch (tier) {
                case CINDER -> cinder;
                case SHADE -> shade;
                case DOOM -> doom;
                case VOID -> voidTier;
            };
        }

        /** Per-tier defaults built from the enum's numbers — one direction only, no cycle. */
        private static TierConfig tierDefaults(MobTier tier) {
            return new TierConfig(tier.spawnChance(), tier.abilityCount(),
                    tier.healthMultiplier(), tier.xpMultiplier());
        }

        /** Sensible default values — per-tier numbers come from {@link MobTier} getters. */
        public static Instance defaults() {
            return new Instance(
                    tierDefaults(MobTier.CINDER),
                    tierDefaults(MobTier.SHADE),
                    tierDefaults(MobTier.DOOM),
                    tierDefaults(MobTier.VOID),
                    60, 0,   // hurt: 3s, level I
                    60, 0,   // tick: 3s, level I
                    5,       // infernoFireSeconds
                    4,       // acidArmorDamage
                    4.0f,    // combustExplosionPower
                    false,   // showNametags
                    List.of(),// worldBlacklist — empty by default (mod active everywhere)
                    List.of(),// mobBlacklist — empty by default (every hostile mob can infuse)
                    List.of(),// disabledAbilities — empty by default (every ability can be drawn)
                    Map.of(), // worldChanceMultipliers — empty by default (rate 1.0 everywhere)
                    CURRENT_CONFIG_VERSION
            );
        }

        /**
         * Backfills fields missing from an older config file (pre-2.7.0,
         * pre-mob-blacklist, pre-2.11.0) with their default values, preserving
         * all existing tier/effect settings. Called before clamping during
         * {@link ModConfig#load(List)}, so missing fields take defaults
         * rather than clamp bounds.
         * <p>
         * Older files may also carry a {@code showAnnouncements} field — Gson
         * ignores unknown fields, so the removed field is simply dropped.
         */
        Instance backfillFromDefaults() {
            if (configVersion >= CURRENT_CONFIG_VERSION) {
                // Already current — just ensure the collections aren't null.
                Instance filled = worldBlacklist == null
                        ? withWorldBlacklist(List.of())
                        : this;
                filled = filled.mobBlacklist == null
                        ? filled.withMobBlacklist(List.of())
                        : filled;
                filled = filled.disabledAbilities == null
                        ? filled.withDisabledAbilities(List.of())
                        : filled;
                filled = filled.worldChanceMultipliers == null
                        ? filled.withChanceMultipliers(Map.of())
                        : filled;
                return filled.withMissingFieldDefaults(defaults());
            }
            // Older config — fill in the new fields with defaults.
            List<String> backfilledWorlds = (worldBlacklist == null) ? List.of() : normaliseEntries(worldBlacklist);
            List<String> backfilledMobs = (mobBlacklist == null) ? List.of() : normaliseEntries(mobBlacklist);
            List<String> backfilledAbilities = (disabledAbilities == null) ? List.of() : normaliseEntries(disabledAbilities);
            Map<String, Double> backfilledMultipliers = (worldChanceMultipliers == null)
                    ? Map.of() : worldChanceMultipliers;
            return toBuilder()
                    .worldBlacklist(backfilledWorlds)
                    .mobBlacklist(backfilledMobs)
                    .disabledAbilities(backfilledAbilities)
                    .worldChanceMultipliers(backfilledMultipliers)
                    .configVersion(CURRENT_CONFIG_VERSION)
                    .build().withMissingFieldDefaults(defaults());
        }

        /**
         * Replaces zero-valued fields with defaults — top-level
         * duration/damage/power scalars and per-tier fields alike. A field
         * missing from the JSON parses as 0, and 0 is never a valid value
         * for these fields, so 0 reliably means "missing" — unlike the
         * clamp bounds it would otherwise become. Amplifiers are
         * untouched: 0 is their valid default.
         */
        private Instance withMissingFieldDefaults(Instance defaults) {
            TierConfig cinderFilled = withTierDefaults(cinder, MobTier.CINDER);
            TierConfig shadeFilled = withTierDefaults(shade, MobTier.SHADE);
            TierConfig doomFilled = withTierDefaults(doom, MobTier.DOOM);
            TierConfig voidFilled = withTierDefaults(voidTier, MobTier.VOID);
            if (hurtEffectDuration != 0 && tickEffectDuration != 0
                    && infernoFireSeconds != 0 && acidArmorDamage != 0
                    && combustExplosionPower != 0.0f
                    && cinderFilled == cinder && shadeFilled == shade
                    && doomFilled == doom && voidFilled == voidTier) {
                return this;
            }
            return toBuilder()
                    .cinder(cinderFilled).shade(shadeFilled).doom(doomFilled).voidTier(voidFilled)
                    .hurtEffectDuration(hurtEffectDuration != 0 ? hurtEffectDuration : defaults.hurtEffectDuration())
                    .tickEffectDuration(tickEffectDuration != 0 ? tickEffectDuration : defaults.tickEffectDuration())
                    .infernoFireSeconds(infernoFireSeconds != 0 ? infernoFireSeconds : defaults.infernoFireSeconds())
                    .acidArmorDamage(acidArmorDamage != 0 ? acidArmorDamage : defaults.acidArmorDamage())
                    .combustExplosionPower(combustExplosionPower != 0.0f ? combustExplosionPower : defaults.combustExplosionPower())
                    .build();
        }

        /** TierConfig twin of {@link #withMissingFieldDefaults}: zero fields take the tier's defaults. */
        private static TierConfig withTierDefaults(TierConfig tier, MobTier fallback) {
            if (tier == null) return null;
            if (tier.spawnChance() != 0 && tier.abilityCount() != 0
                    && tier.healthMultiplier() != 0 && tier.xpMultiplier() != 0) {
                return tier;
            }
            TierConfig defaults = tierDefaults(fallback);
            return new TierConfig(
                    tier.spawnChance() != 0 ? tier.spawnChance() : defaults.spawnChance(),
                    tier.abilityCount() != 0 ? tier.abilityCount() : defaults.abilityCount(),
                    tier.healthMultiplier() != 0 ? tier.healthMultiplier() : defaults.healthMultiplier(),
                    tier.xpMultiplier() != 0 ? tier.xpMultiplier() : defaults.xpMultiplier());
        }

        /** Shared combiner behind the list mutators. */
        private Instance withLists(List<String> worlds, List<String> mobs, List<String> abilities) {
            return toBuilder().worldBlacklist(worlds).mobBlacklist(mobs).disabledAbilities(abilities).build();
        }

        private Instance withChanceMultipliers(Map<String, Double> multipliers) {
            return toBuilder().worldChanceMultipliers(multipliers).build();
        }

        /**
         * Exact-only scan behind {@link #isAbilityDisabled}: trimmed entry
         * equals trimmed id — Ability ids carry no wildcard grammar, unlike
         * {@link #isListed}. Both scans share the entry trimming here.
         */
        private static boolean isListedExact(List<String> entries, String id) {
            if (id == null || entries == null) return false;
            String trimmed = id.trim();
            for (String raw : entries) {
                if (trimmed.equals(trimmedEntry(raw))) return true;
            }
            return false;
        }

        /** Shared exact-or-wildcard scan behind {@link #isWorldBlacklisted} and {@link #isMobBlacklisted}. */
        private static boolean isListed(List<String> blacklist, String id) {
            if (id == null || blacklist == null) return false;
            List<String> keys = candidateKeys(id.trim());
            for (String raw : blacklist) {
                String entry = trimmedEntry(raw);
                if (entry != null && keys.contains(entry)) return true;
            }
            return false;
        }

        /**
         * The lookup keys for a concrete id, most specific first: exact,
         * {@code namespace:*}, then the global {@code *}. One grammar shared
         * by blacklist matching and multiplier precedence.
         */
        private static List<String> candidateKeys(String trimmedId) {
            List<String> keys = new ArrayList<>(3);
            keys.add(trimmedId);
            int colon = trimmedId.indexOf(':');
            if (colon > 0) keys.add(trimmedId.substring(0, colon) + ":*");
            keys.add("*");
            return keys;
        }

        /** Trims a raw entry, or null when it is null or blank. */
        private static String trimmedEntry(String raw) {
            if (raw == null) return null;
            String trimmed = raw.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }

        /**
         * Normalises a string list (blacklists and Ability ids): trims entries,
         * drops blanks/nulls, removes duplicates preserving first-seen order.
         * Returns an immutable list.
         */
        private static List<String> normaliseEntries(List<String> entries) {
            if (entries == null) return List.of();
            Set<String> seen = new LinkedHashSet<>();
            for (String entry : entries) {
                String trimmed = trimmedEntry(entry);
                if (trimmed != null) seen.add(trimmed);
            }
            return List.copyOf(seen);
        }
    }
}
