---
number: 22
title: "Safe placement for Rupture split copies and summon"
state: closed
labels: [ready-for-agent]
created: "2026-11-26T09:00:00Z"
updated: "2026-11-29T21:24:38Z"
assignee: ""
---

## Problem Statement

A Rupture split copy is placed at a blind diagonal offset of 1.5 blocks from
the corpse, at the corpse's own Y. In a one-block-wide corridor, against a
wall or in a corner the copy's bounding box intersects blocks, and a copy that
starts at 60% max health suffocates within a few ticks. The corpse's own
position was valid space for the same body, so a copy can always fall back
there.

`/infusedmobs summon` places its mob at the crosshair point with the same
blind placement, so aiming at a wall can put the mob partly inside it.

## Solution

Add a shared `SafePlacement` module used by both Rupture and summon:

- **Promise:** a spot must (1) fit the entity's bounding box, (2) keep the
  corpse's footing when the corpse was grounded, and (3) not be inside a
  contact-hazard block unless the entity is immune.
- **Hazards:** fire, soul fire, lava, magma block, campfire and soul campfire
  are waived by `fireImmune()`; powder snow is waived by `!canFreeze()`;
  cactus, sweet berry bush and wither rose are never waived. The support block
  is checked too, so standing on magma or a campfire counts.
- **Search:** rings at 1.5 and 2.5 blocks; per ring planar at the corpse Y,
  then +1 Y, then -1 Y; eight directions ordered current diagonals
  (negative, positive), other diagonals, cardinals. Deterministic, first pass
  wins.
- **Rupture:** both copies share one taken set so they fan to opposite
  diagonals; if nothing passes, the copy spawns at the corpse's position — the
  two-copy contract always holds.
- **Summon:** tries the exact target first, then the same rings; collision and
  hazards but no footing (flying mobs must work in air). Nudges to the first
  pass and notes the adjustment in the success message; refuses with a message
  when nothing passes.

## User Stories

1. As a player who kills a Rupture mob in a one-block-wide corridor, I want
   both copies to appear in free space and survive, so that Rupture rewards
   the kill instead of wasting the copies.
2. As a player fighting in a corner or against a wall, I want copies not to
   spawn inside the wall and suffocate.
3. As a player on a staircase, I want copies to find the step above or below
   instead of stacking on the corpse.
4. As a player who kills a Rupture mob next to lava, I want copies placed in
   free, non-hazardous space when one exists.
5. As a player who kills a fire-immune Rupture mob in lava, I want its copies
   to spawn in the lava rather than be skipped, because the type is immune.
6. As a player killing a mob that died clipped into a block, I still want two
   copies, so Rupture never silently fizzles.
7. As an operator, I want `/infusedmobs summon` never to place a mob inside a
   wall, and to tell me when it moved the mob.
8. As an operator summoning a phantom into the air, I want the exact spot
   respected, because footing is not required.
9. As a developer, I want the placement order and selection pinned by pure
   tests, so a future radius or direction change is deliberate.

## Acceptance Criteria

- [x] `SafePlacement.candidates(origin)` returns 48 positions: rings 1.5 and
  2.5; per ring planar, +1 Y, -1 Y; eight directions ordered (-1,-1), (1,1),
  (-1,1), (1,-1), (0,-1), (0,1), (-1,0), (1,0).
- [x] `SafePlacement.firstAcceptable` returns the first passing candidate, or
  empty when none pass.
- [x] A copy's spot passes the body-fits check (`level.noCollision`).
- [x] A grounded corpse's copy requires a support block with a collision
  shape; an airborne corpse's copy does not.
- [x] A copy never lands inside fire, soul fire, lava, magma, campfire, soul
  campfire, powder snow, cactus, sweet berry bush or wither rose unless the
  entity is immune; the support block is checked for every caller, including
  summon and airborne corpses.
- [x] While a safe spot exists, the two copies of one death never pick the same
  spot; when none passes, both fall back to the corpse's position.
- [x] When no spot passes, both copies still spawn at the corpse's position.
- [x] `/infusedmobs summon` keeps an already-safe target exactly, nudges to
  the first passing spot otherwise, and refuses with a message when nothing
  passes.
- [x] The summon success message reports the final position and adds a note
  only when the mob was moved.
- [x] The guides (abilities, commands), smoke checklist and changelog describe
  the new behaviour.
- [x] `gradle :common:test`, `gradle build` and `bash scripts/check-docs.sh`
  are green.

## Non-goals

- No config knob for the radius or hazard set.
- No change to split stats, ability draws, health fraction or XP.
- No change to summon's tier/ability semantics or gating.
- No placement change for natural spawns or Bequest.

## Comments

### 2026-11-26T09:56:52Z - agent

Closed: `SafePlacement` is now shared by Rupture and summon. The candidate
order and first-pass selection are pinned by pure tests (48 positions, exact
direction and ring order); the body-fit, footing and hazard checks need a live
`ServerLevel` and are covered by the smoke checklist. Rupture shares one taken
set between the two copies and falls back to the corpse's position, so it
always spawns two. Summon keeps an already-safe target exactly, nudges
otherwise with a note, and refuses when nothing passes. The abilities and
commands guides, smoke checklist, changelog and the `Split Copy` glossary term
are updated. Verified with `bash ./gradlew :common:test`,
`bash ./gradlew build` and `bash scripts/check-docs.sh`; all four 2.11.2 jars
contain `SafePlacement`. The in-game smoke pass is still a human step and is
not asserted here.
