---
number: 24
title: "Exact 26.4 Versioned Source Set and the command seam it needs"
state: open
labels: [ready-for-agent]
created: "2026-12-13T00:00:00Z"
updated: "2026-12-13T00:00:00Z"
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

- [ ] `versions/26.4` is a new Versioned Source Set pinned to `minecraft_version=26.4` and `fabric_api_version=0.169.3+26.4`, building `infusedmobs-2.11.4+26.4.jar`.
- [ ] Its manifest claims exactly `26.4` with no range operator, array or wildcard, and `"fabricloader": ">=0.20.1"`; the other four manifests keep `>=0.19.3`.
- [ ] `common/` compiles and tests without naming `CommandBuildContext`; the gamemaster requirement, word argument and world-id suggestions all cross `PlatformHooks`.
- [ ] All five shims implement the grown seam, and `VersionShimParityTest` covers the new members against every shim.
- [ ] `common/build.gradle`'s Reference Shim and the root `gradle.properties` pins move to 26.4, and `CONTEXT.md` records **Reference Shim** as a term.
- [ ] Loader 0.20.1 and Loom 1.19 build all five Versioned Source Sets plus `common`; if a higher Loom is needed for the legacy modules, the ticket says which one and why.
- [ ] ADR 0008 records that the seam owns version-divergent command registration, and ADR 0007's supported set and "near-copy" claim are corrected.
- [ ] `settings.gradle`, the CI matrix, the aggregate jar glob, the install / compatibility / version-differences / FAQ / modpack guides and `docs/smoke-checklist.md` all list five exact versions with no range wording.
- [ ] `mod_version` is `2.11.4`; the changelog has an Added entry for 26.4 support and a Changed note if the seam changed any internal shape.
- [ ] No gameplay divergence from 26.3: the same Tiers, Abilities, gating, commands and config behaviour; the new Frostbite and Freezing content is not specially handled.
- [ ] A smoke pass on a real 26.4 instance is recorded in `docs/smoke-checklist.md` as **pending** — the human step is not inferred and not claimed.

## Blocked by

- #23 — establishes `versions/` and repairs the wiring the move strands.
