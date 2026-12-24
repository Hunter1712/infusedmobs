package io.github.hunter1712.infusedmobs.tier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Restart-restore contract behind spec #27.
 * <p>
 * A world restart empties every in-memory map while the world save keeps the
 * persisted rolls. Restore must therefore be a pure function of the persisted
 * roll: the same roll in, the same Tier and abilities out, on every restart,
 * with no accumulation across consecutive restarts. Attribute bases are part
 * of the entity save, so restore must not re-apply the health multiplier —
 * doing so would compound it (and full-healing would erase saved damage).
 */
class RestartRestoreTest {

    /** Simulates one restart: snapshot the pre-restart store into a fresh post-restart store. */
    private static TierRollStore restart(TierRollStore before) {
        return new TierRollStore(before.snapshot());
    }

    @Test
    void restartPreservesExactRollForEveryPoweredVariant() {
        var before = new TierRollStore();
        var tieredId = UUID.randomUUID();
        var splitId = UUID.randomUUID();
        before.put(tieredId, new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture")));
        before.put(splitId, new Rolled.Split(MobTier.VOID, List.of("siphon")));

        var after = restart(before);

        assertEquals(new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture")), after.get(tieredId));
        assertEquals(new Rolled.Split(MobTier.VOID, List.of("siphon")), after.get(splitId));
        assertEquals(2, after.snapshot().size());
    }

    @Test
    void consecutiveRestartsNeverAccumulate() {
        var first = new TierRollStore();
        var id = UUID.randomUUID();
        first.put(id, new Rolled.Tiered(MobTier.SHADE, List.of("hex", "thorns")));

        var second = restart(first);
        var third = restart(second);

        assertEquals(first.get(id), second.get(id));
        assertEquals(second.get(id), third.get(id));
    }

    @Test
    void restartNeverPromotesSplitCopyToTiered() {
        var before = new TierRollStore();
        var id = UUID.randomUUID();
        before.put(id, new Rolled.Split(MobTier.SHADE, List.of("combust")));

        var rolled = restart(before).get(id);

        assertEquals(new Rolled.Split(MobTier.SHADE, List.of("combust")), rolled);
        assertTrue(rolled instanceof Rolled.Split, "split copy must stay Split across restarts");
        assertTrue(!(rolled instanceof Rolled.Tiered), "split copy must never become Tiered on restart");
    }
}
