package io.github.hunter1712.infusedmobs.tier;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour tests for {@link TierRollStore}, the version-agnostic in-memory
 * roll map behind every {@code TierSavedData} shim. Storage adapters (codec
 * vs NBT) only add persistence and dirty-marking around this map.
 */
class TierRollStoreTest {

    @Test
    void putAndGetRoundTrip() {
        var store = new TierRollStore();
        var id = UUID.randomUUID();
        var rolled = new Rolled.Tiered(MobTier.DOOM, List.of("bane"));

        store.put(id, rolled);

        assertEquals(rolled, store.get(id));
    }

    @Test
    void missingUuidReturnsNull() {
        assertNull(new TierRollStore().get(UUID.randomUUID()));
    }

    @Test
    void removeExistingReturnsTrueAndForgets() {
        var store = new TierRollStore();
        var id = UUID.randomUUID();
        store.put(id, new Rolled.Nothing());

        assertTrue(store.remove(id));
        assertNull(store.get(id));
    }

    @Test
    void removeMissingReturnsFalse() {
        assertFalse(new TierRollStore().remove(UUID.randomUUID()));
    }

    @Test
    void initialMapIsCopied() {
        var id = UUID.randomUUID();
        Map<UUID, Rolled> initial = new HashMap<>();
        initial.put(id, new Rolled.Split(List.of("siphon")));

        var store = new TierRollStore(initial);
        initial.clear();

        assertEquals(new Rolled.Split(List.of("siphon")), store.get(id));
    }

    @Test
    void snapshotExposesEveryRoll() {
        var store = new TierRollStore();
        var tieredId = UUID.randomUUID();
        var splitId = UUID.randomUUID();
        store.put(tieredId, new Rolled.Tiered(MobTier.CINDER, List.of()));
        store.put(splitId, new Rolled.Split(List.of("ward")));

        var snapshot = store.snapshot();

        assertEquals(2, snapshot.size());
        assertEquals(new Rolled.Tiered(MobTier.CINDER, List.of()), snapshot.get(tieredId));
        assertEquals(new Rolled.Split(List.of("ward")), snapshot.get(splitId));
    }

    @Test
    void nullRollIsRejected() {
        assertThrows(NullPointerException.class,
                () -> new TierRollStore().put(UUID.randomUUID(), null));
    }

    @Test
    void snapshotCopiesEveryRoll() {
        var store = new TierRollStore();
        var id = UUID.randomUUID();
        var rolled = new Rolled.Tiered(MobTier.SHADE, List.of("hex"));
        store.put(id, rolled);

        var snapshot = store.snapshot();

        assertEquals(Map.of(id, rolled), snapshot);
        snapshot.clear();
        assertEquals(rolled, store.get(id));
    }

    @Test
    void capPrunesNothingBeforeRealRolls() {
        var store = new TierRollStore(2);
        var nothingId = UUID.randomUUID();
        var tieredId = UUID.randomUUID();
        var tiered = new Rolled.Tiered(MobTier.SHADE, List.of("hex"));
        store.put(nothingId, new Rolled.Nothing());
        store.put(tieredId, tiered);

        store.put(UUID.randomUUID(), new Rolled.Split(List.of("ward")));

        assertNull(store.get(nothingId));
        assertEquals(tiered, store.get(tieredId));
        assertEquals(2, store.snapshot().size());
    }

    @Test
    void capPrunesOnlyEnoughEmptyRollsToReachCap() {
        var store = new TierRollStore(2);
        store.put(UUID.randomUUID(), new Rolled.Nothing());
        store.put(UUID.randomUUID(), new Rolled.Nothing());
        var tieredId = UUID.randomUUID();
        var tiered = new Rolled.Tiered(MobTier.CINDER, List.of("bane"));

        store.put(tieredId, tiered);

        assertEquals(2, store.snapshot().size());
        assertEquals(tiered, store.get(tieredId));
        assertEquals(1, store.snapshot().values().stream()
                        .filter(value -> value instanceof Rolled.Nothing).count(),
                "only the excess empty roll is pruned; the rest keep their no-re-roll memory");
    }

    @Test
    void capKeepsRealRollsBeyondCap() {
        // Real rolls are never evicted: an evicted tiered mob would re-roll
        // on reload and stack its health multiplier. The cap is soft.
        var store = new TierRollStore(2);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var third = UUID.randomUUID();
        store.put(first, new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        store.put(second, new Rolled.Tiered(MobTier.SHADE, List.of("hex")));

        store.put(third, new Rolled.Tiered(MobTier.DOOM, List.of("ward")));

        assertEquals(3, store.snapshot().size());
        assertEquals(new Rolled.Tiered(MobTier.CINDER, List.of("bane")), store.get(first));
        assertEquals(new Rolled.Tiered(MobTier.SHADE, List.of("hex")), store.get(second));
        assertEquals(new Rolled.Tiered(MobTier.DOOM, List.of("ward")), store.get(third));
    }

    @Test
    void overwrittenNothingNoLongerPrunesAsNothing() {
        var store = new TierRollStore(2);
        var upgraded = UUID.randomUUID();
        store.put(upgraded, new Rolled.Nothing());
        store.put(UUID.randomUUID(), new Rolled.Tiered(MobTier.CINDER, List.of("bane")));
        // Bequest-style overwrite: the entry stops counting as an empty roll.
        store.put(upgraded, new Rolled.Tiered(MobTier.CINDER, List.of("hex")));

        store.put(UUID.randomUUID(), new Rolled.Split(List.of("ward")));

        assertEquals(new Rolled.Tiered(MobTier.CINDER, List.of("hex")), store.get(upgraded));
        assertEquals(3, store.snapshot().size());
    }
}
