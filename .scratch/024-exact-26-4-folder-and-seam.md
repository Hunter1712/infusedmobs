---
number: 24
title: "Exact 26.4 Versioned Source Set and the command seam it needs"
state: closed
labels: [ready-for-agent]
created: "2026-12-13T00:00:00Z"
updated: "2026-12-15T09:35:00Z"
assignee: ""
---

## Part of #23

## What to build

Players on 26.4 — the Deep Freeze drop, released 2026-12-08 — can install the mod
from a jar built and smoke-tested for exactly 26.4, alongside `1.21.1`,
`1.21.11`, `26.2` and `26.3`. Five exact versions, five jars, no ranges.

26.4 is not a near-copy bump like 26.2. It removes `CommandBuildContext` and
replaces the Brigadier argument types the shared command tree uses
(`StringArgumentType` → `StringArgument`), and Brigadier predicates and
suggestion lambdas in `.requires` / `.suggests` now crash at world load. Because
`common/` is compiled into every jar, the fix cannot live in a version folder:
the `PlatformHooks` seam grows to own version-divergent command registration —
the gamemaster permission node, the string argument factory and the suggestion
source — while `common/` keeps naming only the seam.

The same ticket bumps the toolchain the 26.4 toolchain asks for (Loader 0.20.1,
Loom 1.19) and moves the Reference Shim to 26.4.

## Acceptance criteria

- [x] `versions/26.4` is a new Versioned Source Set pinned to `minecraft_version=26.4` and `fabric_api_version=0.169.3+26.4`, building `infusedmobs-2.11.4+26.4.jar`.
- [x] Its manifest claims exactly `26.4` with no range operator, array or wildcard, and `"fabricloader": ">=0.20.1"`; the other four manifests keep `>=0.19.3`.
- [x] `common/` uses no 26.4-only command type and names no `CommandBuildContext`; the gamemaster requirement, word arguments, greedy argument, string reads, entity argument and suggestion wrappers all cross `PlatformHooks`.
- [x] All five shims implement the grown seam, and `VersionShimParityTest` covers the new members against every shim.
- [x] `common/build.gradle`'s Reference Shim and the root `gradle.properties` pins move to 26.4, and `CONTEXT.md` records **Reference Shim** as a term.
- [x] Loader 0.20.1 and Loom 1.19 build all five Versioned Source Sets plus `common`; if a higher Loom is needed for the legacy modules, the ticket says which one and why.
- [x] ADR 0008 records that the seam owns version-divergent command registration, and ADR 0007's supported set and "near-copy" claim are corrected.
- [x] `settings.gradle`, the CI matrix, the aggregate jar glob, the install / compatibility / version-differences / FAQ / modpack guides and `docs/smoke-checklist.md` all list five exact versions with no range wording.
- [x] `mod_version` is `2.11.4`; the changelog has an Added entry for 26.4 support and a Changed note if the seam changed any internal shape.
- [x] No gameplay divergence from 26.3: the same Tiers, Abilities, gating, commands and config behaviour; the new Frostbite and Freezing content is not specially handled.
- [ ] A smoke pass on a real 26.4 instance is recorded in `docs/smoke-checklist.md` as **pending** — the human step is not inferred and not claimed.

## Blocked by

- #23 — establishes `versions/` and repairs the wiring the move strands.

## Release

Five jars build from `versions/<version>/build/libs` at `mod_version=2.11.4`.
Before publishing:

1. Human smoke pass on a real 26.4 instance per `docs/smoke-checklist.md`;
   fill its 26.4 row (currently `pending`) with the date and result.
2. Re-run the 26.3 row if the command seam changed anything observable there.
3. Publish one Modrinth entry per exact jar: `+1.21.1`, `+1.21.11`, `+26.2`,
   `+26.3`, `+26.4`. No entry claims a version range.

## Comments

### 2026-12-15T09:35:00Z - agent

Closed: `versions/26.4` is a new Versioned Source Set pinned to
`minecraft_version=26.4`, `fabric_api_version=0.169.3+26.4`, building
`infusedmobs-2.11.4+26.4.jar` with `JAVA_25` mixins. Its manifest claims
exactly `26.4` with `"fabricloader": ">=0.20.1"`; the other four keep
`>=0.19.3`. `ManifestVersionClaimTest` discovers the fifth folder and the CI
matrix plus aggregate glob include it.

The command seam grew `wordArgument`, `greedyArgument`, `stringValue`,
`entityArgument` and a `suggestion` wrapper that keeps shared suggestion code
version-neutral. 26.4 implements the suggestion with
`ServerOnlyCustomSuggestion`/`SuggestionContext` because the tree is now packed
for the client; older versions keep the plain Brigadier provider. All five
shims implement every member, and `VersionShimParityTest` runs the 26.4
Reference Shim's suggestion adapter through `CustomSuggestion.unwrapOrThrow` —
the call the tree packer makes — so a provider the packer would reject fails
the suite instead of a world load. The `entityArgument` signature takes the
`buildContext` opaquely for the pre-26.4 versions; 26.4 ignores it, so
`common/` no longer names `CommandBuildContext` and the command tree is not
duplicated.

`common/build.gradle`'s Reference Shim and the root pins moved to 26.4. ADR 0008
records the seam decision; ADR 0007's supported set and near-copy claim are
corrected, and `CONTEXT.md` defines **Reference Shim**. Guides, smoke checklist
and changelog now list five exact versions. Verified with
`./gradlew :common:test` (330 tests, all green), `./gradlew build` (all five
jars plus `common`) and `bash scripts/check-docs.sh`. The real-instance 26.4
smoke pass remains a human step and is recorded as pending, not inferred.

### 2026-12-15T09:40:00Z - agent

Follow-up correction after the final bytecode check: the entity argument's build
context now crosses the seam as an opaque `Object`, so `common/` names
`CommandBuildContext` nowhere. The suggestion providers also cross the seam
(`suggestion(SuggestionHandler)`): 26.4's tree serialiser calls
`CustomSuggestion.castOrThrow` and throws on a plain Brigadier lambda at world
load, so the 26.4 adapter returns a `ServerOnlyCustomSuggestion` while older
versions return the provider unchanged. ADR 0008 and
`docs/research/26.4-command-api.md` now record both. Still pending: the real
26.4 world-load smoke pass that proves the wrappers behave end to end.
