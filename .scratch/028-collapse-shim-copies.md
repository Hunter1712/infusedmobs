---
number: 28
title: "Collapse Shim copies behind shared PlatformHooks defaults"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, I fix one behaviour and then repeat the same edit in up to
five Versioned Source Sets, because version-invariant Shim bodies — the
saved-roll DTO and codec block, the effect-token switch skeleton, ignite,
the thorns/explosion one-liners, plain-stamp attachment boilerplate, and
most of the hover mixin — are copied verbatim into every folder. Byte-identical
copies (the modern saved-roll Shim in three versions, two platform Shims in
two versions, the gamerule Shim differing by two lines in one) earn nothing
beyond satisfying five Gradle source sets, and parity is policed by a
reflection-heavy test reaching past the interface plus a large test double
that must be kept in lockstep with every seam change. Git history shows the
tax repeatedly landing: the same fix touching the same Shim family in every
folder. As a maintainer I want each version-invariant body written once, so
that a semantic fix is one edit with the compiler — not a text-parity test —
proving the copies cannot drift.

## Solution

Deepen the existing PlatformHooks seam: shared defaults own every
version-invariant body, and each Shim keeps only the lines that genuinely
diverge per Versioned Source Set. The five production adapters plus the
in-memory test adapter are two-plus adapters at a real seam, so the seam is
already justified; no new seam is introduced and the exact-folder policy
(ADR-0007) and the command-registration seam (ADR-0008) are untouched.
Player-visible behaviour on every supported version is unchanged.

## User Stories

1. As a maintainer, I want version-invariant Shim bodies written once behind shared defaults, so that a semantic fix is a single edit instead of five.
2. As a maintainer, I want each Shim to keep only its genuinely divergent lines, so that reading a folder shows exactly what that version changes.
3. As a maintainer, I want the modern saved-roll copies collapsed to one body, so that lenient per-entry decoding cannot drift between 26.2, 26.3 and 26.4.
4. As a maintainer, I want the effect-token skeleton and ignite shared, so that Ability effects read identically on every version.
5. As a maintainer, I want the 1.21.1 divergences (NBT factory loader, tick-poll gamerule watch, older effect constants, hurt entry point) to remain in its Shim, so that real API incompatibility never leaks into shared code.
6. As a maintainer, I want the 26.4 command divergences to remain in its Shim, so that wrapped suggestions and argument types stay version-local.
7. As a maintainer, I want the hover mixin shared modulo its per-version descriptor lines, so that a client-hover fix lands once and the one divergent copy cannot be silently overwritten by another.
8. As a maintainer, I want parity enforced through the interface where possible, so that tests stop reaching past the seam with reflection.
9. As a maintainer, I want the in-memory test adapter to shrink as defaults absorb bodies, so that seam changes stop forcing lockstep edits in test scaffolding.
10. As a server owner, I want identical infusion behaviour on every supported version, so that this refactor is invisible in gameplay.
11. As a player, I want saved rolls in existing worlds to load identically, so that no Infused Mob is re-judged because of a refactor.
12. As a maintainer, I want the shared bodies to compile against only APIs common to every version, so that shared code never breaks the Reference Shim compilation constraint.
13. As a maintainer, I want remaining identical-copy equality guards to cover only what must stay identical, so that the drift test shrinks with the copies.
14. As a maintainer, I want the deletion test applied per body before collapsing, so that bodies earning their keep per version are left alone.

## Implementation Decisions

- One seam: the existing PlatformHooks seam is the only seam tested across. No new seam is introduced; five production adapters and one in-memory test adapter already justify it.
- Shared defaults own version-invariant bodies: the saved-roll DTO/codec block, the effect-token switch skeleton, ignite, the thorns and explosion one-liners, plain-stamp attachment boilerplate, and the hover-mixin body modulo descriptor lines.
- Each Shim retains only divergent lines: the 1.21.1 factory-based loader and tick-poll callback and older effect constants and hurt entry point; the 26.4 command argument/suggestion types; the 1.21.x-versus-modern saved-data type registration.
- Shared bodies may only use APIs present on every Versioned Source Set, or reach version-divergent APIs through existing seam operations. Shared code compiles against the Reference Shim, so anything a version lacks stays behind the seam in that version's adapter.
- The parity guard keeps equality checks only for copies that must remain identical (including the hover mixin compared modulo its descriptor lines); reflection-based checks are deleted where an interface-level test replaces them.
- The in-memory test adapter implements only what the seam still requires of adapters; bodies absorbed by defaults are deleted from it.
- Behaviour preservation is total: First Evaluation permanence, per-entry lenient saved-roll decoding, Ability effects, Gamerule Gate wiring, and Nametag Mode rendering are unchanged on every version.
- ADR-0007 (exact folders, no ranges) and ADR-0008 (command registration behind the seam) are respected, not reopened. Adding or retiring a version still adds or deletes a folder and its smoke test.

## Testing Decisions

- Good tests cross the seam and assert observable outcomes: saved-roll round-trips, plain-stamp behaviour, effect tokens, and command suggestion behaviour through the shared bodies, not mirror-image assertions per copy.
- Replace, don't layer: interface-level tests replace the reflection-based parity checks they supersede; only genuine identical-copy guards remain as file-equality checks.
- Prior art: the existing shim-parity and manifest-claim tests (kept, shrunk), the saved-roll store tests, and the in-memory platform adapter used across the common suite.
- Verification: the full common test suite plus a build of every Versioned Source Set, since shared bodies must compile and link in each folder's own compilation.

## Out of Scope

- Changing the supported version set, folder layout, release process, or smoke-test checklist.
- Collapsing genuinely divergent mechanisms (1.21.1 loader/poller, 26.4 command types) into shared code.
- Any gameplay, config-format, or saved-data format change.
- The other architecture candidates (First Evaluation test surface, Gamerule Gate protocol, spawn sequence, config schema, Ability eligibility, nametag handshake) — each is its own spec.

## Further Notes

- Precedent: a previous deepening already moved shared bodies into interface defaults on this seam; this spec extends that proven pattern rather than inventing a new one.
- Risk: text-identical copies may encode intentional compile-unit separation; the per-body deletion test in the stories is the guardrail.
- This is the recommended first candidate of the seven-spec architecture batch: highest leverage, lowest risk, and every later spec touches fewer files once it lands.

## Comments

- 2026-12-22 (agent): Implemented and verified (`gradle build` all five
  Versioned Source Sets + `:common:test` + `scripts/check-docs.sh` green).
  Saved-roll DTO/codecs moved to `RolledCodecs` in common (26.x lenient,
  1.21.11 strict preserved; per-version TYPE registration stays).
  PlatformHooks defaults now own the effect-token skeleton (via new
  `effectHolder` primitive), ignite, thorns/explosion (via new `hurtEntity`
  primitive), and plain-stamp boilerplate (via `plainStampType()`).
  Hover body extracted once to `common/src/client/.../HoverNameTagLogic`
  wired into each version's client source set; per-version mixins keep only
  descriptor lines, still guarded modulo descriptors by
  `ManifestVersionClaimTest`. Reflection parity checks in
  `VersionShimParityTest` replaced by direct seam tests
  (`TriggerRegistrationTest`, `MobTierTest.parse`, new `FuzzyMatcherTest`);
  the common-mixin metadata check stays (no behavioural seam replaces it).

- 2026-12-22 (agent, post-review correction): Two-axis review findings
  addressed in a follow-up commit — FakePlatform's new-primitive stubs now
  fail fast instead of returning null/no-op, and the glossary's Versioned
  Source Set entry names `common/src/client/java`. Accepted as-is: the
  effect-id switch mapping stays per version (only the token wrapping is
  shared; constant names diverge and common compiles against every
  version), the recording overrides in FakePlatform stay (the new defaults
  need live entities and remain compile-checked per version, as before),
  and `mixinWiringStaysIntact` keeps its metadata reflection (no
  behavioural seam replaces it). The trigger-registration coverage cited
  above pre-dates this commit (`TriggerRegistrationTest` TICK/DEATH, the
  parity suite's own HURT blocked test); this commit reused it rather
  than adding it.
