---
number: 31
title: "Deepen the spawn sequence module"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, spawning an Infused Mob or a Rupture Split Copy is a
six-lambda ordering protocol whose body is ten lines: place, finalise,
assign, add, and clean up on failed add must happen in exactly that order,
and the order is load-bearing only in prose comments. Both production
callers hand-wire identical steps differing only in placer and assigner, so
the interface is nearly as complex as the implementation — a shallow module.
Safe Placement adds a side-effect invariant callers must memorise: the probe
physically moves the entity per candidate, on success the entity already
stands at the returned spot, on failure it is left at the last probe — and
the summon caller indeed discards the returned position and re-reads the
entity's, while the Rupture placer always reports success, making one
failure outcome dead code for Split Copies. Tests pin the pure candidate
arithmetic while the live collision path stays unexercised, and a
test-injection overload sits in production code so one effect can be faked.

## Solution

Deepen one spawn module behind a small interface: callers supply what varies
(placement policy, assignment, spawn reason) and the module owns the fixed
protocol — spawn, place, finalise before add, assign before add, add, and
any partial-spawn cleanup — returning a stated outcome. Placement becomes a
result (a chosen position or a stated failure), not an entity side effect.
Both callers are real adapters, so the seam earns its keep. Player-visible
behaviour, including every spawn outcome message, is unchanged.

## User Stories

1. As a maintainer, I want the spawn protocol written once, so that summon and Rupture cannot hand-wire it in diverging orders.
2. As a maintainer, I want callers to supply only what varies, so that the interface stops being six lambdas wide.
3. As a maintainer, I want finalise-before-add and assign-before-add enforced inside the module, so that a fresh nature roll or an early-digging warden cannot reappear through caller error.
4. As a maintainer, I want a failed add to clean up the partial spawn in one place, so that orphaned entities cannot leak from either caller.
5. As a maintainer, I want placement to return a position as a result, so that no caller depends on the entity having been physically probed to the spot.
6. As a maintainer, I want placement failure to leave the entity at a stated position, so that the last-probe folklore disappears from the interface.
7. As a maintainer, I want the three placement entry shapes collapsed to one interface with the origin policy named explicitly, so that summon-here, split-nearby and fallback behaviours are facts, not signature archaeology.
8. As a player, I want summons and Split Copies to appear in the same safe spots with the same fallback behaviour, so that Rupture packs look unchanged.
9. As a server owner, I want spawn failure outcomes and command replies identical, so that operators see no change.
10. As a maintainer, I want the dead placement-failure outcome for Split Copies resolved — either real for both callers or removed from the interface — so that no caller carries a fake success.
11. As a maintainer, I want the test-injection overload in the Rupture effect deleted, so that production code carries no test-shaped surface.
12. As a maintainer, I want sequence tests to drive the protocol through the seam with stand-in adapters, so that ordering is pinned where production runs it.
13. As a player, I want Split Copies to keep parent Tier, full health, parent nametag colour and exactly one Ability, so that the Ability contract is untouched by this refactor.

## Implementation Decisions

- One seam: the deepened spawn module's interface. Summon and Rupture are its two production adapters; stand-in adapters serve tests. Safe Placement becomes implementation behind (or beside) that seam, not a second public protocol.
- The module owns the fixed order: spawn with reason, placement, finalise-spawn before add, assignment before add, add to world, cleanup of the partial spawn on any failed step. The order is code, not comments.
- Placement's interface returns the chosen position or a named failure, and states where the entity stands in each case. Probing may move the entity internally, but no caller outcome depends on probe side effects.
- The outcome type keeps its current distinctions (placed, failed placement, failed add, and equivalents) with identical caller-visible handling, except that any outcome unreachable for a caller is removed from the interface rather than faked.
- Internal seams (candidate generation, acceptance test, hazard classification) stay private to the implementation; their unit tests survive only where they pin behaviour the seam cannot reach, and are otherwise replaced by seam tests.
- The generic-over-entity-type test seam is internalised: production interface is mob-specific; fakes enter through adapters, not type parameters.
- Behaviour preservation is total: spawn reasons, finalisation (including the warden-dig fix), assignment timing, and fallback-to-origin behaviour are unchanged.

## Testing Decisions

- Good tests assert protocol outcomes at the seam: step order on success, cleanup on failed add, placement failure leaving stated positions, assign-before-add preventing a fresh roll, and identical outcomes for summon and Split Copy paths.
- Prior art: the existing placement tests (candidate arithmetic, hazard waiver matrix, ring search) and the manager sequence tests with fakes; pure-arithmetic pins that the seam now covers are deleted, unreachable-by-seam pins that remain are kept and justified.
- Replace, don't layer: tests drive the production interface with stand-in adapters instead of generic-type fake entities.
- Live-collision placement (block checks against a real level) remains covered by smoke testing per the Support Policy; the spec does not pretend unit tests reach it.

## Out of Scope

- Changing placement search radius, hazard rules, fallback policy, or spawn reasons.
- Changing Rupture, summon, or Bequest rules, messages, or outcomes.
- First Evaluation internals beyond the assignment step this module sequences.
- Client rendering or network behaviour.

## Further Notes

- Sequencing: independent within the batch; touches the same manager area as the First Evaluation spec, so land one before starting the other to keep diffs reviewable.
- A previous deepening landed this shape; this spec is the residual friction only, not a reversal of that decision.

## Comments

- 2026-12-24: Implemented. New `SpawnSequence` module owns the fixed protocol (spawn, place, finalise-before-add, assign-before-add, add, cleanup on failed add) behind a mob-specific interface — callers supply only type, spawn reason, placer and assigner; the six-lambda hand-wiring in summon and Rupture is deleted, as is `MobTierManager.attemptSpawn`. `SafePlacement` collapses to one result-returning `place(...)` with named `OriginPolicy` (`HERE_OR_NEARBY` summon, `NEARBY_OR_ORIGIN` split): success stands at the returned spot, failure restores the origin (stated), and the split policy guarantees placement so `PLACE_FAILED` is unreachable there by construction. Summon reads the placed position from the outcome instead of discarding it and re-reading the entity. `candidates`/`firstAcceptable` demoted to package-private internal seams (their arithmetic pins survive, unreachable without a live level). Test-injection overload in `SplitEffect` was already made private in spec 033.ordering tests now drive the internal generic core with stand-in adapters (`SpawnSequenceTest`); live-collision placement remains smoke-covered. Full `:common:test` green.

- 2026-12-24 (code-review follow-up): Fixed — throwing finaliser/assigner now cleans the partial spawn and rethrows (`SpawnSequence.runGeneric`), pinned by `SpawnSequenceTest.cleansUpWhenAssignerThrows`; unread `PlacementResult.Failed(position)` payload removed. Accepted deviation: the generic core remains the test drive-point (production interface needs a live level), as the spec's internal-seam clause allows.
