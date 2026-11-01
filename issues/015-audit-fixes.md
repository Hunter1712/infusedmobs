---
number: 15
title: "Fix audit findings: restore, cleanup, gating, and stale docs"
state: closed
labels: [ready-for-agent]
created: "2026-11-01T21:24:07Z"
updated: "2026-11-01T22:24:34Z"
assignee: ""
---

## Problem Statement

A repository audit found two data/stat bugs and a set of smaller correctness,
growth, and documentation problems:

- A world restart multiplies an Infused Mob's max health again (Shade 2×→4×,
  Doom 3×→9×, Void 4×→16×) because restore re-applies the Tier multiplier to
  an attribute base that the entity save already carries. Restore also
  full-heals the mob.
- A config file that exists but cannot be read is silently overwritten with
  defaults, destroying the user's settings.
- Chunk unloads leave live tier state behind, so the per-second TICK scan and
  the live registry grow without bound until the mob dies.
- A mob that changes dimension never stores its roll in the new level, so it
  re-rolls after a restart.
- Bequest crashes with a null-pointer exception when a persisted ability id is
  no longer registered.
- Rupture still creates split copies in blacklisted or gamerule-disabled
  dimensions.
- Hiding nametags clears a mob's player-given custom name.
- Every monster that rolls nothing is persisted forever, so saved roll data
  grows with every spawn.
- Infinity or huge finite health/XP multipliers pass config clamping.
- Tier and Bequest documentation describes old numbers and old behaviour.
- The 26.3 Thorns branch duplicates the same call in both arms.
- Bequest's candidate record carries an unused `distance` field.

## Solution

Make restore a registration-only operation: the persisted roll is restored
exactly, but stats and current health are left to the entity save. Leave an
unreadable config file untouched and keep defaults in memory only. Clear live
state when an entity leaves a level and keep persisted state for reload; clear
both on death or despawn; clear live state when the server stops. Copy a live
roll into the destination level on a dimension change. Filter Bequest
conversions against the live ability pool and resolve abilities defensively.
Gate Rupture through the same InfusionGate as every other infusion entry point.
Only clear a nametag when it is the mod-generated one. Cap the persisted roll
store and prune empty rolls first. Clamp non-finite and excessive multipliers.
Update the stale tier/Bequest text and delete the redundant branch and unused
field.

## User Stories

1. As a player returning to a saved world, I want my Infused Mobs to keep the
   same max health, so that a Shade stays 2× and a Void stays 4× instead of
   compounding on every restart.
2. As a player returning to a saved world, I want restored mobs not to be
   silently full-healed, so that damage I dealt before saving still matters.
3. As a server operator, I want a config file that cannot be read to stay on
   disk unchanged, so that a transient read failure never destroys my tuning.
4. As a server operator, I want defaults used in memory when the config cannot
   be read, so that the mod still starts and I can fix the file.
5. As a player exploring new chunks, I want unloaded mobs to stop being
   tracked live, so that the TICK scan does not grow with every chunk I visit.
6. As a player returning to an unloaded chunk, I want the mob's persisted roll
   restored, so that it keeps its Tier and abilities.
7. As a player travelling through a portal, I want an Infused Mob to keep its
   roll in the destination dimension, so that it does not re-roll after the
   next restart.
8. As a player fighting a Bequest mob, I want the death ability to skip
   ability ids that no longer exist instead of crashing, so that a datapack or
   version change cannot break the death event.
9. As a player in a blacklisted or gamerule-disabled world, I want Rupture to
   spawn no split copies, so that the World Blacklist and Gamerule Gate apply
   to every infusion path.
10. As a player who names a mob with a name tag, I want hiding Infused Mob
    nametags to leave my custom name alone, so that my pet's name survives the
    toggle.
11. As a server operator, I want the persisted roll store to stay bounded,
    so that a long-running world does not accumulate one entry per vanilla
    monster that ever spawned.
12. As a server operator, I want empty rolls pruned before real rolls when the
    cap is reached, so that vanilla mobs are forgotten first.
13. As a server operator, I want an infinite or absurd health/XP multiplier
    clamped, so that a hand-edited config cannot create unkillable mobs or
    overflow loot calculations.
14. As a player reading the guide, I want the Tier table and roll ranges to
    match the shipped defaults, so that I can reason about spawn chances.
15. As a player reading the guide, I want the Bequest description to match the
    current conversion behaviour, so that I know what will happen when a
    Bequest mob dies.
16. As a maintainer, I want the smoke checklist to test current Bequest
    behaviour, so that release verification does not chase removed overflow
    mechanics.
17. As a maintainer, I want the version descriptions to list all four tiers,
    so that the published metadata does not advertise an incomplete ladder.
18. As a maintainer, I want the 26.3 Thorns adapter to have one call instead of
    two identical arms, so that the version shim stays honest and small.
19. As a maintainer, I want Bequest's candidate data to carry only fields the
    plan reads, so that the pure seam has no dead weight.

## Implementation Decisions

- **Restore is registration-only.** `MobTierManager` gains a pure
  tracking decision that maps (live tracked, persisted roll) to skip, restore,
  or roll. Restore registers the roll and nametag but never calls the health
  boost or resets current health. Fresh rolls and summons still apply stats.
- **Dimension copy.** When live state exists but the current level has no
  persisted roll, the live roll is stored in that level before returning.
- **Removal policy is pure and testable.** A removal reason maps to live-only,
  both, or no cleanup. Chunk/player unloads clear live state only; despawn
  clears both; death and dimension change are left to their existing paths so
  DEATH abilities can still read the roll.
- **Unload and stop events.** The mod registers the server entity unload event
  for live-state cleanup and the server-stopped event to clear all live state.
  Persisted rolls are untouched by both.
- **Config IO takes a `Path`.** The public load/save entry points resolve the
  Fabric config directory and delegate to a package-private path-taking loader.
  A read failure sets in-memory defaults and returns without saving.
- **Multiplier clamp.** Health and XP multipliers above a documented sane
  maximum clamp down; non-finite values clamp to the nearest bound. Spawn
  chance keeps its existing `(0, 1]` rule, which already handles infinities.
- **Bequest known ids.** The conversion plan accepts the known ability-id set
  as an argument, filters transferable ids through it, and `apply` resolves the
  chosen id defensively before assigning. The unused candidate distance field
  is removed; ordering still happens on live mobs before the plan.
- **Rupture gate.** `SplitEffect` checks the same ACTIVE gate as Bequest before
  spawning or assigning copies.
- **Nametag ownership.** Hiding compares the current custom name with the
  generated tag text and clears only on a match. Refresh computes the tag text
  in both the show and hide paths.
- **Bounded roll store.** `TierRollStore` gains a default cap and a
  package-private cap constructor for tests. Insertion prunes empty rolls
  first, then evicts arbitrary entries until the cap holds.
- **Documentation and lean changes.** Update the Tier numbers, roll shares,
  Cinder multiplier, Bequest behaviour, smoke steps, and version descriptions.
  Collapse the 26.3 Thorns branch and remove the unused field.

## Testing Decisions

Good tests pin externally observable behaviour at the highest existing seam:
plain data in, plain data out, with no Minecraft bootstrap and no disk outside
a temporary directory.

- **MobTierManager tracking and removal decisions** are pure package-private
  functions tested in `MobTierManagerTest`. They pin that a persisted roll
  restores without stats, a live roll skips, an unloaded roll restores, chunk
  unload clears live only, and dimension change clears nothing.
- **Restart persistence** stays in `RestartRestoreTest`; its documentation is
  corrected to state that entity saves carry attribute bases, so restore must
  not re-apply them.
- **Bequest planning** is tested through `BequestEffect.planConversions` with a
  supplied known-id set. Existing tests keep their ordering/cap coverage and a
  new case pins that unknown ids are filtered.
- **Config clamping** is tested through the existing `clamped` seam in
  `ModConfigClampTest`, adding infinite and huge finite multipliers.
- **Config IO** uses a new temporary-directory test for the path-taking loader:
  an unreadable file (invalid UTF-8) must remain byte-for-byte unchanged while
  the in-memory instance falls back to defaults. This follows the existing
  disk-free `ModConfigParseTest` style.
- **Roll-store cap** is tested through `TierRollStore`'s public get/put with the
  package-private small cap, pinning empty-first pruning and the hard cap.
- **Nametag ownership** is tested through a pure name-comparison helper in
  `NametagPresentationTest`.
- Prior art: `MobTierManagerTest`, `BequestEffectTest`, `ModConfigClampTest`,
  `TierRollStoreTest`, and `NametagPresentationTest` all follow the same
  pure-data style.

## Out of Scope

- Re-litigating issue #014 (Bequest converts vanilla mobs into Cinder); only
  the crash, dead field, and stale docs are in scope.
- Changing Tier defaults, ability counts, or config schema/version.
- Adding new commands, config fields, or user-facing features.
- Persisting live state across chunk unloads; ADR-0003 keeps live and persisted
  stores separate.
- Fixing the unrelated 1.21.1 Thorns adapter, which has a single call already.

## Further Notes

- The restore fix depends on both supported versions saving attribute bases
  (`attributes` / `base`), which they do; the old restart test's premise that
  vanilla never persists modified bases was wrong.
- The removal policy deliberately does not clear on `KILLED`: the DEATH trigger
  must read the roll before cleanup, and it already clears both stores.
- The roll-store cap is a safety bound, not a gameplay feature; arbitrary
  eviction only happens when the store is full of real rolls, which is already
  pathological.

## Comments

### 2026-11-01T22:24:34Z - agent

Implemented all 19 user stories. Restore is registration-only, live state is
cleared on unload/stop with persisted rolls kept, dimension changes copy the
live roll, config IO takes a `Path` and refuses saves after a failed read,
Bequest filters unknown ids, Rupture is gated, nametag clearing is
ownership-checked, and the roll store is capped with empty-first pruning.
Multiplier clamping, the Thorns collapse, the dead field, and the stale docs
are done too.

Verified with `gradle :common:test`, `gradle build`, and
`bash scripts/check-docs.sh`. Three review passes (standards and spec) ended
clean; `TierRollStore(Map)` not pruning at construction is an intentional
match to the spec's insertion-time wording.
