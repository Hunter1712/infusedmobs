package io.github.hunter1712.infusedmobs.config;

import io.github.hunter1712.infusedmobs.test.IsolatedState;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins {@link IsolatedState} as the one seam that clears every shared
 * registry between tests, including ModConfig's global load state.
 */
class IsolatedStateConfigTest {

    @TempDir
    Path dir;

    @Test
    void resetClearsConfigReadOnlyState() throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        Files.write(config, new byte[]{(byte) 0xFF});
        ModConfig.load(List.of("bane"), config);
        assertFalse(ModConfig.save(config), "an unreadable load must poison later saves");

        new IsolatedState().beforeEach(null);

        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
        assertTrue(ModConfig.save(config), "reset must clear the read-only flag");
    }
}
