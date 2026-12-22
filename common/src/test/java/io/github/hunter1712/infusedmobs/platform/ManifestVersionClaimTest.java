package io.github.hunter1712.infusedmobs.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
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
    private static final Pattern JAVA_RELEASE = Pattern.compile("options\\.release\\s*=\\s*(\\d+)");
    private static final Pattern JAVA_CLAIM = Pattern.compile("\"java\"\\s*:\\s*\">=(\\d+)\"");
    private static final Pattern COMPATIBILITY_LEVEL = Pattern.compile("\"compatibilityLevel\"\\s*:\\s*\"JAVA_(\\d+)\"");
    private static final Pattern REFERENCE_SHIM = Pattern.compile("versions/([^/\\s'\"]+)/src/main/java");

    /** Shim copy path shared by every Versioned Source Set. */
    private static final String MAIN_JAVA = "src/main/java/io/github/hunter1712/infusedmobs/";
    private static final String CLIENT_JAVA = "src/client/java/io/github/hunter1712/infusedmobs/";

    /** One byte-identical copy group: a path inside each folder, and the folders holding it. */
    private record CopyGroup(String path, List<String> generations) {}

    /**
     * Byte-identical copy groups: copies of one Shim must stay copies
     * (ADR-0007), so a fix landing in only some folders fails here.
     * Deliberate divergence means editing this list — the intended friction.
     */
    private static final List<CopyGroup> IDENTICAL_COPIES = List.of(
            new CopyGroup(MAIN_JAVA + "platform/VersionPlatform.java", List.of("26.2", "26.3")),
            new CopyGroup(MAIN_JAVA + "tier/TierSavedData.java", List.of("26.2", "26.3", "26.4")),
            new CopyGroup(MAIN_JAVA + "gamerules/ModGameRules.java", List.of("26.2", "26.3")),
            new CopyGroup(CLIENT_JAVA + "mixin/HoverNameTagMixin.java",
                    List.of("1.21.11", "26.2", "26.3", "26.4")),
            new CopyGroup("build.gradle", List.of("1.21.1", "1.21.11")),
            new CopyGroup("build.gradle", List.of("26.2", "26.3", "26.4")));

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

    @Test
    void divergedIdenticalShimCopyIsDetected(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("settings.gradle"),
                "include 'common'\ninclude '26.2'\ninclude '26.3'\n"
                        + "project(':26.2').projectDir = file('versions/26.2')\n"
                        + "project(':26.3').projectDir = file('versions/26.3')\n");
        writeGeneration(root.resolve(VERSIONED_ROOT), "26.2", "26.2");
        writeGeneration(root.resolve(VERSIONED_ROOT), "26.3", "26.3");
        Files.createDirectories(root.resolve(".github/workflows"));
        Files.writeString(root.resolve(".github/workflows/build.yml"), "");
        Path shim = Path.of("src/main/java/io/github/hunter1712/infusedmobs/platform/VersionPlatform.java");
        Path first = root.resolve(VERSIONED_ROOT).resolve("26.2").resolve(shim);
        Path second = root.resolve(VERSIONED_ROOT).resolve("26.3").resolve(shim);
        Files.createDirectories(first.getParent());
        Files.createDirectories(second.getParent());
        Files.writeString(first, "class VersionPlatform {}\n");
        Files.writeString(second, "class VersionPlatform { /* diverged */ }\n");

        List<String> drift = findDrift(root);

        assertTrue(drift.stream().anyMatch(s -> s.contains("VersionPlatform")),
                "a diverged identical copy must fail the guard: " + drift);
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
            // Java level must agree in all three places it is claimed: the
            // compile release, the mixins compatibilityLevel and the
            // manifest's java requirement.
            String release = captureOrNull(buildGradle, JAVA_RELEASE);
            String compat = captureOrNullFile(subproject.resolve("src/main/resources/infusedmobs.mixins.json"),
                    COMPATIBILITY_LEVEL);
            String javaClaim = captureOrNullFile(subproject.resolve("src/main/resources/fabric.mod.json"),
                    JAVA_CLAIM);
            if (!(release != null && release.equals(compat) && release.equals(javaClaim))) {
                drift.add(generation + ": Java level drift — build.gradle release '" + release
                        + "', mixins compatibilityLevel 'JAVA_" + compat
                        + "', manifest java claim '>=" + javaClaim + "' must all agree");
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
            // The matrix JDK must match the generation's compile release:
            // too old cannot compile it, too new smokes a different runtime.
            checkMatrixJdk(ci, drift, generation, root.resolve(VERSIONED_ROOT).resolve(generation)
                    .resolve("build.gradle"));
        }
        checkMatrixJdk(ci, drift, "common", root.resolve("common/build.gradle"));

        // settings.gradle must map each project onto its own folder; a swap
        // silently builds one version's sources under another's name.
        String settings = "";
        Path settingsFile = root.resolve("settings.gradle");
        if (Files.isRegularFile(settingsFile)) {
            settings = Files.readString(settingsFile);
        }
        for (String generation : generations) {
            Pattern projectDir = Pattern.compile("project\\(\\s*['\"]:?" + Pattern.quote(generation)
                    + "['\"]\\s*\\)\\s*\\.projectDir\\s*=\\s*file\\(\\s*['\"]"
                    + VERSIONED_ROOT + "/" + Pattern.quote(generation) + "['\"]\\s*\\)");
            if (!projectDir.matcher(settings).find()) {
                drift.add(generation + ": settings.gradle must map ':" + generation
                        + "' projectDir to " + VERSIONED_ROOT + "/" + generation);
            }
        }

        // The root properties feed the shared compile; the Reference Shim
        // folder (the one common pulls sources from) must claim the same
        // minecraft/fabric-api versions there.
        Path commonBuild = root.resolve("common/build.gradle");
        Path rootProperties = root.resolve("gradle.properties");
        String reference = captureOrNullFile(commonBuild, REFERENCE_SHIM);
        Path referenceProperties = reference == null ? null : root.resolve(VERSIONED_ROOT).resolve(reference)
                .resolve("gradle.properties");
        if (reference == null || !Files.isRegularFile(rootProperties)
                || !Files.isRegularFile(referenceProperties)) {
            drift.add("root gradle.properties must equal the Reference Shim folder's properties"
                    + " (common must name its Reference Shim folder and both property files must exist)");
        } else {
            Properties rootProps = loadProperties(rootProperties);
            Properties referenceProps = loadProperties(referenceProperties);
            for (String key : referenceProps.stringPropertyNames()) {
                if (!referenceProps.getProperty(key).equals(rootProps.getProperty(key))) {
                    drift.add(reference + ": root gradle.properties '" + key + "' ('"
                            + rootProps.getProperty(key) + "') must equal the Reference Shim folder's '"
                            + referenceProps.getProperty(key) + "'");
                }
            }
        }

        // Byte-identical Shim copies and build files must not drift apart.
        for (CopyGroup group : IDENTICAL_COPIES) {
            checkIdenticalCopies(root, drift, group.path(), group.generations());
        }
        checkHoverDescriptor(root, drift);
        return drift;
    }

    /** The CI matrix JDK for one project must equal its build.gradle compile release. */
    private static void checkMatrixJdk(String ci, List<String> drift, String project,
                                       Path buildGradle) throws IOException {
        String release = captureOrNullFile(buildGradle, JAVA_RELEASE);
        Pattern matrixJdk = Pattern.compile("(?m)^\\s*-\\s*project:\\s*"
                + Pattern.quote(project) + "\\s*\\n\\s*java:\\s*(\\d+)");
        String ciJdk = captureOrNull(ci, matrixJdk);
        if (release == null || !release.equals(ciJdk)) {
            drift.add(project + ": CI matrix must run JDK " + release
                    + " (build.gradle release) but declares '" + ciJdk + "'");
        }
    }

    /** Flags missing copies and every copy that differs from the group's first copy. */
    private static void checkIdenticalCopies(Path root, List<String> drift, String relativePath,
                                             List<String> generations) throws IOException {
        List<byte[]> copies = new ArrayList<>();
        for (String generation : generations) {
            Path file = root.resolve(VERSIONED_ROOT).resolve(generation).resolve(relativePath);
            if (!Files.isRegularFile(file)) {
                drift.add(relativePath + ": copy missing in " + generation
                        + "; identical copies must exist in every folder of the group " + generations);
                return;
            }
            copies.add(Files.readAllBytes(file));
        }
        for (int i = 1; i < generations.size(); i++) {
            if (!java.util.Arrays.equals(copies.get(0), copies.get(i))) {
                drift.add(relativePath + ": identical copies diverged — " + generations.get(i)
                        + " differs from " + generations.get(0)
                        + "; copies must stay byte-identical (edit every copy in the group)");
            }
        }
    }

    /**
     * The 1.21.1 hover mixin differs from the modern copies only in its
     * {@code shouldShowName} descriptor lines: the body must match modulo
     * those lines, and each descriptor must be the one its version's
     * renderer actually declares — copying the modern descriptor over
     * 1.21.1 (or vice versa) crashes that client at launch.
     */
    private static void checkHoverDescriptor(Path root, List<String> drift) throws IOException {
        String relativePath = CLIENT_JAVA + "mixin/HoverNameTagMixin.java";
        Path legacy = root.resolve(VERSIONED_ROOT).resolve("1.21.1").resolve(relativePath);
        Path modern = root.resolve(VERSIONED_ROOT).resolve("26.4").resolve(relativePath);
        if (!Files.isRegularFile(legacy) || !Files.isRegularFile(modern)) {
            drift.add(relativePath + ": hover copies must exist in both 1.21.1 and 26.4");
            return;
        }
        String legacyText = Files.readString(legacy);
        String modernText = Files.readString(modern);
        if (!normalizeHoverDescriptor(legacyText).equals(normalizeHoverDescriptor(modernText))) {
            drift.add(relativePath + ": 1.21.1 copy diverged from the modern copies"
                    + " beyond its shouldShowName descriptor lines");
        }
        String legacyDescriptor = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z";
        String modernDescriptor = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z";
        if (!legacyText.contains(legacyDescriptor) || legacyText.contains("LivingEntity;D)Z")) {
            drift.add("1.21.1: HoverNameTagMixin must declare the " + legacyDescriptor + " descriptor");
        }
        if (!modernText.contains(modernDescriptor)) {
            drift.add("26.4: HoverNameTagMixin must declare the " + modernDescriptor + " descriptor");
        }
    }

    /**
     * Blanks the two descriptor lines (the {@code @Inject} line and the
     * handler signature) so they don't count as drift; the per-version
     * descriptor content itself is pinned separately in {@link #checkHoverDescriptor}.
     */
    private static String normalizeHoverDescriptor(String text) {
        StringBuilder normalized = new StringBuilder();
        for (String line : text.lines().toList()) {
            boolean descriptorLine = line.contains("shouldShowName") || line.contains("infusedmobs$hoverNameTag");
            normalized.append(descriptorLine ? "<shouldShowName descriptor>" : line).append('\n');
        }
        return normalized.toString();
    }

    private static Properties loadProperties(Path file) throws IOException {
        Properties properties = new Properties();
        try (var input = Files.newInputStream(file)) {
            properties.load(input);
        }
        return properties;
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
