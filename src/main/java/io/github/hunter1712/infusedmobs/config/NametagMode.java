package io.github.hunter1712.infusedmobs.config;

/** Global tier-nametag visibility: the JSON id is the config spelling. */
public enum NametagMode {
    OFF("off"),
    ON("on"),
    HOVER("hover");

    private final String id;

    NametagMode(String id) {
        this.id = id;
    }

    /** Config/JSON spelling (`"off"`, `"on"`, `"hover"`). */
    public String id() {
        return id;
    }

    /** Parses a config value (trimmed), or null when it names no mode. */
    public static NametagMode parse(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        for (NametagMode mode : values()) {
            if (mode.id.equals(trimmed)) return mode;
        }
        return null;
    }
}
