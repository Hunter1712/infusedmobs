package io.github.hunter1712.infusedmobs.tier;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Version-agnostic in-memory map of mob rolls behind every
 * {@code TierSavedData} Shim. Storage adapters (codec vs NBT) only add
 * persistence and dirty-marking around this map, so roll tracking behaves
 * identically on every Versioned Source Set.
 * <p>
 * New writes hold only powered outcomes ({@link Rolled.Tiered} and
 * {@link Rolled.Split}); legacy {@link Rolled.Nothing} entries still decode
 * from older saves until their mob first loads and migrates them to a plain
 * stamp. There is no entry cap or pruning.
 */
public final class TierRollStore {

    private final Map<UUID, Rolled> rolls;

    /** Creates an empty store. */
    public TierRollStore() {
        this(Map.of());
    }

    /** Creates a store pre-filled with a copy of {@code initial}. */
    public TierRollStore(Map<UUID, Rolled> initial) {
        this.rolls = new HashMap<>(initial);
    }

    /** Returns the stored roll for this UUID, or null if never rolled. */
    public Rolled get(UUID uuid) {
        return rolls.get(uuid);
    }

    /** Records the roll result for this UUID. */
    public void put(UUID uuid, Rolled rolled) {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(rolled);
        rolls.put(uuid, rolled);
    }

    /**
     * Removes all tracking for this UUID (called on mob death or despawn).
     *
     * @return true if anything was tracked
     */
    public boolean remove(UUID uuid) {
        return rolls.remove(uuid) != null;
    }

    /** Defensive copy of every tracked roll, for serialization. */
    public Map<UUID, Rolled> snapshot() {
        return new HashMap<>(rolls);
    }
}
