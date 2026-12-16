package io.github.hunter1712.infusedmobs.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The exact-version claim lives in the folder name, gradle.properties, the
 * Fabric manifest, the Artifact Suffix, settings.gradle and CI. All must agree;
 * a copied Versioned Source Set with a stale claim silently promises a version
 * nobody smoke-tested.
 */
class ManifestVersionClaimTest {

    private static final Pattern INCLUDE = Pattern.compile("(?m)^\\s*include\\s+['\"]([^'\"]+)['\"]");
    private static final Pattern MINECRAFT_VERSION = Pattern.compile("(?m)^\\s*minecraft_version\\s*=\\s*(\\S+)\\s*$");
    private static final Pattern MANIFEST_CLAIM = Pattern.compile("\"minecraft\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ARTIFACT_SUFFIX = Pattern.compile("(?m)^\\s*version\\s*=.*\\+\\$\\{project\\.name\\}");

    /** Versioned Source Sets live under this folder; the folder name is the game version. */
    private static final String VERSIONED_ROOT = "versions";

    @Test
    void repositoryIsFullyWired() throws IOException {
        assertTrue(findDrift(repositoryRoot()).isEmpty(),
                "Exact-version claim drift:\n" + String.join("\n", findDrift(repositoryRoot())));
    }

    @Test
    void copiedGenerationWithStaleClaimIsDetected(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("settings.gradle"), "include 'common'\ninclude '26.4'\n");
        writeGeneration(root.resolve(VERSIONED_ROOT), "26.4", "26.3");
        Files.createDirectories(root.resolve(".github/workflows"));
        Files.writeString(root.resolve(".github/workflows/build.yml"), "");

        List<String> drift = findDrift(root);

        assertFalse(drift.isEmpty(), "a stale copied generation must fail the guard");
        assertTrue(drift.stream().anyMatch(s -> s.contains("26.4") && s.contains("gradle.properties")),
                "the guard must derive the expected version from the folder name: " + drift);
        assertTrue(drift.stream().anyMatch(s -> s.contains("CI")),
                "the guard must check the CI wiring: " + drift);
    }

    /**
     * Every place the exact-version concept lives, checked against the folder
     * name — the single source of truth under the Support Policy.
     */
    static List<String> findDrift(Path root) throws IOException {
        List<String> generations = versionedFolders(root);
        List<String> included = includedGenerations(root);
        List<String> drift = new ArrayList<>();
        for (String generation : generations) {
            if (!included.contains(generation)) {
                drift.add(generation + ": folder missing from settings.gradle include");
            }
            Path subproject = root.resolve(VERSIONED_ROOT).resolve(generation);
            String built = capture(subproject.resolve("gradle.properties"), MINECRAFT_VERSION, "minecraft_version");
            String claimed = capture(subproject.resolve("src/main/resources/fabric.mod.json"), MANIFEST_CLAIM, "\"minecraft\"");
            if (!generation.equals(built)) {
                drift.add(generation + ": gradle.properties claims '" + built + "' but folder is '" + generation + "'");
            }
            if (!generation.equals(claimed)) {
                drift.add(generation + ": manifest claims '" + claimed + "' but folder is '" + generation + "'");
            }
            String buildGradle = Files.readString(subproject.resolve("build.gradle"));
            if (!ARTIFACT_SUFFIX.matcher(buildGradle).find()) {
                drift.add(generation + ": build.gradle must derive the Artifact Suffix from project.name");
            }
        }

        String ci = Files.readString(root.resolve(".github/workflows/build.yml"));
        for (String generation : generations) {
            if (!ci.contains("project: " + generation) || !ci.contains(":" + generation + ":build")) {
                drift.add(generation + ": missing from the CI build matrix");
            }
            if (!ci.contains(VERSIONED_ROOT + "/" + generation + "/build/libs/infusedmobs-*.jar")) {
                drift.add(generation + ": missing from the aggregate jar glob (CI)");
            }
        }
        return drift;
    }

    private static void writeGeneration(Path versionedRoot, String folder, String claim) throws IOException {
        Path subproject = versionedRoot.resolve(folder);
        Files.createDirectories(subproject.resolve("src/main/resources"));
        Files.writeString(subproject.resolve("gradle.properties"), "minecraft_version=" + claim + "\n");
        Files.writeString(subproject.resolve("src/main/resources/fabric.mod.json"),
                "{\"depends\":{\"minecraft\":\"" + claim + "\"}}");
        Files.writeString(subproject.resolve("build.gradle"),
                "version = \"${project.mod_version}+${project.name}\"\n");
    }

    private static Path repositoryRoot() {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            if (Files.isRegularFile(directory.resolve("settings.gradle"))
                    || Files.isRegularFile(directory.resolve("settings.gradle.kts"))) {
                return directory;
            }
            directory = directory.getParent();
        }
        assertNotNull(directory, "could not find the repository root (settings.gradle) above the working directory");
        return directory;
    }

    /** Folders are the source of truth; a copied folder is checked even if nobody wired it. */
    private static List<String> versionedFolders(Path root) throws IOException {
        List<String> folders = new ArrayList<>();
        // A missing versions/ throws here rather than passing an empty list.
        try (var entries = Files.list(root.resolve(VERSIONED_ROOT))) {
            for (Path entry : entries.sorted().toList()) {
                if (Files.isDirectory(entry) && Files.isRegularFile(entry.resolve("gradle.properties"))) {
                    folders.add(entry.getFileName().toString());
                }
            }
        }
        return folders;
    }

    private static List<String> includedGenerations(Path root) throws IOException {
        Matcher matcher = INCLUDE.matcher(Files.readString(root.resolve("settings.gradle")));
        List<String> generations = new ArrayList<>();
        while (matcher.find()) {
            if (!matcher.group(1).equals("common")) {
                generations.add(matcher.group(1));
            }
        }
        return generations;
    }

    private static String capture(Path file, Pattern pattern, String field) throws IOException {
        assertTrue(Files.isRegularFile(file), "missing " + file);
        Matcher matcher = pattern.matcher(Files.readString(file));
        assertTrue(matcher.find(), "no " + field + " in " + file);
        return matcher.group(1);
    }
}
