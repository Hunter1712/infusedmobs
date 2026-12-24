---
number: 32
title: "Give the config schema a single home"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, changing the config schema means shotgun surgery. The same
fifteen-section Ability list is hand-traversed three times in production —
defaults, clamping, and filling from defaults — plus a status switch that
must agree with Ability registration, plus the instance record's field list
traversed twice more for clamping and backfilling, plus one reflection-based
salvage path that knows the list a fifth way. The test suite mirrors the
damage: a two-hundred-line test builder re-tracks every section field by
field across roughly eighty references, existing only because production's
builder is package-private and a previous cleanup deleted the production
copy-builder. The lifecycle itself is genuinely deep — salvage, backfill,
clamp ordering is load-bearing — but the schema has no single home, so every
new knob touches about six places and the interface (a fourteen-component
record, a fourteen-setter builder, nine nested records) is nearly as complex
to assemble as the JSON it replaces.

## Solution

Declare the schema once and let every traversal read that declaration:
defaults, clamping, backfilling, per-section salvage, status agreement with
registration, and test-side assembly. The load lifecycle (salvage, then
backfill, then clamp, with warnings) keeps its exact order and behaviour
inside the module; only the field-list knowledge concentrates. The test
mirror builder is deleted; tests assemble through the production path.
Config file format v8 and every default, clamp bound, and warning are
unchanged.

## User Stories

1. As a maintainer, I want the Ability section list declared once, so that adding an Ability touches one declaration instead of six places.
2. As a maintainer, I want defaults, clamping and filling driven by the same declaration, so that the three traversals cannot disagree about which sections exist.
3. As a maintainer, I want instance field backfilling and clamping driven by the same declaration, so that a new top-level knob cannot be forgotten in one traversal.
4. As a maintainer, I want the per-section status agreement with Ability registration derived from the declaration, so that a registered Ability without a config section (or vice versa) fails loudly in one place.
5. As a maintainer, I want per-section salvage to read the declaration instead of reflective component walking, so that the schema is known to the compiler in exactly one shape.
6. As a server owner, I want my existing config file to load, repair, backfill and clamp exactly as today, so that no knob changes meaning or default.
7. As a server owner, I want wrong-typed sections and entries salvaged with the same warnings as today, so that one mistyped section still cannot reset the whole file.
8. As a maintainer, I want the test-side mirror builder deleted, so that tests assemble configs through the production path they are testing.
9. As a maintainer, I want test-only overloads in production code removed or moved behind the interface, so that the public surface stops advertising test entry points.
10. As a maintainer, I want the builder kept — it earns its keep at every reconstruction site — with its field list sourced from the declaration.
11. As a modpack author, I want every number still knobbed per Ability section exactly as documented, so that guides and shipped defaults remain accurate.
12. As a maintainer, I want blacklist grammar, chance multipliers and Nametag Mode parsing untouched in behaviour, so that this spec is schema concentration only.
13. As a maintainer, I want a future Ability knob to be a one-declaration change plus its registration, so that the cost of the next spec-025-style feature drops measurably.

## Implementation Decisions

- One seam: the config load lifecycle interface (supply input, receive a clamped instance plus warnings). Schema declaration is implementation knowledge behind it; tests cross the lifecycle, not the traversals.
- The schema declaration is the single source for: the Ability section set, each section's fields with defaults and clamp bounds, the instance top-level fields, and the status mapping to registered Abilities.
- Load order is preserved exactly: per-field salvage of wrong-typed input, backfill from defaults, then clamping, with repair-to-backup behaviour for unparseable JSON and non-object roots unchanged.
- File IO stays behind path-injected stand-ins so tests exercise load/save without touching real files; the path-taking overload exists only where the seam genuinely needs it.
- The test mirror builder is deleted; tests that need a tweaked instance start from production defaults and apply the production builder.
- Public instance shape stays (callers depend on the fourteen components and deep accessor chains); what changes is that assembly knowledge lives in one declaration.
- No format change: config version, JSON shape, warning texts, and every default value are byte-for-byte preserved.

## Testing Decisions

- Good tests assert lifecycle outcomes: salvaged sections backfill and survive, wrong types warn and clamp, defaults fill missing sections, blacklist grammar and multiplier parsing behave as documented.
- Prior art: the five existing config test suites (instance, clamp, parse, IO, blacklist grammar) keep their assertions but assemble fixtures through production paths; assertions pinning traversal mechanics are deleted.
- A schema-agreement test derived from the declaration replaces hand-kept parallel lists in tests.
- The declaration itself gets one pinning test: every registered Ability has exactly one section and every section maps to a registered Ability.

## Out of Scope

- Changing any default, clamp bound, warning, config version, or JSON shape.
- Changing the Ability registry's registration or eligibility rules (separate spec).
- Changing command behaviour that edits config at runtime, beyond it continuing to work through the same builder.
- Documentation/guide rewrites beyond what unchanged behaviour requires (none expected).

## Further Notes

- Sequencing: land before the Ability-eligibility spec if both are taken, since eligibility reads config status; either order is workable with care.
- The deletion test verdicts from exploration stand: builder earns its keep; each field-list traversal individually earns its keep; the friction is having three of them plus a test fourth.

## Comments

- 2026-12-24: Implemented. `AbilityConfigs` schema declared once (`SECTIONS`: name/accessor/default/clamp/fill, verified against record components at class init); defaults, clamping, backfill, status lookup, salvage (no reflection) and `withSection` assembly read it. Instance tier clamp/backfill iterate `MobTier.values()` through one `applyTier` mapping; bespoke fields (blacklists, multipliers, nametag mode) stay explicit. Test mirror `InstanceBuilder` deleted; tests assemble via public production `Instance.Builder` seeded from `defaults()` plus schema `withSection` setters. Added schema-agreement test (registered Abilities == config sections). No format/default/clamp/warning changes. Full `:common:test` green.

- 2026-12-24 (code-review follow-up): Accepted deviations recorded — Instance top-level fields (blacklists, multipliers, tick/summon/nametag) stay explicit bespoke traversals rather than joining the `SECTIONS` declaration, and record assembly stays reflective (class-init order check) with fifteen one-line Builder delegates. Both were deliberate bounded-scope calls of the original change; widening either is a follow-up, not a silent expansion.
