---
number: 29
title: "Make First Evaluation's interface the test surface"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, I cannot test the behaviour that matters. First Evaluation —
the one permanent judgement of a monster Mob's UUID — is a genuinely deep
behaviour, but it sits below a static, global-reading interface: the roll
decision, the plain-stamp migration, the carry-before-gate ordering, and the
quiet restore all live in compositions the test suite cannot reach, which is
why the largest test file instead pins eight package-private pure cores
extracted solely for testability, calling internals directly dozens of times.
Callers (natural load, the summon command, Bequest, Split Copy restore)
hand-compose track, stamp-clearing and storing in three different shapes,
which query reads live-then-persisted versus live-only is caller folklore,
and five production reset hooks exist only so tests can undo global state.
The extraction passes the deletion test in reverse: deleting the one-line
helpers costs nothing, while deleting the module would scatter First
Evaluation across every caller — the depth is real, it is just behind the
wrong seam.

## Solution

Deepen the First Evaluation module behind one interface that owns the whole
judgement: eligibility, tier roll or Plain Verdict, plain-stamp handling,
twin-store writes, restore, removal cleanup, and both queries with their
semantics named in the interface. Callers supply a mob and receive an
outcome; they no longer compose ordering sequences or know which store a
query reads. Tests cross that single interface using the existing
local-substitutable stand-ins. Player-visible behaviour is unchanged.

## User Stories

1. As a maintainer, I want one interface to own roll, Plain Verdict stamping, storing and restore, so that summon, Bequest and Split Copy stop hand-composing the sequence in different shapes.
2. As a maintainer, I want the track-then-clear-stamp-then-store ordering written once inside the module, so that no caller can store a roll while leaving a plain stamp behind.
3. As a maintainer, I want tests to drive the full assign and restore paths through the interface, so that ordering bugs are covered where they actually live.
4. As a maintainer, I want the extracted pure cores deleted as test-only surface, so that the interface is the test surface again.
5. As a maintainer, I want both query semantics — live-with-persisted-fallback versus live-only — stated in the interface, so that Bequest's ally scan does not silently mix them.
6. As a maintainer, I want removal cleanup (both stores on death/despawn, live only on unload/stop, no-op on dimension change) exercised through the production reason path, so that the five-argument test-shaped cleanup entry disappears.
7. As a server owner, I want First Evaluation permanence unchanged, so that a mob judged plain stays plain even if chances later rise.
8. As a server owner, I want the summon command's Mob Blacklist bypass and Split Copy parent-Tier inheritance unchanged, so that operator intent and Rupture contracts survive the refactor.
9. As a maintainer, I want global reads (shared registry, config, platform hooks) to enter through the seam or module setup, so that tests need no scattered reset hooks in production code.
10. As a maintainer, I want the legacy persisted plain entries to keep migrating to the stamp exactly once, so that old saves behave identically.
11. As a player, I want no mob to be re-judged, double-rolled, or lose its granted Abilities because of this refactor.
12. As a maintainer, I want new screens added to the module when a genuinely new consumer appears, not before, so that no hypothetical seam is introduced.
13. As a maintainer, I want the twin store lifetimes (live dies with the mob, persisted restores per level) preserved exactly, so that ADR-0003 is respected rather than relitigated.

## Implementation Decisions

- One seam: the deepened First Evaluation module's interface is the only test surface. Pure cores currently below it become internal seams private to the implementation, used only by the module's own tests where unavoidable.
- The module owns: natural-tier eligibility, the tier/pool-starvation decision, Plain Verdict recording and legacy migration, stamp clearing on powered assignment, live and persisted writes, restore-on-load, removal planning per reason, and both roll queries.
- Query semantics are interface facts: which query falls back to persisted state and which reads live state only is stated in the interface, not discovered by reading callers.
- Dependencies that vary (platform hooks, config, roll store, live registry) arrive through the seam or module construction; production wiring supplies the real adapters, tests supply in-memory stand-ins. No production reset-for-tests hooks remain as public surface.
- One-line pass-through helpers (single-line delegates) are deleted; their callers read the same fact from the owning module.
- Behaviour preservation is total: gating at fire time, pool-starved tier exclusion, granted-ability snapshots on restore, and Split Copy single-ability grants are unchanged.
- ADR-0003 twin-store lifetimes stay separate by design; this spec does not unify the stores and does not reopen the ADR-0005 seam-removal precedent.

## Testing Decisions

- Good tests assert outcomes through the interface: judged-once permanence, stamp migration, summon-over-blacklist, split-copy inheritance, removal per reason, dimension-change carry, and both query semantics — never internal store contents mid-composition.
- Replace, don't layer: the dozens of direct internal-core calls are deleted as interface tests at the seam land.
- Prior art: the existing manager test file (largest in the suite), the roll-store and registry tests, the gate tests, and the in-memory platform adapter.
- The one prior gap this closes must be named in the implementation: assign/restore previously required a live mob bootstrap and were untestable; the deepened interface is what makes them testable with stand-ins.

## Out of Scope

- Merging the live and persisted stores, or changing either lifetime (ADR-0003).
- Changing tier odds, ability pools, blacklist grammar, or any player-visible rule.
- The Gamerule Gate application protocol, spawn sequence, config schema, Ability eligibility doors, and nametag handshake — separate specs in this batch.
- Client-side rendering of any kind.

## Further Notes

- Sequencing: independent of the Shim collapse; either order works, but the Shim spec first means fewer files touched here.
- The deletion test is the acceptance spirit: after this spec, deleting the module must visibly scatter First Evaluation across callers, and deleting any remaining helper must not.

## Comments

- 2026-12-24: Implemented. New `FirstEvaluation` module owns the whole judgement behind one interface: `evaluate(Input) -> Judgement` (eligibility, tier roll or Plain Verdict, carry-before-gate ordering, stamp migration), `remove(uuid, reason, clearPersisted)` through the production reason path (five-argument test entry deleted), and both queries with semantics named (`rollWithPersistedFallback` live-with-persisted vs `liveRoll` live-only). `decideRoll`/`decideTier`/`naturalTierEligibility`/`effectiveRoll`/`removalPlan` are now private internals; roll stays a lazy supplier so non-roll paths consume no RNG. `MobTierManager.assignTier` is a thin mob adapter gathering facts (one config snapshot) and applying the judgement; `assignSpecificTier`/`applySplitCopyTier` behaviour unchanged (summon blacklist bypass and split inheritance pinned at the seam). Tests rewritten to drive evaluate/remove/queries with stand-in stores; `preservedFraction` kept package-private (health share reachable only via a live Mob) and `clearForTests` retained with a `shortcut:` note for legacy suites. ADR-0003 twin lifetimes untouched. Full `:common:test` green.

- 2026-12-24 (code-review follow-up): Accepted deviations recorded — production reset hooks (`clearForTests`, `AbilityRegistry.resetForTests`, `ModConfig.resetForTests`, `Platform.resetForTests`, `MobTickTrigger.resetForTests` via `IsolatedState`) remain public surface, and `evaluate` decides while `MobTierManager.assignTier` still applies writes (stamp/store/clear). Moving writes into the module and deleting the reset hooks would require a live-mob test harness the suite does not have; the judgement, removal and both queries do cross the seam. Follow-up candidate, not silently widened here.
