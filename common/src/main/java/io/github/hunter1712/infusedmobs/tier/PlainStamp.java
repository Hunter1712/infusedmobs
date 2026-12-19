package io.github.hunter1712.infusedmobs.tier;

import com.mojang.serialization.Codec;

/**
 * Invisible plain verdict stored in a mob's own entity saved data.
 * <p>
 * Presence of {@link #MARKER} means the mob was judged plain on first
 * evaluation and must never roll; absence means it has not been judged yet.
 * The stamp travels with the entity across chunks and dimensions and dies
 * with the entity itself.
 */
public final class PlainStamp {

    /** Marker value persisted for a plain verdict. */
    public static final Boolean MARKER = Boolean.TRUE;

    /** Codec persisted in entity saved data. */
    public static final Codec<Boolean> CODEC = Codec.BOOL;

    private PlainStamp() {}

    /** True only for the plain marker; null and false mean unmarked. */
    public static boolean isPlain(Boolean value) {
        return MARKER.equals(value);
    }
}
