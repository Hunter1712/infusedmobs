package io.github.hunter1712.infusedmobs.tier;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Shared saved-roll codecs behind every codec-based {@code TierSavedData}
 * Shim. Each version's Shim keeps only its saved-data type registration
 * (the 1.21.x string id versus the modern identifier) and delegates here,
 * so lenient per-entry decoding cannot drift between versions and an
 * existing world's rolls load exactly as before.
 */
public final class RolledCodecs {

    /**
     * DTO bridging the shared {@link Rolled} model to a flat serialisable
     * record ({@code kind} discriminates the variants). The Tier name rides
     * as plain text and resolves once in {@link Rolled#decode} — the single
     * lenient Tier parsing path, so unknown or missing tiers degrade to an
     * empty roll exactly like the NBT adapters.
     */
    private record DTO(String kind, String tierName, List<String> abilityIds) {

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

    private RolledCodecs() {}

    /**
     * Strict store codec: the whole {@code rolls} map decodes as one, so a
     * corrupt entry fails the map. Kept for 1.21.11, whose Shim has always
     * decoded this way; encoding never fails either way.
     */
    public static <T> Codec<T> strictStoreCodec(
            Function<Map<UUID, Rolled>, T> constructor, Function<T, Map<UUID, Rolled>> rolls) {
        return RecordCodecBuilder.<T>create(instance -> instance.group(
                        Codec.unboundedMap(UUIDUtil.STRING_CODEC, ROLLED_CODEC)
                                .optionalFieldOf("rolls", Map.of())
                                .forGetter(rolls)
                ).apply(instance, constructor));
    }

    /**
     * Store codec with per-entry lenient decoding, mirroring the 1.21.1 NBT
     * loader: the rolls map is read loosely and converted entry by entry —
     * an unparseable UUID key or a wrongly-typed entry (numeric ability id,
     * non-string kind/tier) loses only its own roll, while every other
     * entry decodes exactly as before (unknown kind/tier still degrades
     * inside {@link Rolled#decode}). Missing or non-map rolls decode to an
     * empty store. Encoding delegates to the strict codec.
     */
    public static <T> Codec<T> lenientStoreCodec(
            Function<Map<UUID, Rolled>, T> constructor, Function<T, Map<UUID, Rolled>> rolls) {
        Codec<T> strict = strictStoreCodec(constructor, rolls);
        return new Codec<>() {

            @Override
            public <U> DataResult<Pair<T, U>> decode(DynamicOps<U> ops, U input) {
                Map<UUID, Rolled> decoded = new LinkedHashMap<>();
                ops.getMap(input).result().ifPresent(root -> {
                    U rollsValue = root.get("rolls");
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
                                .ifPresent(pair -> decoded.put(uuid, pair.getFirst()));
                    }));
                });
                return DataResult.success(Pair.of(constructor.apply(decoded), input));
            }

            @Override
            public <U> DataResult<U> encode(T input, DynamicOps<U> ops, U prefix) {
                return strict.encode(input, ops, prefix);
            }
        };
    }
}
