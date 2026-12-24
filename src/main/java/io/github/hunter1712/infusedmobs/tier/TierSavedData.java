package io.github.hunter1712.infusedmobs.tier;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.UUID;

/**
 * Legacy per-world roll store ({@code data/infusedmobs/tiers.dat}).
 * <p>
 * New rolls live on each mob's own saved data (see
 * {@code PlatformHooks#rolledType}); this store remains only so older
 * saves adopt their rolls on first load, and so {@code clearRoll} can
 * drop the legacy copy. Loaded on demand via
 * {@link net.minecraft.world.level.storage.SavedDataStorage#computeIfAbsent(SavedDataType)}.
 * The DTO and codecs live once in {@link RolledCodecs}; this Shim keeps
 * only the saved-data type registration.
 */
public final class TierSavedData extends SavedData {

    /** Codec for a single roll, via the shared DTO bridge. */
    public static final Codec<Rolled> ROLLED_CODEC = RolledCodecs.ROLLED_CODEC;

    /** Store codec with per-entry lenient decoding; see {@link RolledCodecs}. */
    static final Codec<TierSavedData> CODEC = RolledCodecs.lenientStoreCodec(
            TierSavedData::new, data -> data.store.snapshot());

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
        return level.getDataStorage().computeIfAbsent(TYPE);
    }
}
