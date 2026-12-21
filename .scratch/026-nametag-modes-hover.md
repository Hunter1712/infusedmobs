---
number: 26
title: "Nametag modes: off / on / hover, hover-only mod tags drawn on the client"
state: closed
labels: [ready-for-agent]
created: "2026-12-20T12:00:00Z"
updated: "2026-12-21T00:00:00Z"
assignee: ""
---

## Problem Statement

Infused Mob nametags are currently a boolean: `showNametags` off clears the
mod-written tag, on writes it as the mob's custom name with
`customNameVisible = true`, so every player in range always sees the tier,
ability list and mob name above the mob. Players want an Infused Mob to
"wear" its tag like a pet tag: the same tier-coloured text, but only drawn
while the crosshair is on the mob, not constantly cluttering the screen.

Vanilla servers cannot do this. Custom names are synced entity metadata and
vanilla clients draw every visible one in range; per-viewer hover visibility
needs a client-side renderer. The mod currently ships no client code or
client mixins.

## Solution

Replace `showNametags` with a three-state **Nametag Mode**: `off`, `on`, or
`hover`.

- **`off`**: mod-generated tags are cleared; player-given names untouched
  (today's off).
- **`on`**: mod tag written with `customNameVisible = true`; vanilla renders
  it always, including for unmodded clients (today's on).
- **`hover`**: mod tag is written as the mob's custom name with
  `customNameVisible = false`. The server writes the text as usual, purely as
  a carrier. A new client-side mixin draws that hidden custom name in
  vanilla nameplate style only while the local player's crosshair hits the
  mob — a ray from the eye along the view vector up to 32 blocks, stopped by
  the first solid collision block; the first `Mob` hit before it wins. No
  label is drawn otherwise, and a visible custom name (`on`, player-given
  names) is left to vanilla so nothing double-draws.

The client needs no networking and no server sync of the mode: the
`customNameVisible` flag already distinguishes a hidden mod tag from a
vanilla-visible name. Player-given names are always written or left
`visible = true`, so hover never touches them. Any custom name hidden via
`customNameVisible = false` (mod tags, or `/data` by an operator) is treated
as a hover tag by the modded client.

Config version 8 replaces `showNametags` with `nametagMode`
(`"off" | "on" | "hover"`), defaulting to `"hover"`. A legacy config with
`showNametags: true` and no `nametagMode` migrates to `"on"`, and `false` to
`"off"`, so existing users keep their current visibility until they choose
hover. `/infusedmobs nametag [on|off|hover]` sets the mode, persists it and
refreshes loaded Infused Mobs; no argument reports the current mode.

All five Versioned Source Sets get the client mixin (each already has an
empty `client` source set via `splitEnvironmentSourceSets()`; add a client
mixin entry to each `infusedmobs.mixins.json` and a per-version client shim
for the naming/render API of that Minecraft version).

## User Stories

1. As a player with hover mode on, I want to see an Infused Mob's tier and
   abilities only while my crosshair is on it, so that combat is not cluttered
   by constant floating labels.
2. As a player aiming at a distant mob, I want its tag to appear up to 32
   blocks away, so that hovering works beyond melee range.
3. As a player behind a wall, I want no tag to show through the wall, so that
   line of sight is honest.
4. As a player, I want the hover label to look exactly like today's tag — the
   tier-coloured ability list and white mob name — so the information reads
   the same.
5. As a player whose mob already has a Name Tag name, I want my name to stay
   always visible as vanilla and never be replaced by a tier tag.
6. As an operator with an existing config, I want my `showNametags` setting
   carried over — `true` to always-visible `on`, `false` to `off` — so nothing
   changes silently.
7. As a pack author starting fresh, I want tags to default to `hover` so new
   worlds get non-cluttering tags out of the box.
8. As an operator, I want `/infusedmobs nametag on|off|hover` and a status
   query, so I can switch modes live without editing the file.
9. As a player on an unmodded client, I want `on` mode tags to stay visible
   as before; in `hover` mode I expect no mod tags because hover needs the
   mod client.
10. As a maintainer, I want mode transitions and config migration pinned by
    pure tests, so future nametag changes are deliberate.

## Acceptance Criteria

- [x] Config version is 8; `showNametags` boolean is replaced by
  `nametagMode` in `config/infusedmobs.json` with legal values `"off"`,
  `"on"`, `"hover"`.
- [x] Fresh, repaired or backfilled configs default `nametagMode` to
  `"hover"`; missing values backfill silently; an unknown or wrong-typed value
  resolves to `"hover"` with a warning instead of discarding the file.
- [x] A legacy config with `showNametags` and no `nametagMode` migrates:
  `true` → `"on"`, `false` → `"off"`, persisted as version 8.
- [x] `NametagPresentation` writes mod tags per mode: `on` sets
  `customNameVisible = true`, `hover` sets `customNameVisible = false`, `off`
  clears the generated tag; player-given names are never overwritten in any
  mode.
- [x] Refreshing (toggle via command, `/infusedmobs reload`, gamerule
  ungating, chunk restore) re-writes loaded tags into the current mode's
  visibility; gated worlds still write nothing.
- [x] `/infusedmobs nametag [on|off|hover]` reports the current mode with no
  argument, sets/persists/refreshes with an argument, tab-completes all three
  modes, and is listed in help.
- [x] Client hover rendering (all five versions): a hidden custom name
  (`customName != null`, `customNameVisible == false`) on a `Mob` is drawn
  only when the local player's eye ray along the view direction, max 32
  blocks, reaches the mob's hitbox before any solid collision block; otherwise
  nothing is drawn.
- [x] Visible custom names (mode `on` and player-given names) are drawn by
  vanilla only, never duplicated by the hover renderer.
- [x] All five Versioned Source Sets compile and load the client mixin.
- [x] Docs aligned: CONTEXT.md adds **Nametag Mode** and updates nametag
  gating wording; the guide/README/PROJECT_DESCRIPTION no longer claim
  nametags are off by default or always visible; CHANGELOG records the config
  v8 change and new default; smoke checklist covers all three modes.

## Implementation Decisions

- **Carrier trick:** no packet or saved-data change. `customNameVisible =
  false` means vanilla draws nothing while the name text still syncs to
  clients; the modded client draws it on hover.
- **Client shim per version:** mixin into the vanilla nameplate render path
  to (1) suppress drawing hidden tags unless hovered and (2) delegate to the
  existing vanilla nameplate draw for the hovered mob so style is identical.
  Registered under the `client` list in each version's
  `infusedmobs.mixins.json`. The version-specific mixin/invoker is a Shim.
- **Hover ray:** eye position → view vector, 32 blocks; block clip with
  collision context (not outline) stops the ray; entity candidates are `Mob`
  hitboxes intersecting the ray before the block hit; nearest wins; the local
  player is excluded.
- **Pure seams for tests:** mode parsing/migration/resolution in `ModConfig`;
  nametag visibility decision (mode + generated/player name + current/old tag)
  in `NametagPresentation`; a pure ray/hitbox pick helper for hover selection
  where practical.
- **Commands:** `/infusedmobs nametag` stays the mutation entry point;
  status message names the mode; `on|off|hover` suggestions.

## Testing Decisions

- Extend `ModConfigTest` for v8 defaults, legacy migration
  (`showNametags: true|false`), invalid/unknown mode warnings, and round-trip
  JSON.
- Extend `NametagPresentationTest` for the mode matrix: off/on/hover ×
  generated tag present/absent × player-given name present/absent, including
  `customNameVisible` values and "never overwrite player name".
- Pin the command mode parsing/status wording through the existing command
  seams if reachable without bootstrap; otherwise verify in the smoke test.
- Client hover picker: pin pure geometry if extracted; client rendering and
  raycast in-game are covered by the manual smoke checklist:
  - `on`: tag always visible, including on a vanilla client.
  - `hover`: tag appears only with crosshair on the mob up to 32 blocks, never
    through a wall, and disappears when looking away; unmodded client sees no
    tag.
  - `off`: mod tag removed; player-given name remains visible.
  - Migration: an old config with `showNametags: true` still shows tags after
    upgrade; fresh config defaults to `hover`.

## Out of Scope

- A configurable hover reach or a fourth mode.
- Syncing mode/tier data to unmodded clients; hover mode requires a modded
  client.
- Restyling the label (badge, background plate, icons) — the text stays as
  today.
- Per-player mode preferences; the mode stays server/global like
  `showNametags`.
- Stripping hidden or visible mod tags in gated dimensions (existing residue
  policy unchanged).

## Comments

**2026-12-21 — agent:** Implemented. Config v8 (`nametagMode`, default `hover`, legacy `showNametags` migration) in `ModConfig`/`NametagMode`; mode matrix + pure hover pick in `NametagPresentation`; `/infusedmobs nametag [on|off|hover]`; per-version client `HoverNameTagMixin` targeting `LivingEntityRenderer.shouldShowName` (Mob dispatch point) registered under `client` in all five `infusedmobs.mixins.json`; docs/CONTEXT/smoke aligned. Verified: `:common:test` (426 tests) green, `gradle build` green for all five Versioned Source Sets (client compile included), `bash scripts/check-docs.sh` green, and each built jar contains the mixin class plus the client entry. Not verified here: in-game hover rendering/raycast — the updated smoke checklist covers it for the maintainer Prism pass (on/vanilla-client, hover 32-block/wall, off, migration).

**2026-12-21 — agent:** Closed as implemented; in-game smoke remains a maintainer pass per the checklist above.

**2026-12-21 — review follow-up:** Two-axis review of `4e6510c` done. Fixed: hover pick cache now also keys on the player tick (a mob walking into a stationary crosshair was never re-picked); dropped the unused `withNametagMode(String)` overload; renamed `nametagModeValue()` to `effectiveNametagMode()`. Accepted as-is: per-version mixin duplication (the repo's Shim pattern), global Gson string/boolean adapters (same repair-not-discard discipline as the numeric adapters), and Mob-only hover scope (the Acceptance Criteria's wording; the Solution's "any custom name" sentence is read within that Mob context). Mixin target descriptors were verified against each version's jar with `javap`; client launch/draw still await the maintainer smoke pass.
