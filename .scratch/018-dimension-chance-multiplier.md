---
number: 18
title: "Per-dimension infusion chance multiplier"
state: closed
labels: [ready-for-agent]
created: "2026-11-17T17:20:42Z"
updated: "2026-11-18T08:23:05Z"
assignee: ""
---

## Parent

#16

## What to build

A pack author can make one dimension produce more or less natural infusion than another without turning the mod off there. The multiplier scales the total infusion rate: all Tier chances are scaled together, and if the scaled total exceeds 100% the chances are renormalised so the total is exactly 100% with the Tier ratios intact. Exact dimension ids beat a namespace wildcard, which beats the global wildcard, which falls back to `1.0`. A multiplier of `0.0` stops natural rolls only — the mod remains active, so summon and Bequest still work there. The World Blacklist and Gamerule Gate still dominate outright.

This ticket consumes the config schema delivered by the Ability Blacklist ticket; it adds no new config field, no new version bump, and no new command.

## Acceptance criteria

- [ ] A configured dimension multiplier changes the natural roll rate on the next roll after `/infusedmobs reload`, with no restart.
- [ ] `1.0` reproduces today's distribution exactly, including the documented shares and the vanilla remainder.
- [ ] `0.5` halves the total infusion rate; `2.0` doubles it; a large factor caps the total at 100%; Tier ratios are preserved at every factor.
- [ ] `0.0` produces no natural Tier rolls while summon and Bequest still function in that dimension.
- [ ] An exact dimension id wins over `namespace:*`, and `namespace:*` wins over `*`; an absent dimension uses `1.0`.
- [ ] A blacklisted dimension or a disabled Gamerule Gate still rolls nothing, whatever the multiplier.
- [ ] Existing Infused Mobs and persisted rolls are untouched; split-copy stats and Bequest conversions are unaffected because they are not chance-driven.
- [ ] Out-of-range and non-numeric multipliers are clamped with a warning; malformed dimension ids are dropped with a warning; a clean file loads without warnings.
- [ ] The multiplier, its precedence, its ratio-preserving scaling, and the `0.0` versus World Blacklist distinction are documented in the tiers and configuration guides.
- [ ] Tests pin `1.0` parity, the scaling factors, the cap, precedence and the blacklist interaction through the existing pure Tier decision seam; `gradle :common:test` is green.

## Blocked by

- #17 — Ability Blacklist carries the version-6 config schema and backfill this ticket reads.

## Comments

### 2026-11-18T08:23:05Z - agent

Implemented. The caller resolves the dimension id through the platform hook and
reads `chanceMultiplier` from config; the pure `decideTier` helper takes that
factor, scales all four intervals together and renormalises to 100% when the
scaled total would exceed it. `1.0` reproduces the old distribution, `0.0`
rolls nothing naturally, and the World Blacklist / Gamerule Gate still run
first. Tiers and configuration guides document the factor, precedence, cap and
the `0.0` versus World Blacklist distinction.

Verified with `gradle :common:test`, `gradle build` and
`bash scripts/check-docs.sh`.
