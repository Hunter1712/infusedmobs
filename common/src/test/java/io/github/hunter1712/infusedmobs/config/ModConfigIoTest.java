package io.github.hunter1712.infusedmobs.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Disk-backed tests for the path-taking config loader: an unreadable file
 * must survive (including later saves), and a missing file gets defaults
 * written.
 */
class ModConfigIoTest {

    @Test
    void unreadableConfigIsLeftUntouched(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] corrupt = {(byte) 0xFF, (byte) 0xFE, (byte) 0xFD};
        Files.write(config, corrupt);

        ModConfig.load(14, config);

        assertArrayEquals(corrupt, Files.readAllBytes(config));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
    }

    @Test
    void failedLoadBlocksLaterSaves(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] corrupt = {(byte) 0xFF, (byte) 0xFE, (byte) 0xFD};
        Files.write(config, corrupt);

        ModConfig.load(14, config);
        ModConfig.save(config);

        assertArrayEquals(corrupt, Files.readAllBytes(config));
    }

    @Test
    void missingConfigIsCreatedWithDefaults(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");

        ModConfig.load(14, config);

        assertTrue(Files.exists(config));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
    }
}
