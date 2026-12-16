package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * UUID-keyed roll registry: live per-mob state behind the single
 * Infusion interface in {@link MobTierManager} (which also owns nametag
 * presentation). The stored value is the persisted {@link Rolled} itself —
 * abilities resolve to live objects at query time — so tracking and
 * persistence can never disagree. Tests instantiate a fresh registry per
 * case with no manual reset.
 */
final class InfusedRegistry {

    private final Map<UUID, Rolled> tracked = new HashMap<>();

    /**
     * Tick-capable subset of {@link #tracked}, maintained on every put/remove
     * so the per-second tick pass never rescans and re-resolves every roll.
     */
    private final Set<UUID> tickIds = new HashSet<>();

    /** Clears all tracking. */
    public void clear() {
        tracked.clear();
        tickIds.clear();
    }

    /** Stored roll for this UUID, or null if never rolled. */
    public Rolled get(UUID uuid) {
        return tracked.get(uuid);
    }

    /** Records the roll result for this UUID. */
    public void put(UUID uuid, Rolled rolled) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(rolled, "rolled");
        tracked.put(uuid, rolled);
        if (AbilityRegistry.hasTickAbilities(rolled.abilityIds())) {
            tickIds.add(uuid);
        } else {
            tickIds.remove(uuid);
        }
    }

    /** Removes tracking for this UUID. Returns true if anything was stored. */
    public boolean remove(UUID uuid) {
        tickIds.remove(uuid);
        return tracked.remove(uuid) != null;
    }

    /** Returns true if this UUID is tracked as a Rupture split copy (Cinder stats, no Tier). */
    public boolean isSplitCopy(UUID id) {
        return get(id) instanceof Rolled.Split;
    }

    /**
     * Returns the UUIDs of tracked mobs that have at least one TICK ability.
     * <p>
     * Returns a snapshot copy of the maintained tick set so concurrent
     * removal during iteration (mob death mid-scan) cannot throw a
     * {@code ConcurrentModificationException}.
     */
    public Set<UUID> tickMobUUIDs() {
        return new HashSet<>(tickIds);
    }

    /** Defensive copy of every tracked roll, for iteration. */
    public Map<UUID, Rolled> snapshot() {
        return new HashMap<>(tracked);
    }
}
