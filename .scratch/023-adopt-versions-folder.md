---
number: 23
title: "Adopt the versions/ folder for Versioned Source Sets"
state: open
labels: [ready-for-agent]
created: "2026-12-13T00:00:00Z"
updated: "2026-12-13T00:00:00Z"
assignee: ""
---

## What to build

Every Versioned Source Set moves from a root-level folder (`1.21.1/`,
`1.21.11/`, `26.2/`, `26.3/`) to `versions/<same name>/`, so the repo root holds
only `common/` and `versions/`. The ticket is a pure layout change: no shim,
manifest, gameplay, config or version-claim behaviour may differ afterwards.

Moving a folder changes where Gradle looks, so the same ticket repairs every
consumer the move strands. Three of those currently fail silently rather than
loudly, which is why they belong in this ticket and not in a later one:

- `settings.gradle` includes `'26.3'` etc. with no `projectDir` remap, so Gradle
  looks for a folder that no longer exists.
- `common/build.gradle` pins its Reference Shim `srcDir` at the old root path.
- `ManifestVersionClaimTest.versionedFolders()` scans only root-level folders, so
  after the move it discovers none and the exact-version guard passes vacuously.

The ticket also renames the issue tracker: issues live in `.scratch/` from now on,
and `AGENTS.md`, `docs/agents/issue-tracker.md` and `.scratch/README.md` are
rewritten to say so. `.scratch/` holds six tickets' closure history that
`issues/` at HEAD never received, so the tracked `issues/` folder is deleted
rather than restored.

## Acceptance criteria

- [ ] All four Versioned Source Sets live under `versions/`, and git records the move as renames, not delete+add.
- [ ] `settings.gradle` keeps the same Gradle project names (`include '26.3'` plus a `projectDir` remap), so `:26.3:build` task paths are unchanged.
- [ ] `common/build.gradle`'s Reference Shim `srcDir` points at `versions/26.3/src/main/java`.
- [ ] `ManifestVersionClaimTest` discovers versioned folders under `versions/`, still checks the CI matrix, task path and aggregate jar glob for each, and a deliberately stale copy still fails it — no vacuous pass.
- [ ] `.github/workflows/build.yml` aggregate globs read `versions/<v>/build/libs/infusedmobs-*.jar`; matrix entries are otherwise unchanged.
- [ ] Path claims in `README.md`, `AGENTS.md`, `docs/smoke-checklist.md` and `docs/research/1.21.1-loom-mappings.md` name `versions/<v>/…`.
- [ ] `AGENTS.md`, `docs/agents/issue-tracker.md` and `.scratch/README.md` describe `.scratch/` as the tracker; `issues/` is gone from the tree.
- [ ] `.gitignore` covers the untracked toolchain (`jdk-*/`).
- [ ] `gradle :common:test`, `gradle build` and `bash scripts/check-docs.sh` are green, and each jar still claims exactly its own game version.
- [ ] No gameplay, shim, manifest or config divergence from the pre-move tree.

## Blocked by

- None
