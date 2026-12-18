package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.InfusedMobsMod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

import net.minecraft.server.level.ServerLevel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists the complete infused state of every rolled mob to disk so that
 * mobs keep their tier, abilities, and split-copy status across world
 * reloads (and chunk unload/reload cycles).
 * <p>
 * Stored per-world in {@code data/infusedmobs/tiers.dat} and loaded
 * on demand via {@link net.minecraft.world.level.storage.SavedDataStorage#computeIfAbsent(SavedDataType)}.
 */
public final class TierSavedData extends SavedData {

    /**
     * DTO bridging the shared {@link Rolled} model to a flat serialisable
     * record ({@code kind} discriminates the variants). The Tier name rides
     * as plain text and resolves once in {@link Rolled#decode} — the single
     * lenient Tier parsing path, so unknown or missing tiers degrade to an
     * empty roll exactly like the NBT adapters.
     */
    record DTO(String kind, String tierName, List<String> abilityIds) {

        static DTO fromRolled(Rolled rolled) {
            return new DTO(rolled.kind(),
                    rolled instanceof Rolled.Tiered tiered ? tiered.tierName() : null,
                    rolled.abilityIds());
        }

        Rolled toRolled() {
            // A null or unknown tier name degrades to Nothing inside
            // Rolled.decode rather than crashing or NPE-ing later.
            return Rolled.decode(kind, tierName, abilityIds);
        }
    }

    /** Codec for a single roll, via the DTO bridge. */
    public static final Codec<Rolled> ROLLED_CODEC = RecordCodecBuilder.<DTO>create(instance -> instance.group(
                // Lenient: missing kind defaults to "nothing" (matching the NBT
                // adapters, where a missing kind also decodes to Nothing).
                // Unknown kind maps to Nothing via Rolled.decode, so corrupted
                // saves never fail world load.
                Codec.STRING.optionalFieldOf("kind", "nothing").forGetter(DTO::kind),
                // Lenient tier: decoded as raw string then resolved once in
                // Rolled.decode, so an unknown tier name falls back to
                // Nothing. Resolving here as well would parse every Tier
                // name twice on each roll load for no benefit.
                Codec.STRING.optionalFieldOf("tier").forGetter(dto ->
                        Optional.ofNullable(dto.tierName())),
                Codec.STRING.listOf().optionalFieldOf("abilityIds", List.of()).forGetter(DTO::abilityIds)
        ).apply(instance, (kind, tierName, abilityIds) -> new DTO(kind, tierName.orElse(null), abilityIds))
        ).xmap(DTO::toRolled, DTO::fromRolled);

    static final Codec<TierSavedData> CODEC = RecordCodecBuilder.<TierSavedData>create(instance ->
            instance.group(
                    // Lenient: missing rolls defaults to empty (matches NBT shims which
                    // return an empty store when the tag is absent, e.g. fresh worlds).
                    Codec.unboundedMap(UUIDUtil.STRING_CODEC, ROLLED_CODEC)
                            .optionalFieldOf("rolls", Map.of())
                            .forGetter(savedData -> savedData.store.snapshot())
            ).apply(instance, TierSavedData::new)
    );

    public static final SavedDataType<TierSavedData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("infusedmobs", "tiers"),
            TierSavedData::new,
            CODEC,
            DataFixTypes.LEVEL
    );

    private final TierRollStore store;

    /** Creates an empty store. */
    public TierSavedData() {
        this.store = new TierRollStore();
    }

    private TierSavedData(Map<UUID, Rolled> rolls) {
        // Copy into a fresh store — the codec may produce immutable maps
        this.store = new TierRollStore(rolls);
    }

    // ========================================
    // Queries
    // ========================================

    /** Returns the stored roll for this UUID, or null if never rolled. */
    public Rolled getRolled(UUID uuid) {
        return store.get(uuid);
    }

    // ========================================
    // Mutations
    // ========================================

    /** Records the roll result for this UUID. */
    public void setRolled(UUID uuid, Rolled rolled) {
        store.put(uuid, rolled);
        setDirty();
    }

    /** Removes all tracking for this UUID (called on mob death or despawn). */
    public void remove(UUID uuid) {
        if (store.remove(uuid)) {
            setDirty();
        }
    }

    // ========================================
    // Version shim — storage accessor
    // ========================================

    /** Version-agnostic accessor: modern codec path via SavedDataType. */
    public static TierSavedData get(ServerLevel level) {
        TierSavedData data = level.getDataStorage().computeIfAbsent(TYPE);
        data.migrateLegacy(level);
        return data;
    }

    /**
     * Byte quota for the legacy import read: far above any real roll file
     * (~100 bytes per roll uncompressed), low enough that a crafted file
     * cannot expand without bound in memory.
     */
    private static final long LEGACY_IMPORT_QUOTA = 64L * 1024 * 1024;

    /** Whether the one-time legacy import has already run for this instance. */
    private boolean legacyMigrated;

    /**
     * One-time import of rolls saved by 1.21.x jars, whose file
     * ({@code data/infusedmobs_tiers.dat}) differs from this generation's
     * ({@code data/infusedmobs/tiers.dat}). Runs only while this store is
     * empty, so a world upgraded across generations keeps its rolls instead
     * of re-rolling every mob (and stacking health multipliers) on load.
     * The legacy file is left in place, so a crash before the next save
     * simply re-imports on the next start.
     */
    private void migrateLegacy(ServerLevel level) {
        if (legacyMigrated) return;
        legacyMigrated = true;
        if (!store.snapshot().isEmpty()) return;
        Path legacy = legacyPath(level);
        if (legacy == null || !Files.isRegularFile(legacy)) return;
        try {
            CompoundTag tag = NbtIo.readCompressed(legacy, NbtAccounter.create(LEGACY_IMPORT_QUOTA));
            if (importLegacyTag(tag, store) > 0) {
                setDirty();
                InfusedMobsMod.LOGGER.info("Migrated infused rolls from legacy save file {}", legacy);
            }
        } catch (Exception e) {
            InfusedMobsMod.LOGGER.warn("Could not migrate legacy infused rolls from {}; continuing without them", legacy, e);
        }
    }

    /** The 1.21.x saved-data file for this level, mirroring vanilla's dimension folder layout. */
    private static Path legacyPath(ServerLevel level) {
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        var dimension = level.dimension();
        Path dimDir;
        if (dimension == Level.OVERWORLD) {
            dimDir = root;
        } else if (dimension == Level.NETHER) {
            dimDir = root.resolve("DIM-1");
        } else if (dimension == Level.END) {
            dimDir = root.resolve("DIM1");
        } else {
            dimDir = root.resolve("dimensions")
                    .resolve(dimension.identifier().getNamespace())
                    .resolve(dimension.identifier().getPath());
        }
        return dimDir.resolve("data").resolve("infusedmobs_tiers.dat");
    }

    /**
     * Imports rolls from a legacy 1.21.x NBT save (field names match the
     * codec ones by design). Lenient like {@link Rolled#decode}: malformed
     * keys are skipped, anything unrecognised degrades to
     * {@link Rolled.Nothing}.
     *
     * @return how many entries were imported
     */
    static int importLegacyTag(CompoundTag tag, TierRollStore target) {
        if (tag == null) return 0;
        var rollsTag = tag.getCompound("rolls").orElse(null);
        if (rollsTag == null) return 0;
        int imported = 0;
        for (String key : rollsTag.keySet()) {
            try {
                UUID uuid = UUID.fromString(key);
                var entry = rollsTag.getCompound(key).orElse(null);
                if (entry == null) continue;
                String kind = entry.getString("kind").orElse(null);
                String tier = entry.getString("tier").orElse(null);
                List<String> abilityIds = entry.getList("abilityIds")
                        .map(list -> list.stream()
                                .map(element -> element.asString().orElse(""))
                                .toList())
                        .orElse(List.of());
                target.put(uuid, Rolled.decode(kind, tier, abilityIds));
                imported++;
            } catch (IllegalArgumentException ignored) {
            }
        }
        return imported;
    }
}
