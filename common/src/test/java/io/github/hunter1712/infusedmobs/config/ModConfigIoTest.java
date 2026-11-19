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

    private static final java.util.List<String> KNOWN_IDS =
            java.util.List.of("bane", "chill", "ward", "rupture", "bequest");

    @Test
    void unreadableConfigIsLeftUntouched(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] corrupt = {(byte) 0xFF, (byte) 0xFE, (byte) 0xFD};
        Files.write(config, corrupt);

        assertEquals(ModConfig.LoadResult.UNREADABLE, ModConfig.load(KNOWN_IDS, config));

        assertArrayEquals(corrupt, Files.readAllBytes(config));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
    }

    @Test
    void failedLoadBlocksLaterSaves(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] corrupt = {(byte) 0xFF, (byte) 0xFE, (byte) 0xFD};
        Files.write(config, corrupt);

        ModConfig.load(KNOWN_IDS, config);

        assertEquals(false, ModConfig.save(config));
        assertArrayEquals(corrupt, Files.readAllBytes(config));
    }

    @Test
    void missingConfigIsCreatedWithDefaults(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");

        assertEquals(ModConfig.LoadResult.OK, ModConfig.load(KNOWN_IDS, config));

        assertTrue(Files.exists(config));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
    }

    @Test
    void malformedConfigIsBackedUpAndReportedRepaired(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] broken = "{\"cinder\": ".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(config, broken);

        assertEquals(ModConfig.LoadResult.REPAIRED, ModConfig.load(KNOWN_IDS, config));

        Path backup = config.resolveSibling("infusedmobs.json.bak");
        assertArrayEquals(broken, Files.readAllBytes(backup));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
        assertEquals(ModConfig.Instance.defaults(), ModConfig.parseOrNull(Files.readString(config)),
                "the repaired file must hold defaults, not the broken JSON");
    }

    @Test
    void validConfigLoadsOkAndCanBeSaved(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        String json = ModConfig.toJson(ModConfig.Instance.defaults());
        Files.writeString(config, json);

        assertEquals(ModConfig.LoadResult.OK, ModConfig.load(KNOWN_IDS, config));
        assertEquals(true, ModConfig.save(config));
    }
}
