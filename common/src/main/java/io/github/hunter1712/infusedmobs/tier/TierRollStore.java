package io.github.hunter1712.infusedmobs.tier;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Version-agnostic in-memory map of mob rolls behind every
 * {@code TierSavedData} Shim. Storage adapters (codec vs NBT) only add
 * persistence and dirty-marking around this map, so roll tracking behaves
 * identically on every Versioned Source Set.
 */
public final class TierRollStore {

    /**
     * Soft bound for persisted rolls; far above any realistic mob count.
     * Only empty rolls are pruned to it — real rolls are never evicted,
     * because an evicted tiered mob would re-roll on reload and stack its
     * health multiplier onto the already-boosted base saved in its entity.
     */
    static final int DEFAULT_MAX_ENTRIES = 50_000;

    private final Map<UUID, Rolled> rolls;
    private final int maxEntries;
    private int nothingCount;

    /** Creates an empty store. */
    public TierRollStore() {
        this(DEFAULT_MAX_ENTRIES);
    }

    /** Small-cap store for tests. */
    TierRollStore(int maxEntries) {
        this(Map.of(), maxEntries);
    }

    /** Creates a store pre-filled with a copy of {@code initial}. */
    public TierRollStore(Map<UUID, Rolled> initial) {
        this(initial, DEFAULT_MAX_ENTRIES);
    }

    private TierRollStore(Map<UUID, Rolled> initial, int maxEntries) {
        this.rolls = new HashMap<>(initial);
        this.maxEntries = maxEntries;
        this.nothingCount = (int) rolls.values().stream()
                .filter(value -> value instanceof Rolled.Nothing)
                .count();
    }

    /** Returns the stored roll for this UUID, or null if never rolled. */
    public Rolled get(UUID uuid) {
        return rolls.get(uuid);
    }

    /** Records the roll result for this UUID, pruning empty rolls past the cap. */
    public void put(UUID uuid, Rolled rolled) {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(rolled);
        Rolled previous = rolls.put(uuid, rolled);
        if (previous instanceof Rolled.Nothing && !(rolled instanceof Rolled.Nothing)) {
            nothingCount--;
        } else if (!(previous instanceof Rolled.Nothing) && rolled instanceof Rolled.Nothing) {
            nothingCount++;
        }
        prune();
    }

    /**
     * Drops just enough empty rolls to reach the cap (each dropped empty
     * roll may re-roll once when its mob next loads). Skipped entirely when
     * no empty rolls exist, so a store full of real rolls never rescans its
     * whole map on each put; real rolls simply grow past the soft cap.
     */
    private void prune() {
        if (rolls.size() <= maxEntries || nothingCount == 0) return;
        Iterator<Map.Entry<UUID, Rolled>> iterator = rolls.entrySet().iterator();
        while (rolls.size() > maxEntries && iterator.hasNext()) {
            if (iterator.next().getValue() instanceof Rolled.Nothing) {
                iterator.remove();
                nothingCount--;
            }
        }
    }

    /**
     * Removes all tracking for this UUID (called on mob death or despawn).
     *
     * @return true if anything was tracked
     */
    public boolean remove(UUID uuid) {
        Rolled removed = rolls.remove(uuid);
        if (removed instanceof Rolled.Nothing) nothingCount--;
        return removed != null;
    }

    /** Defensive copy of every tracked roll, for serialization. */
    public Map<UUID, Rolled> snapshot() {
        return new HashMap<>(rolls);
    }
}
