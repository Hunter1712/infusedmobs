---
number: 17
title: "Ability Blacklist: disable Abilities for future rolls"
state: closed
labels: [ready-for-agent]
created: "2026-11-17T17:20:42Z"
updated: "2026-11-18T08:23:05Z"
assignee: ""
---

## Parent

#16

## What to build

A pack author can remove specific Abilities from future rolls by id, without blacklisting the mob types that might roll them. Config version 6 introduces the Ability Blacklist, carrying the per-dimension chance multiplier map as schema-only for now, with defaults, validation and backfill for both fields. A disabled Ability is never *newly acquired*: natural Tier draws exclude it, Rupture split-copy draws exclude it, and Bequest never transfers it. Summon still accepts it as explicit operator intent, and an Infused Mob that already rolled one keeps it, keeps firing it, and keeps showing it in its nametag.

Runtime management arrives with `/infusedmobs ability disable|enable|list`, persisted like the existing blacklist commands, and `/infusedmobs reload` applies hand-edited config without a restart.

## Acceptance criteria

- [ ] Config version 6 adds `disabledAbilities` with an empty default; entries are trimmed, de-duplicated, and unknown Ability ids are dropped with a warning while valid entries are kept.
- [ ] Config version 6 also carries the per-dimension multiplier map with an empty default and full validation, so the next ticket needs no migration work.
- [ ] The existing version-5 config file upgrades silently: both new fields default, no warnings, no lost tier or effect edits.
- [ ] A disabled Ability never appears in a natural Tier draw for any Tier.
- [ ] A disabled Ability never appears in a Rupture split-copy draw.
- [ ] A disabled Ability is never handed out by Bequest.
- [ ] `/infusedmobs summon` still accepts a disabled Ability and the summoned mob keeps it.
- [ ] Infused Mobs that already rolled a disabled Ability keep it, keep firing it, and keep their nametag; no saved roll is rewritten and no mob is re-rolled.
- [ ] `/infusedmobs ability disable <id>`, `enable <id>` and `list` work with tab completion, reject unknown ids with a clear message, persist immediately, and appear in help.
- [ ] A pool trimmed heavily enough to make a Tier's count exceed the enabled pool yields shorter draws rather than an error or a config rewrite.
- [ ] The Ability Blacklist and its non-retroactive semantics are documented in the abilities, configuration and commands guides.
- [ ] Tests cover the config matrix and the three acquisition paths behind existing seams; `gradle :common:test` is green and no new seam is introduced.

## Blocked by

- None (can start immediately)

## Comments

### 2026-11-18T08:23:05Z - agent

Implemented. Config version 6 adds `disabledAbilities` and the chance-multiplier
map with validation, defaults and backfill. The live draw entry point takes the
config instance and merges disabled ids into the exclusion set, so natural Tier
draws, Rupture split copies and Bequest migration all skip them; summon keeps
accepting them as explicit intent. `/infusedmobs ability disable|enable|list`
reuses the blacklist edit matrix, persists through the swap path, tab-completes
from the pool and is in help. Guides updated (abilities, configuration,
commands).

Verified with `gradle :common:test`, `gradle build` and
`bash scripts/check-docs.sh`. Existing rolls are deliberately untouched
(`shortcut:` comment at the draw filter).
