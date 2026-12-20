# 01: Per-Ability config: every number knobbed

Part of spec 025: Rules review rework.

**What to build:** Pack authors can tune every Ability's numbers in its own nested config section, plus the global tick interval and summon range. Defaults preserve today's behaviour exactly, so this ticket changes how numbers are supplied, not yet what they do.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] Nested per-Ability config sections exist for all 15 Abilities, each declaring only its own parameters; shared hurt/tick duration and amplifier fields are removed and the config version is bumped (old shared fields ignored as unknown, no auto-migration)
- [x] Defaults preserve today's behaviour: status durations 60 ticks / amplifier 0 per Ability, Hellfire 5 fire-seconds, Vitriol 4 damage to all pieces (ticket 07 changes this), Combust power 4.0 with hardcoded-equivalent base 4.0 / minimum 1.0 / radius factor 2.0, Bequest radius 8.0, Rupture copies 2, Thorns reflect 0.15, Siphon heal fraction 1.0, tick interval 20 ticks, summon range 10 blocks
- [x] Changing a per-Ability number in config changes firing behaviour for that Ability only (Thorns %, Siphon %, Combust base/minimum/radius-factor, Bequest radius, Rupture copy count included)
- [x] Missing or wrong-typed values resolve to the field default; numeric values below the minimum clamp to the minimum and above the maximum clamp to the maximum; NaN resolves to the default
- [x] Explicit `spawnChance: 0` disables that Tier's natural rolls; health/XP multipliers floor at 1.0 and Ability counts floor at 1
- [x] Rails stay hardcoded in code following the existing pattern (fractions within [0, 1], counts/durations/distances positive)
- [x] Config parse/clamp/reload tests cover the new schema and pass

## Comments

- 2026-12-20: Done in `8478d00`. Nested `abilities` sections cover all 15 Abilities with per-Ability rails/defaults, config v7, spawnChance 0 literal, and firing sites read their own section. `gradle :common:test` passes.
