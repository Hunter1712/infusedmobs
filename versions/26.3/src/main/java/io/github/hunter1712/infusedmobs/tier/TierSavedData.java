package io.github.hunter1712.infusedmobs.tier;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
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
            return new DTO(rolled.kind(), rolled.tierName(), rolled.abilityIds());
        }

        Rolled toRolled() {
            // A split copy without a tier defaults to Cinder; other null or
            // unknown tiers degrade to Nothing inside Rolled.decode rather
            // than crashing or NPE-ing later.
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

    /**
     * Strict map codec, kept for encoding (encoding never fails). Decoding
     * goes through {@link #CODEC} instead so one corrupt entry cannot lose
     * every roll in the dimension.
     */
    private static final Codec<TierSavedData> STRICT_CODEC = RecordCodecBuilder.<TierSavedData>create(instance ->
            instance.group(
                    Codec.unboundedMap(UUIDUtil.STRING_CODEC, ROLLED_CODEC)
                            .optionalFieldOf("rolls", Map.of())
                            .forGetter(savedData -> savedData.store.snapshot())
            ).apply(instance, TierSavedData::new)
    );

    /**
     * Store codec with per-entry lenient decoding, mirroring the 1.21.1 NBT
     * loader: the rolls map is read loosely and converted entry by entry —
     * an unparseable UUID key or a wrongly-typed entry (numeric ability id,
     * non-string kind/tier) loses only its own roll, while every other
     * entry decodes exactly as before (unknown kind/tier still degrades
     * inside {@link Rolled#decode}). Missing or non-map rolls decode to an
     * empty store. Encoding delegates to {@link #STRICT_CODEC}.
     */
    static final Codec<TierSavedData> CODEC = new Codec<>() {

        @Override
        public <T> DataResult<Pair<TierSavedData, T>> decode(DynamicOps<T> ops, T input) {
            Map<UUID, Rolled> rolls = new LinkedHashMap<>();
            ops.getMap(input).result().ifPresent(root -> {
                T rollsValue = root.get("rolls");
                if (rollsValue == null) return;
                ops.getMap(rollsValue).result().ifPresent(entries -> entries.entries().forEach(entry -> {
                    String key = ops.getStringValue(entry.getFirst()).result().orElse(null);
                    if (key == null) return;
                    UUID uuid;
                    try {
                        uuid = UUID.fromString(key);
                    } catch (IllegalArgumentException badKey) {
                        return;
                    }
                    ROLLED_CODEC.decode(ops, entry.getSecond()).result()
                            .ifPresent(pair -> rolls.put(uuid, pair.getFirst()));
                }));
            });
            return DataResult.success(Pair.of(new TierSavedData(rolls), input));
        }

        @Override
        public <T> DataResult<T> encode(TierSavedData input, DynamicOps<T> ops, T prefix) {
            return STRICT_CODEC.encode(input, ops, prefix);
        }
    };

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
