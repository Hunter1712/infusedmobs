---
number: 36
title: "Support Current Version only (stop releasing all jars)"
state: closed
labels: [ready-for-agent]
created: "2026-12-24T15:27:05Z"
updated: "2026-12-24T15:27:05Z"
assignee: ""
---

## Problem Statement

The mod publishes five jars — one per exact Minecraft version (`1.21.1`, `1.21.11`, `26.2`, `26.3`, `26.4`) — each from its own folder under `versions/`, plus a shared `common/` project. Every Release builds, smoke-tests and publishes all five, and every bug has five surfaces. The maintainer wants to stop releasing all jars: support only the latest Minecraft version, and only ever the latest.

## Solution

One exact Minecraft version is supported at a time: the **Current Version**, today `26.4.1`. The other five (`1.21.1`, `1.21.11`, `26.2`, `26.3`, `26.4`) freeze at mod `2.12.1` — their published jars stay downloadable, they get no new builds and no backports, ever. The multi-project layout collapses into a single root project (`src/main`, `src/client`, `src/test` at repo root); `versions/` and `common/` are deleted. The next mod **Release** (a later change; this cutover does not bump `mod_version`) ships only `infusedmobs-<mod>+26.4.1.jar`.

## User Stories

1. As a player on `26.4.1`, I want exactly one jar to download, so that choosing is trivial.
2. As a player on a frozen version (`1.21.1`–`26.4`), I want the `2.12.1` jar for my version to stay downloadable, so that my existing install keeps working.
3. As a player, I want docs to name one supported version, so that support questions have one answer.
4. As a maintainer, I want every future feature and fix to land on one Minecraft version only, so that there is one build, one smoke surface and one bug surface.
5. As a maintainer, I want the switch to a newer Minecraft version to be atomic, so that the old version retires in the same change that Releases the new one — no overlap window where both get features, no gap where neither is supported.
6. As a maintainer, I want `gradle build` at the root to produce the single Current Version jar, so that the build matches the published artifact.
7. As a maintainer, I want CI to build and server-smoke one project, so that the five-job matrix disappears.
8. As a maintainer, I want deleting a frozen version's folder to be safe, so that clutter does not accumulate; its source remains recoverable from git history/tags.

## Implementation Decisions

- **Support Policy**: exactly one exact Minecraft version at a time — the **Current Version** (today `26.4.1`). No ranges, never claimed, no second version, no overlap. **Current Version** replaces "latest" (which collides with **Release** = publishing one jar).
- **Switch rule**: Current Version = the newest Minecraft version ported, smoke-tested and Released — not Mojang's ship date. If Mojang ships `26.5` before the port is ready, `26.4.1` remains Current until its Release; the old version retires atomically in that same Release change.
- **No backports, ever**: fixes (including crashes) land only on the Current Version. Frozen jars are never patched again, following the `1.20.1`-through-`2.9.2` precedent.
- **Frozen set**: `1.21.1`, `1.21.11`, `26.2`, `26.3`, `26.4` freeze at mod `2.12.1`. Published jars stay on Modrinth untouched and downloadable; no takedown. Docs mark them unsupported.
- **Atomic cutover**: one change — rename/repoint to `26.4.1`, delete frozen folders, rewrite settings/CI, rewrite live docs, edit ADR 0007 in place, delete ADR 0009 and issue 035 files, update `CONTEXT.md`, simplify the manifest guard. No intermediate state claims two versions.
- **Doc mechanics** (maintainer override, recorded here): ADR 0009 and `.scratch/035-one-jar-per-generation.md` are **deleted outright** (superseding the tracker close-convention of `state: closed` + comment, and erasing ADR 0009's reversal trail). ADR 0007 is **edited in place** to the latest-only policy instead of superseded by a new ADR.
- **Layout**: `common/` and `versions/` are deleted as projects. `common` sources move into the root project (`common/src/main` → `src/main`, `common/src/client` → `src/client`, `common/src/test` → `src/test`), merged with the `26.4` shim sources. Root `build.gradle` becomes the mod build; root `settings.gradle` is root-only (no `include`s). The **Reference Shim** pattern dies with the second project. **Versioned Source Set** is retired; the root project is the only project.
- **Version pins**: `minecraft_version=26.4.1` (root `gradle.properties` and the `fabric.mod.json` `"minecraft"` claim, exact, no range), Fabric API `0.170.1+26.4.1`, loader floor `>=0.20.1`, Loom `1.19.7` (kept unless the `26.4.1` build proves otherwise), Java 25 compile/release.
- **Artifact Suffix**: `+<Current Version>` derived from `minecraft_version` in the root build (not `project.name`, which is now the root project). Jar: `infusedmobs-<mod_version>+26.4.1.jar`, landing in root `build/libs/`.
- **CI**: one JDK 25 job — root `:build` + headless dedicated-server smoke to `Done (` on root `runServer` — plus the `docs-lint` job. Per-version matrix, aggregate all-jars job and `versions/*/build/libs/` artifact globs are deleted.
- **Manifest guard**: `ManifestVersionClaimTest` shrinks to a root-aware single-version check (`gradle.properties` == manifest claim == suffix base == CI wiring, all = Current Version). Folder-name and identical-copy-group checks are deleted (no folders/copies remain). `VersionShimParityTest` (behavioral, fake + real adapter) is kept unchanged.
- **Docs scope**: rewrite live docs only — `CONTEXT.md` (Versioning section: add **Current Version**, rewrite **Support Policy** to single-version, retire **Reference Shim** and **Versioned Source Set**, update **Artifact Suffix**/**Release**/**Shim**), `README.md`, `PROJECT_DESCRIPTION.md`, `docs/guide/*`, `docs/smoke-checklist.md`, `AGENTS.md` deploy path (`build/libs/`), `docs/agents/review.md`/`domain.md` if they cite `versions/`. Historical records untouched: `CHANGELOG.md` entries, `docs/research/*`, closed `.scratch` issues, ADR 0001/0002/0008 bodies.
- **CHANGELOG**: this cutover adds an `Unreleased` > `Removed` note freezing the five versions at `2.12.1`. **No `mod_version` bump in this change** (stays `2.12.1`) and no new version heading; the next Release bumps and ships `+26.4.1` only.

## Testing Decisions

- Good tests assert external behaviour at the highest seam: root `gradle :test` (full `:common:test` equivalent, now root) passes; root `gradle build` produces exactly the `+26.4.1` jar; the shrunk guard fails on pin/claim/suffix/CI skew; root server smoke reaches `Done (`.
- Seam plan: reuse the existing manifest-guard seam (shrunk, root-aware) and the existing CI server-smoke step (now single-job at root). No new seams.
- Prior art: the exact-version manifest guard and its stale-copy detection cases (`ManifestVersionClaimTest`), the CI smoke-start step keyed on the `Done (` log line (`.github/workflows/build.yml`), the behavioral `VersionShimParityTest`.
- Client/gameplay paths remain covered by maintainer gameplay testing during prod, per current practice; server-start CI cannot exercise client mixins.

## Out of Scope

- Bumping `mod_version` or publishing a `26.4.1` jar (the Release that first ships `+26.4.1` is a later change).
- Taking down frozen `2.12.1` jars from Modrinth, or patching them.
- Rebuilding the dropped `1.21.x` Java 21 line or any frozen version.
- Scrubbing historical docs (`docs/research/*`, closed issues, old CHANGELOG entries).
- Gameplay, config-format, tier/ability or saved-data changes. `26.4.1` matches the `26.4` API surface (issue 035 spike), so no Shim changes are expected beyond the pin/claim move.

## Further Notes

- Settled in a grilling session (2026-12-24): six rounds, Q1–Q26. Deviations from the recommending defaults, all maintainer-directed: delete ADR 0009 + issue 035 files outright (Q9); move the sole project to repo root `src/` instead of keeping `versions/26.4.1/` (Q13/Q14/Q20); keep the manifest guard shrunk rather than deleting it (Q21); no `mod_version` bump in the cutover (Q19/Q25).
- Facts relied on: Fabric API `0.170.1+26.4.1` exists on Maven; `26.4.1` Loom cache present locally; `26.4.1` matches the `26.4` surface (spike in the deleted issue 035 — its epoch note `{26.4–26.4.1}` is the source).
- Sequencing: author the spec (this issue) → atomic cutover → verify (`gradle :test`, `gradle build`, root server smoke, `bash scripts/check-docs.sh`) → maintainer gameplay smoke on a real `26.4.1` instance before the next Release claims support.

## Comments

- 2026-12-24: Atomic cutover implemented on master (the four support-current-version-only subtickets resolved inline; no separate integration branch was needed since all 029–034 refactors landed first). Layout: `common/` + `versions/` deleted; sources moved to root `src/{main,client,test}` merged with the byte-identical 26.4 shims. Pins: `minecraft_version=26.4.1`, Fabric API `0.170.1+26.4.1`, loader floor `>=0.20.1`, suffix derived from the pin (`infusedmobs-2.12.1+26.4.1.jar` in root `build/libs/`). CI: single JDK 25 build + headless server smoke + docs-lint. `ManifestVersionClaimTest` shrunk to the root-aware single-version guard with negative pins. Docs: ADR 0009 and issue 035 deleted outright, ADR 0007 edited in place, CONTEXT.md Versioning rewritten, live docs name only 26.4.1, CHANGELOG Unreleased Removed note (frozen set at 2.12.1; **no mod_version bump**). Verified: `gradle :test` green, `gradle build` produces exactly the one jar, server smoke reaches `Done (`, `bash scripts/check-docs.sh` passes.
- **Pending (maintainer):** in-game gameplay smoke on a real 26.4.1 instance before the next Release claims support — server-start CI cannot exercise client paths (subticket 04's last box). No `mod_version` bump or publishing in this change, per spec.
