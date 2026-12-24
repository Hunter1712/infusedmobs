package io.github.hunter1712.infusedmobs.tier;

import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure codec round-trip tests for the invisible plain verdict
 * {@link PlainStamp} stored in entity saved data. Mirrors the persisted-roll
 * encode/decode tests without launching Minecraft.
 */
class PlainStampTest {

    @Test
    void markerRoundTripsThroughSharedCodec() {
        var encoded = PlainStamp.CODEC
                .encodeStart(JsonOps.INSTANCE, PlainStamp.MARKER)
                .getOrThrow();

        Boolean decoded = PlainStamp.CODEC
                .decode(JsonOps.INSTANCE, encoded)
                .getOrThrow()
                .getFirst();

        assertEquals(PlainStamp.MARKER, decoded);
        assertTrue(PlainStamp.isPlain(decoded),
                "a round-tripped marker must decode as the plain verdict");
    }

    @Test
    void onlyTheMarkerDecodesAsPlain() {
        assertTrue(PlainStamp.isPlain(PlainStamp.MARKER));
        assertFalse(PlainStamp.isPlain(Boolean.FALSE));
        assertFalse(PlainStamp.isPlain(null));
    }
}
