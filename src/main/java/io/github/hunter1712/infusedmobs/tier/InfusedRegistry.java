package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * UUID-keyed roll registry: live per-mob state behind the single
 * Infusion interface in {@link MobTierManager} (which also owns nametag
 * presentation). The stored value is the persisted {@link Rolled} itself —
 * most abilities resolve to live objects at query time, while TICK
 * abilities resolve once at grant time into {@link #tickAbilities} — so
 * tracking and persistence can never disagree. Tests instantiate a fresh
 * registry per case with no manual reset.
 */
final class InfusedRegistry {

    private final Map<UUID, Rolled> tracked = new HashMap<>();

    /**
     * Resolved TICK abilities per tick-capable mob, resolved once at grant
     * time so the per-second pass fires without re-resolving ids each tick.
     * Its key set IS the tick-capable subset — one map, no parallel set.
     */
    private final Map<UUID, List<Ability>> tickAbilities = new HashMap<>();

    /** Clears all tracking. */
    public void clear() {
        tracked.clear();
        tickAbilities.clear();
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
        List<Ability> tick = AbilityRegistry.getAbilitiesByIds(rolled.abilityIds()).stream()
                .filter(a -> a.trigger() == TriggerType.TICK)
                .toList();
        if (!tick.isEmpty()) {
            tickAbilities.put(uuid, tick);
        } else {
            tickAbilities.remove(uuid);
        }
    }

    /** Removes tracking for this UUID. Returns true if anything was stored. */
    public boolean remove(UUID uuid) {
        tickAbilities.remove(uuid);
        return tracked.remove(uuid) != null;
    }

    /** Resolved TICK abilities for a tick-capable mob (empty when untracked). */
    public List<Ability> tickAbilities(UUID uuid) {
        return tickAbilities.getOrDefault(uuid, List.of());
    }

    /**
     * Returns the UUIDs of tracked mobs that have at least one TICK ability.
     * <p>
     * Returns a snapshot copy so concurrent removal during iteration (mob
     * death mid-scan) cannot throw a {@code ConcurrentModificationException}.
     */
    public Set<UUID> tickMobUUIDs() {
        return new HashSet<>(tickAbilities.keySet());
    }

    /** Defensive copy of every tracked roll, for iteration. */
    public Map<UUID, Rolled> snapshot() {
        return new HashMap<>(tracked);
    }
}
