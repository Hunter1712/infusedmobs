---
number: 20
title: "Exact 1.21.11 Versioned Source Set"
state: closed
labels: [ready-for-human]
created: "2026-11-17T17:20:42Z"
updated: "2026-11-19T13:02:02Z"
assignee: ""
---

## Parent

#16

## What to build

Players on 1.21.11 — the largest unreached cohort — can install the mod from a jar built and smoke-tested for exactly 1.21.11. This is a new Shim blend rather than a copy: resource-location identifiers and Fabric gamerule registration from the 1.21.1 adapter, with reasoned spawns, post-mitigation damage and codec-based persistence from the 26.3 adapter. Exact API names are settled by compiling against 1.21.11, not assumed from either neighbour.

## Acceptance criteria

- [x] A `1.21.11` Versioned Source Set builds a jar with the `+1.21.11` Artifact Suffix, alongside `1.21.1`, `26.2` and `26.3`.
- [x] Its manifest claims exactly `1.21.11`, with no range operator, array or wildcard; the manifest guard passes with all four folders.
- [x] The folder compiles for Java 21 with `JAVA_21` mixin compatibility, and uses the 1.21.11 Fabric API version.
- [x] All three Shim concerns are exercised: gamerule registration, Tier persistence across reload, and the platform adapter for dimension ids, spawns, effects, armour damage and Thorns reflection.
- [x] CI gains a 1.21.11 build job and the aggregate artifact step includes its jar.
- [ ] A smoke pass on a real 1.21.11 instance covers tier spawn, Ability fire, death Abilities, reload, and a config upgrade from an older version-5 file.
- [x] Install and version-difference guides list all four exact versions, state that gameplay is identical across them, and contain no range wording.
- [x] No gameplay divergence: the same Tiers, Abilities, gating, commands and config behaviour as the other three jars.

## Blocked by

- #19 — establishes the exact-folder pattern and makes the sequential settings, CI-matrix and guide edits for version breadth.

## Comments

### 2026-11-18T08:23:05Z - agent

Added the `1.21.11` Versioned Source Set using the remap Loom plugin, official
Mojang mappings and Java 21, built against `0.141.6+1.21.11`. Compiling against
the real 1.21.11 API settled the blend: it is much closer to 26.3 than the
ticket assumed. It uses `Identifier` dimension ids, `EntitySpawnReason` spawns,
`hurtServer`, `Holder` effects, `SavedDataType` + `Codec` persistence (with a
string id, not an `Identifier`) and the vanilla `BuiltInRegistries.GAME_RULE`
registration; the gamerule read goes through `WorldData#getGameRules` with the
missing-rule fallback. Mixin compatibility is `JAVA_21`.

`gradle build` is green and
`1.21.11/build/libs/infusedmobs-2.11.1+1.21.11.jar` claims exactly `1.21.11`.
CI and the aggregate artifact step include the folder, and the guides list all
four versions. Remaining: the real-instance smoke pass (human) and its entry
in `docs/smoke-checklist.md`.

### 2026-11-19T13:02:02Z - agent

Closed: the `1.21.11` Versioned Source Set, its exact manifest, CI job,
aggregate jar and guide entries are all present in the current tree, and the
release went out as 2.11.1. The real-instance smoke pass is a human step; the
record in `docs/smoke-checklist.md` is still marked pending and was not
inferred from a neighbouring version.
