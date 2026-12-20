# 03: Gate means off: XP and nametags

Part of spec 025: Rules review rework.

**What to build:** While gated (gamerule off or World Blacklisted dimension), powered mobs pay vanilla XP and receive no nametag writes or refreshes, completing the gate alongside the existing roll/summon/firing checks.

**Blocked by:** None (can start immediately).

**Status:** ready-for-agent

- [x] XP payout checks the gate: in a gated dimension, Tiered and Split mobs pay the vanilla XP reward; ungated dimensions pay today's multipliers
- [x] Nametag writes and refreshes (toggle, reload, restore) do nothing while gated; ungated behaviour is unchanged

## Comments

- 2026-12-19: Done in `fbe9f3a`. Gate checked per mob in the XP mixin (`InfusionStats.xpMultiplier` returns 1.0 when gated) and in nametag register/refresh via `NametagPresentation.shouldPresent`. Existing mod-written names are left in place; smoke checklist extended.
- [x] Existing mod-written nametags are not stripped while gated, and player-given custom names are never touched in any state
- [x] Boosted health attribute bases are left as-is (documented residue, handled in ticket 11)
- [x] Gate-seam tests cover gated/ungated XP and nametag decisions; manual checklist gains gated XP/nametag items
