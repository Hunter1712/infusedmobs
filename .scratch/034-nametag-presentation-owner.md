---
number: 34
title: "End the nametag presentation handshake"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

As a maintainer, presenting a nametag has no owner. The manager composes
gate-check, ability resolution, text and mode at registration; the
presentation module repeats the same composition at refresh and calls back
into the manager for its tracked snapshot and mob lookup — a circular
handshake across the seam in both directions. Ten package-private helpers
form the real test surface behind two public methods, and the tests pin
those helpers individually while the actual behaviour — who writes, when
gated, who forgets — is spread across both modules. The generated-tag
bookkeeping has an externally managed lifecycle: removal must remember to
forget, server stop must remember to clear records, or stale-tag decisions
are made against dead mobs. Two unrelated concerns also share the file:
server-side tag writing and the client hover ray test used by all five
client adapters.

## Solution

One deep presentation module owns the whole story: composition of gate,
abilities, text and mode; writing and clearing tags; and the generated-tag
bookkeeping lifecycle, triggered from inside rather than remembered by
callers. The client hover pick keeps its five adapters behind its own small
internal seam. The Gamerule Gate seam (companion spec) supplies the gate
fact; presentation stops re-deriving it and stops calling back into the
manager. Nametag Mode behaviour — off, on, hover, player names never
replaced — is unchanged.

## User Stories

1. As a maintainer, I want one module to own "present this Infused Mob's nametag", so that registration and refresh stop composing the same story twice.
2. As a maintainer, I want the circular call-backs between manager and presentation deleted, so that dependencies point one way across the seam.
3. As a maintainer, I want generated-tag bookkeeping forgotten on removal and cleared on stop from inside the module, so that no caller can leak stale-tag state by forgetting a step.
4. As a maintainer, I want one-line pass-through helpers deleted, so that the test surface is the interface again rather than ten extracted fragments.
5. As a player, I want Nametag Mode off to write no tag, on to write an always-visible tag, and hover to show only under the crosshair in vanilla style, exactly as today.
6. As a player, I want my own given names never replaced by tier tags, in every mode.
7. As a player, I want gated dimensions to write no tags and strip none, per the gate interface, so that ungating behaviour is unchanged.
8. As a player, I want Split Copies to keep their parent-Tier nametag colour after the refactor.
9. As a maintainer, I want the client hover pick to keep working through its five adapters unchanged, so that hover rendering is untouched by server-side restructuring.
10. As a maintainer, I want refresh callers to ask the presentation module to refresh, so that the four ungate sites stop knowing presentation internals.
11. As a maintainer, I want stale-record bugs to become unrepresentable, so that should-overwrite decisions never consult dead mobs again.
12. As a server owner, I want tags on already-powered mobs and their Tier XP behaviour while gated unchanged, so that this refactor is invisible in worlds.

## Implementation Decisions

- One external seam: the presentation module's interface (present, clear/forget lifecycle owned internally, refresh). The hover pick is an internal seam with five client adapters — two-plus adapters justify it — and is not part of the server-side public surface.
- Composition order is owned inside: gate fact in, ability resolution, text generation, mode application, write or clear decision. Manager registration composes none of it.
- Bookkeeping lifecycle is internal: the module learns of removal and server stop through its own wiring at the seam, not through caller-passed callbacks; no module calls back for snapshots.
- Gate facts arrive through the Gamerule Gate seam (companion spec); presentation never re-derives blacklist or gamerule state.
- Pass-through one-line helpers are deleted; remaining pure policy (should-present, should-overwrite, action choice) is internal implementation tested through the seam where reachable.
- Player-name protection, mode semantics, ray range and solid-block stopping are preserved exactly; no rendering change on any client version.
- This spec is Speculative in the batch ranking: friction is real but bounded, and it should land after the gate spec stabilises the fact it consumes.

## Testing Decisions

- Good tests assert presentation outcomes at the seam: each Nametag Mode writes/clears/hides correctly, player names survive, gated presentation writes nothing and strips nothing, Split Copy colour inheritance, and no stale decisions after removal or stop.
- Prior art: the existing presentation test suite, rewritten from helper pins to seam outcomes; helper tests whose behaviour the seam now covers are deleted.
- The hover pick keeps adapter-level coverage per client version through its internal seam; server refactor must not change its results.
- Bookkeeping tests drive removal/stop through the seam's own triggers rather than calling forget helpers directly.

## Out of Scope

- Changing Nametag Mode semantics, tag text format, colours, ray range, or vanilla nameplate styling.
- The Gamerule Gate protocol itself (companion spec supplies the seam this one consumes).
- First Evaluation, spawn, config, and eligibility internals beyond the registration call this module absorbs.
- Client mixin descriptor changes per version.

## Further Notes

- Sequencing: last in the batch; depends on the gate-seam spec for clean consumption, independent of the others.
- Bounded scope is deliberate: if the handshake proves load-bearing during implementation, the fallback is deleting only the pass-through helpers and the callback wiring, which still leaves the module owing one owner — record that outcome on the issue rather than silently widening scope.

## Comments

- 2026-12-24: Implemented. `NametagPresentation` is the single owner: `present(mob, rolled)` composes gate fact (from the spec-030 `InfusionGate` seam — never re-derived), ability resolution, text and mode; the manager's `register` composes none of it, and `track` lost its now-dead config parameter. Circular call-backs ended: the tracked snapshot and mob lookup are bound once at mod init via `NametagPresentation.bind(...)`, and `refresh(server)` reads through that binding (signature drops the mode argument — current mode read internally). Bookkeeping lifecycle is presentation-owned: `forgetIfLiveRemoved(uuid, liveCleared)` (called with the removal plan fact from `FirstEvaluation.remove`) and `onServerStop()` replace caller-remembered `forget`/`clearRecords`. One-line helpers deleted (`entityTypeName`, `abilityNames`, `shouldClear`, `shouldPresent` — gate+kind checks inlined in `present`); `text`/`shouldOverwrite`/`actionFor` remain internal policy pins, and the client hover pick is untouched. Tests trimmed to surviving internal policy (text, overwrite, mode matrix, hover pick); deleted pins covered composition now owned by `present`. Mode semantics, tag text, colours and player-name protection unchanged. Full `:common:test` green.

- 2026-12-24 (code-review follow-up): Accepted deviations recorded — lifecycle remains caller-invoked (`forgetIfLiveRemoved` from `FirstEvaluation.remove`, `onServerStop` from `clearLiveState`) rather than self-wired via server events, and `pickHovered` stays public on the server class (its only callers are the five client adapters via `HoverNameTagLogic`); extracting it to a client-side type is a follow-up. `bind` now fails fast if refresh precedes wiring.
