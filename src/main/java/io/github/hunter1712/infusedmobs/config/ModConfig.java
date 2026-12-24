package io.github.hunter1712.infusedmobs.config;

import io.github.hunter1712.infusedmobs.tier.MobTier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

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
        REPAIRED("§cConfig file was invalid — defaults are active. Your old file is at config/infusedmobs.json.bak (or .bak.1, .bak.2, … for later repairs).", false),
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

    /** Config files larger than this are refused unreadable, not read whole. */
    static final long MAX_CONFIG_BYTES = 64 * 1024;

    private static volatile Instance instance;

    /**
     * True when the last load could not read an existing file. Saves are
     * refused so a transient read failure cannot overwrite recoverable data.
     */
    private static volatile boolean readOnly;

    private static final Logger LOGGER = LoggerFactory.getLogger("infusedmobs");
    private static final Type CHANCE_MULTIPLIER_MAP = new TypeToken<Map<String, Double>>() {}.getType();
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            // Wrong-typed numbers (e.g. "spawnChance": "high" from a hand edit)
            // read as null = missing, so backfill substitutes the default and
            // the rest of the file survives. Boxed numerics keep missing/wrong-
            // typed distinct from an explicit 0. Gson otherwise lets
            // NumberFormatException escape fromJson, which would crash startup.
            .registerTypeAdapter(Double.class, (JsonDeserializer<Double>) (json, type, ctx) -> {
                try {
                    return json.getAsDouble();
                } catch (RuntimeException malformed) {
                    return null;
                }
            })
            .registerTypeAdapter(Integer.class, (JsonDeserializer<Integer>) (json, type, ctx) -> {
                try {
                    return json.getAsInt();
                } catch (RuntimeException malformed) {
                    return null;
                }
            })
            .registerTypeAdapter(int.class, (JsonDeserializer<Integer>) (json, type, ctx) -> {
                try {
                    return json.getAsInt();
                } catch (RuntimeException malformed) {
                    return 0;
                }
            })
            // Non-string/literal-leftover tokens read as "" (= present but
            // unknown) so an invalid `nametagMode` warns and falls back to
            // "hover" in clamped() instead of discarding the whole file;
            // a non-boolean legacy `showNametags` reads as null = missing.
            .registerTypeAdapter(String.class, (JsonDeserializer<String>) (json, type, ctx) -> {
                if (json.isJsonNull()) return null;
                return json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()
                        ? json.getAsString() : "";
            })
            .registerTypeAdapter(Boolean.class, (JsonDeserializer<Boolean>) (json, type, ctx) -> {
                return json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()
                        ? json.getAsBoolean() : null;
            })
            // Non-numeric multiplier values become null, then clamped() drops
            // them with a warning — one bad number must not discard the file.
            .registerTypeAdapter(CHANCE_MULTIPLIER_MAP, (JsonDeserializer<Map<String, Double>>) (json, type, ctx) -> {
                if (!json.isJsonObject()) {
                    // Non-object reads as missing like every other bad field:
                    // backfill substitutes the empty map and the file survives.
                    return null;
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
                // Size cap: a hand-edited multi-hundred-KB file is not a
                // config; refuse it via the unreadable path instead of
                // reading it whole into memory.
                if (Files.size(configPath) > MAX_CONFIG_BYTES) {
                    LOGGER.error("Config file {} exceeds {} bytes — leaving it untouched and using defaults.",
                            configPath, MAX_CONFIG_BYTES);
                    readOnly = true;
                    instance = Instance.defaults();
                    return ConfigOutcome.UNREADABLE;
                }
                String json = Files.readString(configPath);
                Instance parsed = parseOrNull(json);
                if (parsed != null) {
                    if (parsed.configVersion() > Instance.CURRENT_CONFIG_VERSION) {
                        // Newer build wrote this file. Never clamp or save:
                        // saving would stamp our version and drop fields we
                        // do not understand. Backfill IN MEMORY only (the
                        // file is untouched, readOnly blocks later saves),
                        // so a sparse/future-schema file cannot leave null
                        // tier configs that callers unbox.
                        LOGGER.warn("Config file {} is version {} (newer than supported {}); "
                                        + "loading without modification — upgrade the mod to edit it safely.",
                                configPath, parsed.configVersion(), Instance.CURRENT_CONFIG_VERSION);
                        instance = parsed.backfillFromDefaults()
                                .toBuilder().configVersion(parsed.configVersion()).build();
                        readOnly = true;
                        return ConfigOutcome.OK;
                    }
                    if (abilityPoolSize == 0) {
                        // Empty live pool (registration failed?): clamping
                        // would drop every disabled id and persist the loss.
                        // Load raw, touch nothing on disk.
                        LOGGER.warn("Ability pool is empty while loading {}; "
                                + "config loaded unclamped and the file left untouched.", configPath);
                        instance = parsed.backfillFromDefaults();
                        readOnly = true;
                        return ConfigOutcome.OK;
                    }
                    // Backfill before clamping so missing fields (parsed as
                    // null) take their defaults instead of the clamp bound.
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
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return null;
            JsonObject object = root.getAsJsonObject();
            // Per-field salvage: a wrong-typed section or list inside an
            // otherwise valid object reads as missing (backfill + clamp give
            // it the default) instead of discarding the whole file. Only
            // unparseable JSON and non-object roots take the repair path.
            salvageWrongTyped(object, JsonElement::isJsonObject,
                    "cinder", "shade", "doom", "void", "abilities");
            salvageWrongTyped(object, JsonElement::isJsonArray,
                    "worldBlacklist", "mobBlacklist", "disabledAbilities");
            JsonElement abilities = object.get("abilities");
            if (abilities != null && abilities.isJsonObject()) {
                // Section names come from the one schema declaration, so a
                // new Ability section is salvaged without a second list here.
                salvageWrongTyped(abilities.getAsJsonObject(), JsonElement::isJsonObject,
                        AbilityConfigs.sectionNames().toArray(String[]::new));
            }
            return GSON.fromJson(object, Instance.class);
        } catch (RuntimeException | StackOverflowError malformed) {
            // RuntimeException covers parsers that escape Gson's own wrapping
            // (e.g. NumberFormatException from a numeric field); a deeply
            // nested hand-edit throws StackOverflowError — both must take the
            // repair path, never crash the caller.
            return null;
        }
    }

    /** Removes values whose shape is wrong for their field, so they read as missing. */
    private static void salvageWrongTyped(JsonObject object, Predicate<JsonElement> validShape, String... keys) {
        for (String key : keys) {
            JsonElement value = object.get(key);
            if (value != null && !value.isJsonNull() && !validShape.test(value)) {
                object.remove(key);
            }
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
     * <p>
     * The candidate is backfilled and clamped BEFORE it becomes live, so a
     * null/NaN/unclamped value can never turn live (NaN would break the save
     * and stay active until reload). The assign+save pair runs under the
     * config lock. Note the lock serialises swaps only — a caller snapshotting
     * {@link #get()} outside it can still lose a concurrent edit (commands
     * run on the server thread today, so the window is theoretical). The
     * in-memory value changes even when the write fails; callers report the
     * returned outcome so the failure is never silent.
     */
    public static ConfigOutcome swapInstance(Instance newInstance) {
        return swapInstance(newInstance, FabricLoader.getInstance().getConfigDir().resolve("infusedmobs.json"));
    }

    /** Guards the assign+save pair in {@link #swapInstance(Instance, Path)}. */
    private static final Object CONFIG_LOCK = new Object();

    /** Path-taking swap behind {@link #swapInstance(Instance)}, for disk-backed tests. */
    static ConfigOutcome swapInstance(Instance newInstance, Path configPath) {
        if (newInstance == null) {
            LOGGER.warn("Refusing to swap in a null config instance.");
            return ConfigOutcome.WRITE_FAILED;
        }
        synchronized (CONFIG_LOCK) {
            java.util.List<String> knownIds =
                    io.github.hunter1712.infusedmobs.ability.AbilityRegistry.getAllAbilityIds();
            Instance fixed;
            if (knownIds.isEmpty()) {
                // Empty live pool: clamping would drop every disabled id
                // in memory (see load's empty-pool guard). Backfill only.
                LOGGER.warn("Ability pool is empty during config swap; "
                        + "swapping in backfilled config without pool clamping.");
                fixed = newInstance.backfillFromDefaults();
            } else {
                fixed = newInstance.backfillFromDefaults()
                        .clamped(Math.max(1, knownIds.size()), knownIds);
            }
            instance = fixed;
            return save(configPath) ? ConfigOutcome.OK : ConfigOutcome.WRITE_FAILED;
        }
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
        } catch (IOException | RuntimeException e) {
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
     * Numerics are boxed so a missing/wrong-typed field (null) stays
     * distinct from an explicit 0: {@code spawnChance: 0} is a literal 0%
     * (Tier never rolls), while missing takes the Tier default.
     */
    public record TierConfig(
            Double spawnChance,
            Integer abilityCount,
            Double healthMultiplier,
            Double xpMultiplier
    ) {}

    // One record per section shape below: each JSON section declares only
    // its Ability's own parameters, so single-field records are the schema.

    /** Per-Ability status tunables (Bane/Chill/Decay/Hex HURT; Ward/Frenzy/Wraith/Blight TICK). */
    public record StatusAbilityConfig(Integer durationTicks, Integer amplifier) {}

    /** Hellfire tunables: seconds the target burns. */
    public record HellfireConfig(Integer fireSeconds) {}

    /** Vitriol tunables: armour durability damage per proc. */
    public record VitriolConfig(Integer armorDamage) {}

    /** Siphon tunables: fraction of damage dealt returned as healing. */
    public record SiphonConfig(Double healFraction) {}

    /** Thorns tunables: fraction of damage taken reflected at the attacker. */
    public record ThornsConfig(Double reflectFraction) {}

    /** Combust tunables: blast power, radius factor, and falloff base/minimum damage. */
    public record CombustConfig(Double explosionPower, Double radiusFactor,
                                Double baseDamage, Double minimumDamage) {}

    /** Rupture tunables: split copies spawned on death. */
    public record RuptureConfig(Integer copyCount) {}

    /** Bequest tunables: heir-search radius in blocks. */
    public record BequestConfig(Double radius) {}

    /**
     * The per-Ability config sections: every Ability declares only its own
     * numbers here, so tuning Bane never touches Chill. Defaults preserve
     * the pre-per-Ability behaviour except Vitriol, which concentrates its
     * acid on one random armour piece at 16 durability. On/off stays the
     * Ability Blacklist, never a number.
     */
    public record AbilityConfigs(
            StatusAbilityConfig bane,
            StatusAbilityConfig chill,
            StatusAbilityConfig decay,
            StatusAbilityConfig hex,
            HellfireConfig hellfire,
            VitriolConfig vitriol,
            SiphonConfig siphon,
            ThornsConfig thorns,
            StatusAbilityConfig ward,
            StatusAbilityConfig frenzy,
            StatusAbilityConfig wraith,
            StatusAbilityConfig blight,
            RuptureConfig rupture,
            CombustConfig combust,
            BequestConfig bequest
    ) {
        // ---- Schema: the single declaration every traversal reads ----
        // Defaults, clamping, backfilling, per-section salvage, status lookup
        // and test assembly all derive from SECTIONS, in record-component
        // order (verified against the record at class init). Adding an
        // Ability section means one entry here plus its registration.

        /** Amplifier range — vanilla caps at V (4), one headroom. */
        private static final int MAX_AMPLIFIER = 5;

        /** Duration/damage ceilings — far above sane tuning, below "permanent". */
        private static final int MAX_EFFECT_DURATION = 72_000;
        private static final int MAX_FIRE_SECONDS = 3_600;
        private static final int MAX_ARMOR_DAMAGE = 10_000;

        /** Combust rails — 0.5 power is a pop, 10 dwarfs TNT (4.0). */
        private static final double MIN_EXPLOSION_POWER = 0.5;
        private static final double MAX_EXPLOSION_POWER = 10.0;
        private static final double MIN_RADIUS_FACTOR = 0.1;
        private static final double MAX_RADIUS_FACTOR = 10.0;
        private static final double MAX_DAMAGE = 1000.0;

        /** Rupture copy ceiling and Bequest radius rails. */
        private static final int MAX_COPY_COUNT = 16;
        private static final double MIN_RADIUS = 1.0;
        private static final double MAX_RADIUS = 100.0;

        /** Defaults — the numbers in force before per-Ability sections existed. */
        private static final StatusAbilityConfig STATUS_DEFAULT = new StatusAbilityConfig(60, 0);
        private static final CombustConfig COMBUST_DEFAULT = new CombustConfig(4.0, 2.0, 4.0, 1.0);

        /** One Ability section of the schema: name, accessor, default, clamp and fill. */
        private record Section<T>(String name, java.util.function.Function<AbilityConfigs, T> get,
                                  T fallback,
                                  java.util.function.BiFunction<T, List<String>, T> clamp,
                                  java.util.function.BiFunction<T, T, T> fill) {}

        private static Section<StatusAbilityConfig> statusSection(
                String name, java.util.function.Function<AbilityConfigs, StatusAbilityConfig> get) {
            return new Section<>(name, get, STATUS_DEFAULT,
                    (section, warnings) -> clampedStatus("abilities." + name, section, STATUS_DEFAULT, warnings),
                    AbilityConfigs::filledStatus);
        }

        /** A one-field int section: clamp the field, fill it when missing. */
        private static <T> Section<T> intSection(
                String name, java.util.function.Function<AbilityConfigs, T> get,
                java.util.function.Function<Integer, T> make, java.util.function.Function<T, Integer> field,
                String fieldName, int min, int max, int fallback) {
            return new Section<>(name, get, make.apply(fallback),
                    (section, warnings) -> section == null
                            ? missingSection("abilities." + name, make.apply(fallback), warnings)
                            : make.apply(clampInt("abilities." + name + "." + fieldName,
                                    field.apply(section), min, max, fallback, warnings)),
                    (section, fb) -> section == null ? fb
                            : make.apply(field.apply(section) != null ? field.apply(section) : field.apply(fb)));
        }

        /** A one-field double section: clamp the field, fill it when missing. */
        private static <T> Section<T> doubleSection(
                String name, java.util.function.Function<AbilityConfigs, T> get,
                java.util.function.Function<Double, T> make, java.util.function.Function<T, Double> field,
                String fieldName, double min, double max, double fallback) {
            return new Section<>(name, get, make.apply(fallback),
                    (section, warnings) -> section == null
                            ? missingSection("abilities." + name, make.apply(fallback), warnings)
                            : make.apply(clampDouble("abilities." + name + "." + fieldName,
                                    field.apply(section), min, max, fallback, warnings)),
                    (section, fb) -> section == null ? fb
                            : make.apply(field.apply(section) != null ? field.apply(section) : field.apply(fb)));
        }

        /** The fifteen Ability sections, in {@link AbilityConfigs} component order. */
        private static final List<Section<?>> SECTIONS = List.of(
                statusSection("bane", AbilityConfigs::bane),
                statusSection("chill", AbilityConfigs::chill),
                statusSection("decay", AbilityConfigs::decay),
                statusSection("hex", AbilityConfigs::hex),
                intSection("hellfire", AbilityConfigs::hellfire, HellfireConfig::new,
                        HellfireConfig::fireSeconds, "fireSeconds", 1, MAX_FIRE_SECONDS, 5),
                intSection("vitriol", AbilityConfigs::vitriol, VitriolConfig::new,
                        VitriolConfig::armorDamage, "armorDamage", 1, MAX_ARMOR_DAMAGE, 16),
                doubleSection("siphon", AbilityConfigs::siphon, SiphonConfig::new,
                        SiphonConfig::healFraction, "healFraction", 0.0, 1.0, 1.0),
                doubleSection("thorns", AbilityConfigs::thorns, ThornsConfig::new,
                        ThornsConfig::reflectFraction, "reflectFraction", 0.0, 1.0, 0.15),
                statusSection("ward", AbilityConfigs::ward),
                statusSection("frenzy", AbilityConfigs::frenzy),
                statusSection("wraith", AbilityConfigs::wraith),
                statusSection("blight", AbilityConfigs::blight),
                intSection("rupture", AbilityConfigs::rupture, RuptureConfig::new,
                        RuptureConfig::copyCount, "copyCount", 1, MAX_COPY_COUNT, 2),
                new Section<>("combust", AbilityConfigs::combust, COMBUST_DEFAULT,
                        (section, warnings) -> section == null
                                ? missingSection("abilities.combust", COMBUST_DEFAULT, warnings)
                                : clampedCombust(section, COMBUST_DEFAULT, warnings),
                        AbilityConfigs::filledCombust),
                doubleSection("bequest", AbilityConfigs::bequest, BequestConfig::new,
                        BequestConfig::radius, "radius", MIN_RADIUS, MAX_RADIUS, 8.0));

        private static final java.lang.reflect.Constructor<AbilityConfigs> CANONICAL = canonicalConstructor();

        static {
            String[] components = Arrays.stream(AbilityConfigs.class.getRecordComponents())
                    .map(java.lang.reflect.RecordComponent::getName).toArray(String[]::new);
            String[] declared = SECTIONS.stream().map(Section::name).toArray(String[]::new);
            if (!Arrays.equals(components, declared)) {
                throw new IllegalStateException("AbilityConfigs schema drifted from record components: "
                        + Arrays.toString(declared) + " vs " + Arrays.toString(components));
            }
        }

        private static java.lang.reflect.Constructor<AbilityConfigs> canonicalConstructor() {
            try {
                Class<?>[] types = Arrays.stream(AbilityConfigs.class.getRecordComponents())
                        .map(java.lang.reflect.RecordComponent::getType).toArray(Class[]::new);
                return AbilityConfigs.class.getDeclaredConstructor(types);
            } catch (NoSuchMethodException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        /** Assembles a record from schema-ordered values (see {@link #SECTIONS}). */
        private static AbilityConfigs build(List<?> values) {
            try {
                return CANONICAL.newInstance(values.toArray());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("AbilityConfigs schema values do not fit the record", e);
            }
        }

        /** The schema's section names, in declaration order — the one home salvage reads. */
        public static List<String> sectionNames() {
            return SECTIONS.stream().map(Section::name).toList();
        }

        /** A copy with one named section replaced — assembly through the schema, for builders and tests. */
        public AbilityConfigs withSection(String name, Object section) {
            List<Object> values = new ArrayList<>(SECTIONS.size());
            boolean found = false;
            for (Section<?> spec : SECTIONS) {
                if (spec.name().equals(name)) {
                    values.add(section);
                    found = true;
                } else {
                    values.add(spec.get().apply(this));
                }
            }
            if (!found) {
                throw new IllegalArgumentException("Unknown ability config section: '" + name + "'");
            }
            return build(values);
        }

        /** Defaults — the numbers in force before per-Ability sections existed. */
        public static AbilityConfigs defaults() {
            List<Object> values = new ArrayList<>(SECTIONS.size());
            for (Section<?> spec : SECTIONS) values.add(spec.fallback());
            return build(values);
        }

        /**
         * The status section for one of the eight status Abilities, or null
         * for any other id — derived from the schema, so firing code never
         * branches per Ability.
         */
        public StatusAbilityConfig status(String abilityId) {
            if (abilityId == null) return null;
            for (Section<?> spec : SECTIONS) {
                if (spec.name().equals(abilityId) && spec.fallback() instanceof StatusAbilityConfig) {
                    return (StatusAbilityConfig) (Object) spec.get().apply(this);
                }
            }
            return null;
        }

        /** Returns a clamped copy; warnings name each fix (see {@link #clampInt}). */
        AbilityConfigs clamped(List<String> warnings) {
            List<Object> values = new ArrayList<>(SECTIONS.size());
            for (Section<?> spec : SECTIONS) {
                values.add(clampSection(spec, spec.get().apply(this), warnings));
            }
            return build(values);
        }

        @SuppressWarnings("unchecked")
        private static <T> T clampSection(Section<T> spec, Object section, List<String> warnings) {
            return spec.clamp().apply((T) section, warnings);
        }

        /** Rim damage never exceeds point-blank damage, or the falloff goes flat. */
        private static CombustConfig clampedCombust(CombustConfig section, CombustConfig fallback,
                                                    List<String> warnings) {
            double base = clampDouble("abilities.combust.baseDamage", section.baseDamage(),
                    0.0, MAX_DAMAGE, fallback.baseDamage(), warnings);
            double minimum = clampDouble("abilities.combust.minimumDamage", section.minimumDamage(),
                    0.0, MAX_DAMAGE, fallback.minimumDamage(), warnings);
            if (minimum > base) {
                warnings.add("Config field 'abilities.combust.minimumDamage' (" + minimum
                        + ") exceeds baseDamage (" + base + ") — clamped to " + base + ".");
                minimum = base;
            }
            return new CombustConfig(
                    clampDouble("abilities.combust.explosionPower", section.explosionPower(),
                            MIN_EXPLOSION_POWER, MAX_EXPLOSION_POWER,
                            fallback.explosionPower(), warnings),
                    clampDouble("abilities.combust.radiusFactor", section.radiusFactor(),
                            MIN_RADIUS_FACTOR, MAX_RADIUS_FACTOR,
                            fallback.radiusFactor(), warnings),
                    base, minimum);
        }

        private static StatusAbilityConfig clampedStatus(String name, StatusAbilityConfig section,
                                                         StatusAbilityConfig fallback,
                                                         List<String> warnings) {
            if (section == null) {
                return missingSection(name, fallback, warnings);
            }
            return new StatusAbilityConfig(
                    clampInt(name + ".durationTicks", section.durationTicks(), 1, MAX_EFFECT_DURATION,
                            fallback.durationTicks(), warnings),
                    clampInt(name + ".amplifier", section.amplifier(), 0, MAX_AMPLIFIER,
                            fallback.amplifier(), warnings));
        }

        private static <T> T missingSection(String name, T fallback, List<String> warnings) {
            warnings.add("Config field '" + name + "' is missing — using its defaults.");
            return fallback;
        }

        /** Returns a copy with null sections/fields replaced by the given defaults (backfill). */
        AbilityConfigs filledFrom(AbilityConfigs defaults) {
            List<Object> values = new ArrayList<>(SECTIONS.size());
            for (Section<?> spec : SECTIONS) {
                values.add(fillSection(spec, spec.get().apply(this), spec.get().apply(defaults)));
            }
            return build(values);
        }

        @SuppressWarnings("unchecked")
        private static <T> T fillSection(Section<T> spec, Object section, Object fallback) {
            return spec.fill().apply((T) section, (T) fallback);
        }

        private static CombustConfig filledCombust(CombustConfig section, CombustConfig fallback) {
            if (section == null) return fallback;
            return new CombustConfig(
                    section.explosionPower() != null ? section.explosionPower() : fallback.explosionPower(),
                    section.radiusFactor() != null ? section.radiusFactor() : fallback.radiusFactor(),
                    section.baseDamage() != null ? section.baseDamage() : fallback.baseDamage(),
                    section.minimumDamage() != null ? section.minimumDamage() : fallback.minimumDamage());
        }

        private static StatusAbilityConfig filledStatus(StatusAbilityConfig section,
                                                        StatusAbilityConfig fallback) {
            if (section == null) return fallback;
            return new StatusAbilityConfig(
                    section.durationTicks() != null ? section.durationTicks() : fallback.durationTicks(),
                    section.amplifier() != null ? section.amplifier() : fallback.amplifier());
        }
    }

    // Shared numeric rails: null/NaN takes the field default, numeric
    // out-of-rail values clamp to the nearest bound. One warning per fix.

    private static Integer clampInt(String field, Integer value, int min, int max, int fallback,
                                    List<String> warnings) {
        if (value == null) {
            warnings.add("Config field '" + field + "' is missing — using default " + fallback + ".");
            return fallback;
        }
        if (value < min || value > max) {
            int fixed = Math.min(Math.max(value, min), max);
            warnings.add("Config field '" + field + "' out of range (" + value
                    + ") — clamped to " + fixed + ".");
            return fixed;
        }
        return value;
    }

    private static Double clampDouble(String field, Double value, double min, double max, double fallback,
                                      List<String> warnings) {
        if (value == null || Double.isNaN(value)) {
            warnings.add("Config field '" + field + "' is missing or not a number (" + value
                    + ") — using default " + fallback + ".");
            return fallback;
        }
        if (value < min || value > max) {
            double fixed = Math.min(Math.max(value, min), max);
            warnings.add("Config field '" + field + "' out of range (" + value
                    + ") — clamped to " + fixed + ".");
            return fixed;
        }
        return value;
    }

    /** Root config object serialised to / from JSON. */
    public record Instance(
            TierConfig cinder,
            TierConfig shade,
            TierConfig doom,
            // JSON key "void" — "voidTier" because `void` is a Java keyword.
            @SerializedName("void") TierConfig voidTier,
            AbilityConfigs abilities,
            Integer tickIntervalTicks,
            Double summonRangeBlocks,
            String nametagMode,
            // Pre-v8 boolean spelling, read once for migration then nulled
            // (Gson omits nulls, so persisted v8 files carry no trace).
            @SerializedName("showNametags") Boolean legacyShowNametags,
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
        public static final class Builder {
            private TierConfig cinder;
            private TierConfig shade;
            private TierConfig doom;
            private TierConfig voidTier;
            private AbilityConfigs abilities;
            private Integer tickIntervalTicks;
            private Double summonRangeBlocks;
            private String nametagMode;
            private Boolean legacyShowNametags;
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
                abilities = src.abilities;
                tickIntervalTicks = src.tickIntervalTicks;
                summonRangeBlocks = src.summonRangeBlocks;
                nametagMode = src.nametagMode;
                legacyShowNametags = src.legacyShowNametags;
                worldBlacklist = src.worldBlacklist;
                mobBlacklist = src.mobBlacklist;
                disabledAbilities = src.disabledAbilities;
                worldChanceMultipliers = src.worldChanceMultipliers;
                configVersion = src.configVersion;
            }

            public Builder cinder(TierConfig value) { cinder = value; return this; }
            public Builder shade(TierConfig value) { shade = value; return this; }
            public Builder doom(TierConfig value) { doom = value; return this; }
            public Builder voidTier(TierConfig value) { voidTier = value; return this; }
            public Builder abilities(AbilityConfigs value) { abilities = value; return this; }
            public Builder tickIntervalTicks(Integer value) { tickIntervalTicks = value; return this; }
            public Builder summonRangeBlocks(Double value) { summonRangeBlocks = value; return this; }
            public Builder nametagMode(String value) { nametagMode = value; return this; }
            public Builder legacyShowNametags(Boolean value) { legacyShowNametags = value; return this; }
            public Builder worldBlacklist(List<String> value) { worldBlacklist = value; return this; }
            public Builder mobBlacklist(List<String> value) { mobBlacklist = value; return this; }
            public Builder disabledAbilities(List<String> value) { disabledAbilities = value; return this; }
            public Builder worldChanceMultipliers(Map<String, Double> value) { worldChanceMultipliers = value; return this; }
            public Builder configVersion(int value) { configVersion = value; return this; }

            /** Replaces one Ability section through the schema (see {@link AbilityConfigs#withSection}). */
            public Builder abilitySection(String name, Object section) {
                AbilityConfigs current = abilities != null ? abilities : AbilityConfigs.defaults();
                abilities = current.withSection(name, section);
                return this;
            }

            public Builder bane(StatusAbilityConfig value) { return abilitySection("bane", value); }
            public Builder chill(StatusAbilityConfig value) { return abilitySection("chill", value); }
            public Builder decay(StatusAbilityConfig value) { return abilitySection("decay", value); }
            public Builder hex(StatusAbilityConfig value) { return abilitySection("hex", value); }
            public Builder hellfire(HellfireConfig value) { return abilitySection("hellfire", value); }
            public Builder vitriol(VitriolConfig value) { return abilitySection("vitriol", value); }
            public Builder siphon(SiphonConfig value) { return abilitySection("siphon", value); }
            public Builder thorns(ThornsConfig value) { return abilitySection("thorns", value); }
            public Builder ward(StatusAbilityConfig value) { return abilitySection("ward", value); }
            public Builder frenzy(StatusAbilityConfig value) { return abilitySection("frenzy", value); }
            public Builder wraith(StatusAbilityConfig value) { return abilitySection("wraith", value); }
            public Builder blight(StatusAbilityConfig value) { return abilitySection("blight", value); }
            public Builder rupture(RuptureConfig value) { return abilitySection("rupture", value); }
            public Builder combust(CombustConfig value) { return abilitySection("combust", value); }
            public Builder bequest(BequestConfig value) { return abilitySection("bequest", value); }

            public Instance build() {
                return new Instance(cinder, shade, doom, voidTier,
                        abilities, tickIntervalTicks, summonRangeBlocks, nametagMode, legacyShowNametags,
                        worldBlacklist, mobBlacklist, disabledAbilities, worldChanceMultipliers, configVersion);
            }
        }

        /** Starts a copy-builder seeded from this Instance. */
        public Builder toBuilder() {
            return new Builder(this);
        }

        /** Bump when config fields change so {@link #backfillFromDefaults()} knows what to fill. */
        static final int CURRENT_CONFIG_VERSION = 8;  // v1 = 2.6.0, v2 = 2.7.0 (worldBlacklist), v3 = announcements removed, v4 = mobBlacklist, v5 = void tier, v6 = ability blacklist + chance multipliers, v7 = per-Ability sections + tick interval/summon range (shared fields dropped, spawnChance 0 literal), v8 = nametagMode replaces showNametags (legacy boolean migrates true->on, false->off)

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
            // One colon with non-empty halves (extra colons never match a
            // real id), and both halves in the lowercase resource-id
            // charset — ids are lowercase and matching is case-sensitive,
            // so `Minecraft:Overworld` or `minecraft:overworld!` could
            // never match and must be refused instead of saved inert.
            int colon = trimmed.indexOf(':');
            if (colon <= 0 || colon >= trimmed.length() - 1) return false;
            if (trimmed.indexOf(':', colon + 1) != -1) return false;
            String namespace = trimmed.substring(0, colon);
            String path = trimmed.substring(colon + 1);
            if (!isResourceIdPart(namespace, false)) return false;
            return path.equals("*") || isResourceIdPart(path, true);
        }

        /** Lowercase resource-id charset: namespace {@code [a-z0-9_.-]}, path also {@code /}. */
        private static boolean isResourceIdPart(String part, boolean path) {
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                        || c == '_' || c == '-' || c == '.' || (path && c == '/');
                if (!ok) return false;
            }
            return !part.isEmpty();
        }

        /** Health/XP multiplier ceiling — far above any sane tuning, low enough to avoid overflow. */
        private static final double MAX_MULTIPLIER = 1000.0;

        /** Per-dimension chance multiplier ceiling — 10× the default rate is already extreme. */
        private static final double MAX_CHANCE_MULTIPLIER = 10.0;

        /** Tick-interval and summon-range rails — a 60s shared clock and a 100-block reach are already extreme. */
        private static final int MAX_TICK_INTERVAL = 1200;
        private static final double MIN_SUMMON_RANGE = 1.0;
        private static final double MAX_SUMMON_RANGE = 100.0;

        /**
         * Returns a copy with every out-of-range value clamped to its nearest
         * bound, logging one warning per fix naming the field with old and new
         * values. A single bad field no longer discards the whole file.
         * <p>
         * Bounds: Tier spawn chance in [0, 1] (explicit 0 disables the Tier;
         * missing/NaN takes the Tier default), per-Tier ability count in
         * [1, {@code abilityPoolSize}], multipliers in [1, 1000] (missing/NaN
         * takes the Tier default, otherwise the nearest bound), and each
         * per-Ability number at its own rail (see {@link AbilityConfigs}).
         * Missing sections/fields take defaults; malformed blacklist ids
         * (including {@code namespace:*} and {@code *} wildcards) are
         * dropped as before. Ability-Blacklist ids missing from the live
         * pool are dropped; chance multipliers clamp to {@code [0.0, 10.0]}
         * with NaN falling back to {@code 1.0}.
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
         * the warnings without a log harness. Value-idempotent: clamping a
         * clamped instance changes nothing. The spawn-sum warning is the one
         * exception — a &gt;1.0 total is legal (the roller renormalises), so it
         * warns on every clamp by design, not as a fix.
         */
        Instance clamped(int abilityPoolSize, List<String> knownAbilityIds, List<String> warnings) {
            int upperCount = Math.max(1, abilityPoolSize);
            // Tier fields clamp by iterating the Tier enum — one traversal,
            // so a new Tier cannot be forgotten in a hand-listed fourth copy.
            Builder builder = toBuilder();
            double total = 0.0;
            for (MobTier tier : MobTier.values()) {
                TierConfig fixed = clampedTier(tierJsonName(tier), forTier(tier), tier, upperCount, warnings);
                applyTier(builder, tier, fixed);
                total += fixed.spawnChance();
            }
            if (total > 1.0) {
                warnings.add("Config field 'spawnChance' tiers sum to " + total
                        + " — exceeds 1.0; these chances are renormalised by the roller to a 100% total. "
                        + "Roll order is void, doom, shade, cinder.");
            }
            AbilityConfigs abilitiesFixed;
            if (abilities == null) {
                warnings.add("Config field 'abilities' is missing — using its defaults.");
                abilitiesFixed = AbilityConfigs.defaults();
            } else {
                abilitiesFixed = abilities.clamped(warnings);
            }
            return builder
                    .abilities(abilitiesFixed)
                    .tickIntervalTicks(clampInt("tickIntervalTicks", tickIntervalTicks, 1, MAX_TICK_INTERVAL, 20, warnings))
                    .summonRangeBlocks(clampDouble("summonRangeBlocks", summonRangeBlocks,
                            MIN_SUMMON_RANGE, MAX_SUMMON_RANGE, 10.0, warnings))
                    .nametagMode(clampedNametagMode(warnings))
                    .legacyShowNametags(null)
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
            double chance = clampDouble(name + ".spawnChance", tier.spawnChance(), 0.0, 1.0,
                    fallback.spawnChance(), warnings);
            int count = clampInt(name + ".abilityCount", tier.abilityCount(), 1, upperCount,
                    fallback.abilityCount(), warnings);
            double health = clampDouble(name + ".healthMultiplier", tier.healthMultiplier(), 1.0,
                    MAX_MULTIPLIER, fallback.healthMultiplier(), warnings);
            double xp = clampDouble(name + ".xpMultiplier", tier.xpMultiplier(), 1.0,
                    MAX_MULTIPLIER, fallback.xpMultiplier(), warnings);
            return new TierConfig(chance, count, health, xp);
        }

        private static List<String> clampedBlacklist(String field, List<String> blacklist, List<String> warnings) {
            List<String> normalised = normaliseEntries(blacklist);
            List<String> kept = normalised.stream().filter(Instance::isValidBlacklistEntry).toList();
            if (kept.size() != normalised.size()) {
                warnings.add("Config field '" + field + "' dropped malformed ids "
                        + normalised.stream().filter(id -> !isValidBlacklistEntry(id)).toList()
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
            Set<String> known = knownAbilityIds == null ? Set.of()
                    : new java.util.HashSet<>(knownAbilityIds.stream()
                            .filter(java.util.Objects::nonNull).toList());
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

        /**
         * The mode this Instance acts on: the configured value, the legacy
         * boolean migrated, or — for a missing/unknown value that bypassed
         * clamping — the {@code hover} default. Never null.
         */
        public NametagMode effectiveNametagMode() {
            NametagMode parsed = NametagMode.parse(resolvedNametagMode());
            return parsed != null ? parsed : NametagMode.HOVER;
        }

        /** Raw mode before validation: legacy boolean migrates, missing defaults to hover. */
        private String resolvedNametagMode() {
            if (nametagMode != null) return nametagMode;
            if (legacyShowNametags != null) {
                return legacyShowNametags ? NametagMode.ON.id() : NametagMode.OFF.id();
            }
            return NametagMode.HOVER.id();
        }

        /** Validates the mode: migration is silent, missing/unknown warns and takes hover. */
        private String clampedNametagMode(List<String> warnings) {
            if (nametagMode == null && legacyShowNametags == null) {
                warnings.add("Config field 'nametagMode' is missing — using default \"hover\".");
                return NametagMode.HOVER.id();
            }
            NametagMode parsed = NametagMode.parse(resolvedNametagMode());
            if (parsed == null) {
                warnings.add("Config field 'nametagMode' has unknown value \"" + nametagMode
                        + "\" — using default \"hover\" (legal values: \"off\", \"on\", \"hover\").");
                return NametagMode.HOVER.id();
            }
            return parsed.id();
        }

        /** Returns a copy with a new nametag mode. */
        public Instance withNametagMode(NametagMode mode) {
            return toBuilder().nametagMode(mode.id()).legacyShowNametags(null).build();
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

        /** JSON field name per Tier ("void" — {@code voidTier} is the Java field). */
        private static String tierJsonName(MobTier tier) {
            return tier == MobTier.VOID ? "void" : tier.name().toLowerCase();
        }

        /** The one Tier-to-Builder-field mapping behind the tier traversals. */
        private static void applyTier(Builder builder, MobTier tier, TierConfig config) {
            switch (tier) {
                case CINDER -> builder.cinder(config);
                case SHADE -> builder.shade(config);
                case DOOM -> builder.doom(config);
                case VOID -> builder.voidTier(config);
            }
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
                    AbilityConfigs.defaults(),
                    20,    // tickIntervalTicks — the shared TICK clock, 1s
                    10.0,  // summonRangeBlocks
                    NametagMode.HOVER.id(),  // nametagMode
                    null,   // legacyShowNametags — no pre-v8 boolean to migrate
                    List.of(),// worldBlacklist — empty by default (mod active everywhere)
                    List.of(),// mobBlacklist — empty by default (every hostile mob can infuse)
                    List.of(),// disabledAbilities — empty by default (every ability can be drawn)
                    Map.of(), // worldChanceMultipliers — empty by default (rate 1.0 everywhere)
                    CURRENT_CONFIG_VERSION
            );
        }

        /**
         * Backfills fields missing from an older config file with their
         * default values, preserving all existing settings, and stamps the
         * current config version. Called before clamping during
         * {@link ModConfig#load(List)}, so missing fields take defaults
         * rather than clamp bounds.
         * <p>
         * Missing/wrong-typed fields parse as null (boxed numerics) and are
         * filled here; an explicit 0 is a real value (e.g. a disabled Tier's
         * {@code spawnChance: 0}) and survives for clamping. Unknown fields
         * from older files (the removed shared hurt/tick fields included)
         * are dropped by Gson — no auto-migration of their values, except
         * the pre-v8 {@code showNametags} boolean, which becomes
         * {@code nametagMode} ({@code true} to {@code "on"}, {@code false}
         * to {@code "off"}) when no mode is present.
         */
        Instance backfillFromDefaults() {
            Instance defaults = defaults();
            Builder builder = toBuilder();
            for (MobTier tier : MobTier.values()) {
                applyTier(builder, tier, withTierDefaults(forTier(tier), tier));
            }
            return builder
                    .abilities(abilities == null ? defaults.abilities()
                            : abilities.filledFrom(defaults.abilities()))
                    .tickIntervalTicks(tickIntervalTicks != null ? tickIntervalTicks
                            : defaults.tickIntervalTicks())
                    .summonRangeBlocks(summonRangeBlocks != null ? summonRangeBlocks
                            : defaults.summonRangeBlocks())
                    .nametagMode(resolvedNametagMode())
                    .legacyShowNametags(null)
                    .worldBlacklist(worldBlacklist == null ? List.of() : worldBlacklist)
                    .mobBlacklist(mobBlacklist == null ? List.of() : mobBlacklist)
                    .disabledAbilities(disabledAbilities == null ? List.of() : disabledAbilities)
                    .worldChanceMultipliers(worldChanceMultipliers == null ? Map.of() : worldChanceMultipliers)
                    .configVersion(CURRENT_CONFIG_VERSION)
                    .build();
        }

        /** Null tier fields take the tier's defaults; a null tier stays null for clamping to report. */
        private static TierConfig withTierDefaults(TierConfig tier, MobTier fallback) {
            if (tier == null) return null;
            if (tier.spawnChance() != null && tier.abilityCount() != null
                    && tier.healthMultiplier() != null && tier.xpMultiplier() != null) {
                return tier;
            }
            TierConfig defaults = tierDefaults(fallback);
            return new TierConfig(
                    tier.spawnChance() != null ? tier.spawnChance() : defaults.spawnChance(),
                    tier.abilityCount() != null ? tier.abilityCount() : defaults.abilityCount(),
                    tier.healthMultiplier() != null ? tier.healthMultiplier() : defaults.healthMultiplier(),
                    tier.xpMultiplier() != null ? tier.xpMultiplier() : defaults.xpMultiplier());
        }

        /** Shared combiner behind the list mutators. */
        private Instance withLists(List<String> worlds, List<String> mobs, List<String> abilities) {
            return toBuilder().worldBlacklist(worlds).mobBlacklist(mobs).disabledAbilities(abilities).build();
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
            if (id == null || blacklist == null || blacklist.isEmpty()) return false;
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
