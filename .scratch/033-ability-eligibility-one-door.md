---
number: 33
title: "One door to Ability eligibility"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, the Ability pool presents two interfaces in one class: a
static facade every production caller uses, and a public instance core that
only tests touch, because production reaches the instance solely through a
private shared one. Grant eligibility — the one rule deciding which Abilities
a recipient may draw — is reachable through five overlapping doors (count,
predicate, draw, split-copy draw, and instance-level variants) with subtly
different contracts, so callers pick different doors for the same question.
Worse, one caller checks eligibility with a count and then redraws through a
different door: a config swap between the two calls invalidates the check,
which is precisely the interface-as-type failure that an earlier roll-store
seam died of. Seeded and overloaded draw entry points sit in the production
interface although no production caller needs them, and the pool reads global
config at fire time in six places while a second static registry reaches
back into it.

## Solution

Deepen the pool behind one eligibility interface: check-and-draw becomes a
single operation evaluated once against one config snapshot, and that is the
only door production callers use. The static facade remains as delegation for
existing call sites but stops presenting a second public instance type;
seeded draws and instance internals move behind internal seams used by the
module's own tests. Every eligibility outcome — recipient matrix, pool
starvation, Split Copy rules, Bequest exclusions — is unchanged.

## User Stories

1. As a maintainer, I want one eligibility door for production callers, so that the grant rule has exactly one contract to learn.
2. As a maintainer, I want check-and-draw as a single operation, so that a config swap cannot invalidate a snapshot eligibility check before the draw.
3. As a maintainer, I want the Split Copy path to draw through the same door, so that its one-Ability, non-Bequest, never-splits-again rules are evaluated in the same call that grants.
4. As a maintainer, I want tier pool-starvation decisions fed by the same door, so that a Tier whose Ability count exceeds the eligible pool is excluded by the same evaluation that would grant.
5. As a maintainer, I want the public instance core demoted to internal implementation, so that tests stop treating a second interface as production surface.
6. As a maintainer, I want seeded randomness kept as an internal seam, so that deterministic draw tests survive without seeded entry points in the production interface.
7. As a player, I want every Infused Mob to receive exactly its Tier's Ability count from the same eligible pool as today, so that gameplay odds are unchanged.
8. As a player, I want Split Copies to keep exactly one Ability and never split again, and Bequest heirs to keep their exclusions, so that DEATH contracts are untouched.
9. As a server owner, I want disabled and blacklisted Abilities excluded from draws exactly as today, in every dimension and tier.
10. As a maintainer, I want fire-time config reads for effect parameters to keep working through the same registrations, so that Ability behaviour (damage, seconds, radius) is unchanged.
11. As a maintainer, I want the recipient exclusion matrix declared at registration to remain the single source of eligibility differences, so that doors were the problem, not the matrix.
12. As a maintainer, I want deleting any remaining pass-through overload to break only tests that should move to the seam, so that the interface shrinks to what earns its keep.
13. As a maintainer, I want future eligibility questions answered by extending the one door's contract, so that a sixth door never appears.

## Implementation Decisions

- One seam: the pool's eligibility interface, presenting draw-with-eligibility (and its count form where a caller genuinely only counts) as the single production contract. The recipient matrix stays declared at registration inside the implementation.
- Check-and-draw evaluates eligibility once against one config reading and returns either the drawn Abilities or an empty result; callers never pair a count check with a separate draw across a possible config swap.
- The static facade remains the production entry for existing call sites (by-id lookup, all-ids, fire-for-trigger) but delegates eligibility to the one door; the instance type is no longer public production surface.
- Seeded draw variants and instance-level conveniences become internal seams: private to the implementation, exercised by the module's own tests through the same seam production uses.
- Fire paths (trigger firing, thorns) keep their current recipient and config behaviour; this spec changes eligibility reachability, not effect execution.
- Tier-count and Split Copy count guarantees are preserved as interface invariants, stated where callers rely on them.
- No behaviour change: pools, odds, seeded-draw distributions, exclusions, and messages are identical before and after.

## Testing Decisions

- Good tests assert eligibility outcomes through the one door: recipient-matrix exclusions per Ability, disabled/blacklisted exclusion, pool-starved tier exclusion, Split Copy single non-Bequest grant, Bequest conversion exclusions, and count guarantees per Tier.
- Prior art: the registry, seeded-draw, grant-eligibility, disabled-draw and Bequest-draw suites; tests pinning instance-core mechanics are rewritten to the seam or deleted where the seam covers them.
- Replace, don't layer: a test that needs a specific draw uses the internal seeded seam inside the module's own tests, never a public seeded overload.
- The check-then-draw race gets a named test: eligibility and draw in one call cannot observe two config versions.

## Out of Scope

- Changing any Ability's recipient rules, effects, parameters, or registration order.
- Changing tier odds, pool-starvation policy, or Split Copy/Bequest contracts.
- The config schema declaration (separate spec) and global-config reading discipline beyond what the one snapshot requires.
- Trigger dispatch and DEATH ordering.

## Further Notes

- Precedent: ADR-0005's removed roll-store seam is the cautionary tale this spec applies — an interface no caller used as a type is deleted, not decorated. No ADR is contradicted.
- Sequencing: independent within the batch; touches the registry the config spec's status switch reads, so coordinate ordering with that spec.

## Comments

- 2026-12-24: Implemented. One eligibility door for production: `AbilityRegistry.draw(recipient, count, config)` (plus its count form `eligibleCount` where a caller genuinely only counts). Instance core (`add`/`clear`/`random*`/`eligibility`/`byIds`/…) and the seeded draw overload demoted to package-private internal seams for this module's own tests; `grantable`/`eligibleFor` likewise internal. `getSplitCopyAbilities` pass-through deleted — split copies draw `SPLIT_COPY` through the same door. Bequest filters migrated ids via new `filterEligible` snapshot instead of holding a live predicate. Rupture captures one config snapshot for its eligibility check and every copy draw (`applySplitCopyTier(copy, tier, config)`); natural-roll count and draw already shared the captured snapshot in `assignTier`. Named snapshot test added (`checkAndDrawObserveTheOneConfigSnapshotPassed`). No pool/odds/exclusion changes. Full `:common:test` green.
