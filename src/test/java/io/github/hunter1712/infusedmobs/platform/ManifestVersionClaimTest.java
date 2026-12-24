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
 * The Current Version claim lives in gradle.properties, the Fabric manifest,
 * the Artifact Suffix derivation and CI — all must agree on the one exact
 * Minecraft version (Support Policy: exactly one supported version at a
 * time). A pin edited in one place only silently promises a version nobody
 * smoke-tested; this guard fails the build instead. Root-aware and
 * single-version: there are no folders or copies left to check.
 */
class ManifestVersionClaimTest {

    private static final Pattern INCLUDE = Pattern.compile("(?m)^\\s*include\\s+['\"]([^'\"]+)['\"]");
    private static final Pattern MINECRAFT_VERSION = Pattern.compile("(?m)^\\s*minecraft_version\\s*=\\s*(\\S+)\\s*$");
    private static final Pattern MANIFEST_CLAIM = Pattern.compile("\"minecraft\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ARTIFACT_SUFFIX = Pattern.compile("\\+\\$\\{project\\.minecraft_version\\}");
    private static final Pattern JAVA_RELEASE = Pattern.compile("options\\.release\\s*=\\s*(\\d+)");
    private static final Pattern JAVA_CLAIM = Pattern.compile("\"java\"\\s*:\\s*\">=(\\d+)\"");
    private static final Pattern COMPATIBILITY_LEVEL = Pattern.compile("\"compatibilityLevel\"\\s*:\\s*\"JAVA_(\\d+)\"");
    private static final Pattern CI_JDK = Pattern.compile("java-version:\\s*['\"]?(\\d+)");

    @Test
    void repositoryIsFullyWired() throws IOException {
        assertTrue(findDrift(repositoryRoot()).isEmpty(),
                "Current Version claim drift:\n" + String.join("\n", findDrift(repositoryRoot())));
    }

    @Test
    void pinSkewIsDetected(@TempDir Path root) throws IOException {
        writeRoot(root, "26.4.1", "26.3", true, true);

        List<String> drift = findDrift(root);

        assertTrue(drift.stream().anyMatch(s -> s.contains("manifest") && s.contains("26.3")),
                "a manifest/pin skew must fail the guard: " + drift);
    }

    @Test
    void rangeClaimIsDetected(@TempDir Path root) throws IOException {
        writeRoot(root, "26.4.1", ">=26.4.1", true, true);

        List<String> drift = findDrift(root);

        assertTrue(drift.stream().anyMatch(s -> s.contains("range")),
                "ranges are never claimed (Support Policy): " + drift);
    }

    @Test
    void suffixSkewIsDetected(@TempDir Path root) throws IOException {
        writeRoot(root, "26.4.1", "26.4.1", false, true);

        List<String> drift = findDrift(root);

        assertTrue(drift.stream().anyMatch(s -> s.contains("Artifact Suffix")),
                "a suffix not derived from the pin must fail the guard: " + drift);
    }

    @Test
    void ciSkewIsDetected(@TempDir Path root) throws IOException {
        writeRoot(root, "26.4.1", "26.4.1", true, false);

        List<String> drift = findDrift(root);

        assertFalse(drift.isEmpty(), "missing CI wiring must fail the guard");
        assertTrue(drift.stream().anyMatch(s -> s.contains("CI")), "the guard must name CI: " + drift);
    }

    @Test
    void subprojectWiringIsDetected(@TempDir Path root) throws IOException {
        writeRoot(root, "26.4.1", "26.4.1", true, true);
        Files.writeString(root.resolve("settings.gradle"), "include '26.4'\n");

        List<String> drift = findDrift(root);

        assertTrue(drift.stream().anyMatch(s -> s.contains("root-only")),
                "the single-project layout must stay root-only: " + drift);
    }

    /**
     * Every place the Current Version concept lives, checked against
     * {@code gradle.properties} — the single source of truth under the
     * Support Policy.
     */
    static List<String> findDrift(Path root) throws IOException {
        List<String> drift = new ArrayList<>();
        String current = capture(root.resolve("gradle.properties"), MINECRAFT_VERSION, "minecraft_version");
        String claimed = capture(root.resolve("src/main/resources/fabric.mod.json"), MANIFEST_CLAIM, "\"minecraft\"");
        if (!current.equals(claimed)) {
            drift.add("manifest claims '" + claimed + "' but gradle.properties pins '" + current
                    + "' — the Current Version must agree everywhere");
        }
        if (isRangeClaim(claimed)) {
            drift.add("manifest claim '" + claimed + "' is a range — ranges are never claimed");
        }

        String buildGradle = Files.readString(root.resolve("build.gradle"));
        if (!ARTIFACT_SUFFIX.matcher(buildGradle).find()) {
            drift.add("build.gradle must derive the Artifact Suffix from minecraft_version"
                    + " (expected '+${project.minecraft_version}')");
        }
        // Java level must agree in all three places it is claimed: the
        // compile release, the mixins compatibilityLevel and the
        // manifest's java requirement.
        String release = captureOrNull(buildGradle, JAVA_RELEASE);
        String compat = captureOrNullFile(root.resolve("src/main/resources/infusedmobs.mixins.json"),
                COMPATIBILITY_LEVEL);
        String javaClaim = captureOrNullFile(root.resolve("src/main/resources/fabric.mod.json"),
                JAVA_CLAIM);
        if (!(release != null && release.equals(compat) && release.equals(javaClaim))) {
            drift.add("Java level drift — build.gradle release '" + release
                    + "', mixins compatibilityLevel 'JAVA_" + compat
                    + "', manifest java claim '>=" + javaClaim + "' must all agree");
        }

        String ci = Files.readString(root.resolve(".github/workflows/build.yml"));
        String ciJdk = captureOrNull(ci, CI_JDK);
        if (release == null || !release.equals(ciJdk)) {
            drift.add("CI must run JDK " + release + " (build.gradle release) but declares '" + ciJdk + "'");
        }
        if (!ci.contains("gradlew build") && !ci.contains("gradlew :build")) {
            drift.add("CI must build the root project (gradlew build)");
        }
        if (!ci.contains("runServer") || !ci.contains("Done (")) {
            drift.add("CI must server-smoke the root project to Done (runServer + Done check)");
        }
        if (ci.contains("versions/")) {
            drift.add("CI still wires the deleted multi-version layout (versions/)");
        }

        String settings = "";
        Path settingsFile = root.resolve("settings.gradle");
        if (Files.isRegularFile(settingsFile)) {
            settings = Files.readString(settingsFile);
        }
        Matcher include = INCLUDE.matcher(settings);
        while (include.find()) {
            drift.add("settings.gradle must stay root-only — remove include '" + include.group(1) + "'");
        }
        return drift;
    }

    /** True when a manifest minecraft claim is a range rather than one exact version. */
    private static boolean isRangeClaim(String claim) {
        return claim == null || claim.contains("*") || claim.contains("~")
                || claim.startsWith(">") || claim.startsWith("<") || claim.startsWith("=");
    }

    private static void writeRoot(Path root, String pin, String claim,
                                  boolean suffixOk, boolean ciOk) throws IOException {
        Files.writeString(root.resolve("gradle.properties"), "minecraft_version=" + pin + "\n");
        Files.writeString(root.resolve("settings.gradle"), "rootProject.name = 'infusedmobs'\n");
        Path resources = root.resolve("src/main/resources");
        Files.createDirectories(resources);
        Files.writeString(resources.resolve("fabric.mod.json"),
                "{\"depends\":{\"minecraft\":\"" + claim + "\",\"java\":\">=25\"}}");
        Files.writeString(resources.resolve("infusedmobs.mixins.json"),
                "{\"compatibilityLevel\":\"JAVA_25\"}");
        Files.writeString(root.resolve("build.gradle"),
                (suffixOk
                        ? "version = \"${project.mod_version}+${project.minecraft_version}\"\n"
                        : "version = project.mod_version\n")
                        + "tasks.withType(JavaCompile).configureEach { it.options.release = 25 }\n");
        Path workflows = root.resolve(".github/workflows");
        Files.createDirectories(workflows);
        Files.writeString(workflows.resolve("build.yml"), ciOk
                ? "java-version: '25'\nrun: ./gradlew build\nrun: ./gradlew runServer\n"
                        + "run: grep -q 'Done (' run/logs/latest.log\n"
                : "run: ./gradlew build\n");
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

    /** First group of {@code pattern} in {@code text}, or null when absent. */
    private static String captureOrNull(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** First group of {@code pattern} in {@code file}, or null when the file or match is absent. */
    private static String captureOrNullFile(Path file, Pattern pattern) throws IOException {
        return Files.isRegularFile(file) ? captureOrNull(Files.readString(file), pattern) : null;
    }

    private static String capture(Path file, Pattern pattern, String field) throws IOException {
        assertTrue(Files.isRegularFile(file), "missing " + file);
        Matcher matcher = pattern.matcher(Files.readString(file));
        assertTrue(matcher.find(), "no " + field + " in " + file);
        return matcher.group(1);
    }
}
