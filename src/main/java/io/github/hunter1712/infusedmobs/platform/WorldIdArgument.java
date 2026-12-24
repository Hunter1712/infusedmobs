package io.github.hunter1712.infusedmobs.platform;

/**
 * A self-describing world-id command argument. The command creates one value
 * and hands it to both registration and extraction, so the two halves cannot
 * drift on a raw string.
 */
public record WorldIdArgument(String name) {}
