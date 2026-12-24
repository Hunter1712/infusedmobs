---
number: 30
title: "Pull the Gamerule Gate application protocol behind one seam"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, the Gamerule Gate decision is computed in one pure place but
applied everywhere by hand. Each TriggerType re-composes the check in a
different shape — a boolean dispatch wrapper in HURT, a threaded predicate in
TICK, a captured boolean in the queued DEATH dispatch — and the Ability
effects themselves document that they trust the caller to have gated, so
calling an effect directly bypasses the gate entirely. Ungating is worse:
four separate sites (gamerule turned on, Nametag Mode set, World Blacklist
removal only on a removed outcome, config reload) each repeat the
conditional nametag-refresh step, and history shows this already failed once
in production. The exceptions must be memorised: XP payout is not gated,
specific-tier assignment is pre-gated by prose contract, DEATH cleanup runs
gated or not. The seam leaks ordering and error modes, so every new trigger,
effect, or ungate path is a fresh chance to forget a step.

## Solution

Deepen the Gamerule Gate module so it owns the application protocol, not
just the pure decision: fire-time gating for all three TriggerTypes,
refresh-on-ungate for every ungating trigger, the composition with nametag
presentation ("gated means write nothing, strip nothing"), and the named
exceptions stated in its interface. Triggers and effects become thin; no
caller re-composes the protocol. Player-visible behaviour is unchanged,
including every documented exception.

## User Stories

1. As a maintainer, I want one place to define when Abilities may fire, so that HURT, TICK and DEATH gating cannot drift between shapes.
2. As a maintainer, I want a new TriggerType or effect to inherit the gate by construction, so that forgetting a check becomes impossible rather than merely unlikely.
3. As a maintainer, I want refresh-on-ungate owned by the gate module, so that gamerule-on, Nametag Mode set, blacklist removal and reload all refresh through one path.
4. As a maintainer, I want the blacklist-removal conditional (refresh only when an entry was actually removed) encoded once, so that the four sites stop re-deriving it.
5. As a server owner, I want a gated dimension to stay silent exactly as today — no rolls, no Ability firing, no nametag writes — so that World Blacklist and the gamerule keep their documented meaning.
6. As a player, I want already-powered Infused Mobs to keep their Tier XP while gated, so that the intentional XP exception survives explicitly in the interface.
7. As a player, I want existing mod-written nametags left in place (not stripped) while gated, so that ungating never has to resurrect removed tags.
8. As a maintainer, I want DEATH cleanup to run whether or not the gate is open, with that fact stated in the interface, so that gated deaths cannot leak tracking.
9. As a maintainer, I want specific-tier assignment's pre-gated precondition replaced by an interface-level guarantee, so that summon and Bequest cannot forget the check.
10. As a maintainer, I want the per-trigger pass-through gating shapes deleted, so that one protocol replaces three idioms.
11. As a maintainer, I want the ungate-refresh regression from history pinned by a test at the seam, so that the fix cannot silently regress.
12. As a server owner, I want refusal messages and command behaviour while gated to remain byte-identical, so that operators see no change.
13. As a maintainer, I want calling an Ability effect outside the dispatch seam to be an internal-only act, so that the gate cannot be bypassed by accident in production code.

## Implementation Decisions

- One seam: the deepened Gamerule Gate module's interface is the only place the application protocol lives. The pure decision (dimension blacklist match combined with the per-save gamerule) stays pure and in-process.
- The interface states its error modes as facts callers rely on: gated means no rolls, no Ability firing, no nametag writes or refreshes, and no stripping of existing tags; already-powered mobs keep Tier XP.
- Exceptions are named in the interface, not in caller prose: XP payout is not gated; DEATH tracking cleanup runs even when gated; specific-tier assignment carries its gate guarantee at the seam.
- Ungating is a single refresh pathway in the module; the four current trigger sites call it (or are triggered by it) with their differing conditions encoded once.
- Effects remain internally ungated implementation details; production reachability is only through the gated dispatch. Tests that need ungated effects use the module's own internal seams.
- The nametag gate composition is consumed from this seam by presentation code; presentation does not re-derive the check.
- No behaviour change: refusal messages, blacklist matching (exact and wildcard), and gamerule semantics are identical before and after.

## Testing Decisions

- Good tests assert protocol outcomes at the seam: gated HURT/TICK/DEATH silence, refresh after each of the four ungate triggers, the removal-only refresh condition, XP-while-gated, DEATH-cleanup-while-gated, and assign-before-add style preconditions entering through the seam.
- Prior art: the existing gate tests and the three trigger test suites, rewritten to cross the one seam; the historical ungate-refresh regression gets a named pinning test.
- Replace, don't layer: per-trigger gating tests that asserted wrapper mechanics are deleted in favour of seam-level protocol tests.
- The pure decision function keeps its direct unit tests; they remain valid below the seam but are no longer the only coverage.

## Out of Scope

- Changing gate semantics, blacklist matching, gamerule registration, or any refusal wording.
- The nametag presentation module's internal handshake (separate spec; this spec only fixes which side of the seam computes the gate).
- First Evaluation internals, spawn sequence, config schema, and Ability eligibility doors — separate specs.
- Adding new ungate triggers or new dimensions of gating.

## Further Notes

- Sequencing: land before the nametag-presentation spec, which then consumes this seam instead of re-composing the check.
- This is one of three Strong candidates in the batch; it is the smallest of the three and can land independently of the other two.

## Comments

- 2026-12-24: Implemented. `InfusionGate` now owns the application protocol: `fireIfActive` (HURT both directions + TICK inline pass), `dispatchDeath` incl. the domino queue and cleanup-always (moved out of `MobDeathTrigger`), `assignSpecificTier` gate guarantee (summon + Bequest cross it), and the single ungate pathway `refreshOnUngate` / removal-only `refreshAfterBlacklistRemoval` (gamerule-on, nametag-mode set, blacklist removal, reload call sites rewired). Per-trigger shapes deleted (`MobHurtTrigger.dispatch`, `MobTickTrigger.tickOnce` threaded predicate, captured boolean in death trigger). Exceptions named in the interface javadoc (XP payout ungated; DEATH cleanup always runs). Tests: protocol section in `InfusionGateTest` (gated fire silence, death dispatch ordering/queueing/drain-on-throw ported from the deleted trigger suites, removal-only refresh pin); pure decision tests unchanged. No refusal wording or matching changes. Full `:common:test` green.

- 2026-12-24 (code-review follow-up): Accepted deviations recorded — gate-suspension at effect level remains convention (public `fireForTrigger`/`fireThorns`/`Ability.effect()`), and protocol tests cover the boolean fire core + death dispatch; the four ungate-refresh wirings and XP-while-gated have no seam-level test (refresh needs a live server/mob). Production call sites all cross the gate seam. `MobTierManager.assignSpecificTier` demoted to package-private (gate is the only production door); removal-only refresh javadoc now states the caller-supplied fact honestly.
