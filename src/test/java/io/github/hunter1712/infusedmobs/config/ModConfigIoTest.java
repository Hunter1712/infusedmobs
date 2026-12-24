package io.github.hunter1712.infusedmobs.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

        assertEquals(ModConfig.ConfigOutcome.UNREADABLE, ModConfig.load(KNOWN_IDS, config));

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

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertTrue(Files.exists(config));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
    }

    @Test
    void malformedConfigIsBackedUpAndReportedRepaired(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] broken = "{\"cinder\": ".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(config, broken);

        assertEquals(ModConfig.ConfigOutcome.REPAIRED, ModConfig.load(KNOWN_IDS, config));

        Path backup = config.resolveSibling("infusedmobs.json.bak");
        assertArrayEquals(broken, Files.readAllBytes(backup));
        assertEquals(ModConfig.Instance.defaults(), ModConfig.get());
        assertEquals(ModConfig.Instance.defaults(), ModConfig.parseOrNull(Files.readString(config)),
                "the repaired file must hold defaults, not the broken JSON");
    }

    @Test
    void malformedConfigKeepsEarlierBackup(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        byte[] first = "{\"cinder\": ".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] second = "{\"shade\": ".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(config, first);
        assertEquals(ModConfig.ConfigOutcome.REPAIRED, ModConfig.load(KNOWN_IDS, config));

        Files.write(config, second);
        ModConfig.ConfigOutcome secondOutcome = ModConfig.load(KNOWN_IDS, config);
        assertEquals(ModConfig.ConfigOutcome.REPAIRED, secondOutcome);
        assertTrue(secondOutcome.message().contains(".bak.1"),
                "the repaired message must name a numbered backup when .bak already exists");

        assertArrayEquals(first, Files.readAllBytes(config.resolveSibling("infusedmobs.json.bak")),
                "the first backup must survive a second repair");
        assertArrayEquals(second, Files.readAllBytes(config.resolveSibling("infusedmobs.json.bak.1")));
    }

    @Test
    void validConfigLoadsOkAndCanBeSaved(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        String json = ModConfig.toJson(ModConfig.Instance.defaults());
        Files.writeString(config, json);

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));
        assertEquals(true, ModConfig.save(config));
    }

    @Test
    void failedWriteIsReportedInsteadOfOk(@TempDir Path dir) throws IOException {
        Path blocker = dir.resolve("not-a-directory");
        Files.writeString(blocker, "block");
        Path config = blocker.resolve("infusedmobs.json");

        assertEquals(ModConfig.ConfigOutcome.WRITE_FAILED, ModConfig.load(KNOWN_IDS, config));
    }

    @Test
    void outcomesOwnTheirFailureWording() {
        assertTrue(ModConfig.ConfigOutcome.REPAIRED.message().contains(".bak"));
        assertTrue(ModConfig.ConfigOutcome.UNREADABLE.message().contains("could not be read"));
        assertTrue(ModConfig.ConfigOutcome.WRITE_FAILED.message().contains("could not be saved"));
    }

    @Test
    void wrongTypedNumberLoadsWithFieldDefaultAndRestKept(@TempDir Path dir) throws IOException {
        // End-to-end pin for the parse seam: text in spawnChance takes the
        // Cinder default (0.2) through backfill, the custom duration is
        // kept, and the file is repaired in place — not backed up to .bak.
        Path config = dir.resolve("infusedmobs.json");
        Files.writeString(config,
                "{\"cinder\":{\"spawnChance\":\"high\",\"abilityCount\":1,"
                        + "\"healthMultiplier\":1.0,\"xpMultiplier\":1.0},"
                        + "\"abilities\":{\"bane\":{\"durationTicks\":42}}}");

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertEquals(0.2, ModConfig.get().cinder().spawnChance(), 1e-9);
        assertEquals(Integer.valueOf(42), ModConfig.get().abilities().bane().durationTicks());
        assertTrue(Files.exists(config));
        assertFalse(Files.exists(config.resolveSibling("infusedmobs.json.bak")));
    }

    @Test
    void explicitZeroSpawnChanceLoadsAsDisabledTier(@TempDir Path dir) throws IOException {
        // spawnChance 0 is a literal 0% off-switch, not a missing field:
        // it must survive load instead of backfilling to the Tier default.
        Path config = dir.resolve("infusedmobs.json");
        Files.writeString(config,
                "{\"cinder\":{\"spawnChance\":0,\"abilityCount\":1,"
                        + "\"healthMultiplier\":1.0,\"xpMultiplier\":1.0},\"configVersion\":7}");

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertEquals(0.0, ModConfig.get().cinder().spawnChance());
    }

    @Test
    void oldSharedFieldsAreIgnoredOnLoad(@TempDir Path dir) throws IOException {
        // Pre-per-Ability shared fields are unknown fields now: no
        // auto-migration, per-Ability defaults apply.
        Path config = dir.resolve("infusedmobs.json");
        Files.writeString(config,
                "{\"hurtEffectDuration\":42,\"infernoFireSeconds\":9,\"configVersion\":6}");

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertEquals(Integer.valueOf(60), ModConfig.get().abilities().bane().durationTicks());
        assertEquals(Integer.valueOf(5), ModConfig.get().abilities().hellfire().fireSeconds());
        assertEquals(8, ModConfig.get().configVersion());
    }

    @Test
    void legacyShowNametagsIsMigratedAndPersistedAsVersion8(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        Files.writeString(config, "{\"showNametags\":true,\"configVersion\":7}");

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertEquals(NametagMode.ON, ModConfig.get().effectiveNametagMode());
        String written = Files.readString(config);
        assertTrue(written.contains("\"nametagMode\": \"on\""), written);
        assertTrue(written.contains("\"configVersion\": 8"), written);
        assertFalse(written.contains("showNametags"), written);
    }

    @Test
    void emptyPoolLoadLeavesFileUntouched(@TempDir Path dir) throws IOException {
        // An empty live pool (registry failed to populate) must never clamp
        // disabledAbilities away and persist the loss.
        Path config = dir.resolve("infusedmobs.json");
        String json = "{\"disabledAbilities\":[\"bane\"],\"configVersion\":8}";
        Files.writeString(config, json);

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(java.util.List.of(), config));

        assertEquals(json, Files.readString(config),
                "empty-pool load must not rewrite the file");
        assertEquals(java.util.List.of("bane"), ModConfig.get().disabledAbilities());
    }

    @Test
    void futureVersionLoadIsNotDowngraded(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        String json = "{\"configVersion\":99,\"futureField\":\"keep-me\","
                + "\"disabledAbilities\":[\"bane\"]}";
        Files.writeString(config, json);

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(KNOWN_IDS, config));

        assertEquals(json, Files.readString(config),
                "a newer-version file must survive byte-for-byte");
        assertEquals(99, ModConfig.get().configVersion());
        assertEquals(java.util.List.of("bane"), ModConfig.get().disabledAbilities());
    }

    @Test
    void oversizedConfigTakesUnreadablePath(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        String huge = "{\"disabledAbilities\":[\"" + "a".repeat(200_000) + "\"]}";
        Files.writeString(config, huge);

        assertEquals(ModConfig.ConfigOutcome.UNREADABLE, ModConfig.load(KNOWN_IDS, config));
        assertEquals(huge, Files.readString(config));
    }

    @Test
    void deeplyNestedConfigDoesNotCrash(@TempDir Path dir) throws IOException {
        // Whether the size cap (UNREADABLE) or the parse guard (REPAIRED)
        // catches it, a pathological hand-edit must never crash startup.
        Path config = dir.resolve("infusedmobs.json");
        String deep = "{\"cinder\":" + "[".repeat(50_000) + "]".repeat(50_000) + "}";
        Files.writeString(config, deep);

        ModConfig.ConfigOutcome outcome = ModConfig.load(KNOWN_IDS, config);

        assertTrue(outcome == ModConfig.ConfigOutcome.REPAIRED
                        || outcome == ModConfig.ConfigOutcome.UNREADABLE,
                "deep nesting must take a safe path, got " + outcome);
    }

    @Test
    void nullPoolIdDoesNotCrashLoad(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        Files.writeString(config, "{\"disabledAbilities\":[\"bane\"]}");

        java.util.List<String> withNull = new java.util.ArrayList<>(KNOWN_IDS);
        withNull.add(null);

        assertEquals(ModConfig.ConfigOutcome.OK, ModConfig.load(withNull, config));
        assertEquals(java.util.List.of("bane"), ModConfig.get().disabledAbilities());
    }

    @Test
    void swapInstanceReportsWriteFailure(@TempDir Path dir) throws IOException {
        Path config = dir.resolve("infusedmobs.json");
        Files.write(config, new byte[]{(byte) 0xFF});

        ModConfig.load(KNOWN_IDS, config); // unreadable -> read-only

        assertEquals(ModConfig.ConfigOutcome.WRITE_FAILED,
                ModConfig.swapInstance(ModConfig.Instance.defaults(), config));
    }
}
