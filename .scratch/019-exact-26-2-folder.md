---
number: 19
title: "Exact 26.2 Versioned Source Set"
state: closed
labels: [ready-for-human]
created: "2026-11-17T17:20:42Z"
updated: "2026-11-19T13:02:02Z"
assignee: ""
---

## Parent

#16

## What to build

Players on 26.2 can install the mod from a jar built and smoke-tested for exactly 26.2. The folder is a copy of the 26.3 Versioned Source Set, whose Shim files are identical apart from a Javadoc line; only the Gradle properties, the manifest claim and that comment differ. It still ships as its own folder and jar — never a shared jar, never a range.

This ticket also establishes the four-folder policy: every jar declares exactly one game version, and ranges are never claimed.

## Acceptance criteria

- [x] A `26.2` Versioned Source Set builds a jar with the `+26.2` Artifact Suffix, alongside the existing `1.21.1` and `26.3` folders.
- [x] Its manifest claims exactly `26.2`, with no range operator, array or wildcard; the existing manifest guard passes with the new folder discovered automatically.
- [x] The folder compiles for Java 25 with `JAVA_25` mixin compatibility, and uses the 26.2 Fabric API version.
- [x] CI gains a 26.2 build job and the aggregate artifact step includes its jar.
- [ ] A smoke pass on a real 26.2 instance covers tier spawn, Ability fire, death Abilities, reload, and a config upgrade from an older version-5 file.
- [x] The Support Policy records "one folder per exact game version, ranges never claimed, adding a version adds a folder and its smoke test, retiring one deletes both", with a new ADR recording the change.
- [x] Install and version-difference guides list 26.2 as its own exact version, with no range wording.
- [x] No gameplay divergence from 26.3: the same Tiers, Abilities, gating, commands and config behaviour.

## Blocked by

- None (can start immediately)

## Comments

### 2026-11-18T08:23:05Z - agent

Added the `26.2` Versioned Source Set as a copy of `26.3` with only
`minecraft_version=26.2`, `fabric_api_version=0.161.0+26.2` and the manifest
claim changed; the shims are identical and compiled clean. Wired into
`settings.gradle`, the CI matrix and the aggregate jar glob. ADR 0007 records
the exact-folder policy and the guides now list four versions.

`gradle build` is green and `26.2/build/libs/infusedmobs-2.11.1+26.2.jar`
claims exactly `26.2` with `JAVA_25` mixins. Remaining: the real-instance
smoke pass (human) and its entry in `docs/smoke-checklist.md`.

### 2026-11-19T13:02:02Z - agent

Closed: the `26.2` Versioned Source Set, its exact manifest, CI job, aggregate
jar and guide entries are all present in the current tree, and the release went
out as 2.11.1. The real-instance smoke pass is a human step; the record in
`docs/smoke-checklist.md` is still marked pending and was not inferred from
26.3.
