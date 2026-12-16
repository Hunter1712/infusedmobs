package io.github.hunter1712.infusedmobs.ability.effect;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the spawn ordering behind {@link SplitEffect#apply}: a copy must be
 * registered (assigned its split-copy roll) before it enters the world, or
 * the entity-load handler would roll it a tier — including Rupture itself.
 * A failed add must clean the copy's tracking back up.
 */
class SplitEffectTest {

    private record FakeCopy(String name) {}

    private static Supplier<FakeCopy> spawnerOf(List<FakeCopy> copies) {
        Iterator<FakeCopy> it = copies.iterator();
        return () -> it.hasNext() ? it.next() : null;
    }

    @Test
    void assignerRunsBeforeAdderForEveryCopy() {
        List<String> events = new ArrayList<>();
        var copies = List.of(new FakeCopy("a"), new FakeCopy("b"));

        int spawned = SplitEffect.spawnCopies(2,
                spawnerOf(copies),
                copy -> events.add("place:" + copy.name()),
                copy -> events.add("finalize:" + copy.name()),
                copy -> events.add("assign:" + copy.name()),
                copy -> {
                    events.add("add:" + copy.name());
                    return true;
                },
                copy -> events.add("cleanup:" + copy.name()));

        assertEquals(2, spawned);
        assertEquals(List.of(
                "place:a", "finalize:a", "assign:a", "add:a",
                "place:b", "finalize:b", "assign:b", "add:b"), events);
    }

    @Test
    void failedAddCleansUpAndIsNotCounted() {
        List<FakeCopy> cleaned = new ArrayList<>();
        var copies = List.of(new FakeCopy("a"), new FakeCopy("b"));

        int spawned = SplitEffect.spawnCopies(2,
                spawnerOf(copies),
                copy -> {},
                copy -> {},
                copy -> {},
                copy -> copy.name().equals("b"),
                cleaned::add);

        assertEquals(1, spawned);
        assertEquals(List.of(new FakeCopy("a")), cleaned);
    }

    @Test
    void nullSpawnsAreSkipped() {
        List<FakeCopy> assigned = new ArrayList<>();
        var only = new FakeCopy("only");
        List<FakeCopy> sequence = new ArrayList<>();
        sequence.add(null);
        sequence.add(only);

        int spawned = SplitEffect.spawnCopies(2,
                spawnerOf(sequence),
                copy -> {},
                copy -> {},
                assigned::add,
                copy -> true,
                copy -> {});

        assertEquals(1, spawned);
        assertEquals(List.of(only), assigned);
    }
}
