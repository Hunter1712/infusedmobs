# 06: Split Copies match parent Tier

Part of spec 025: Rules review rework.

**What to build:** Rupture copies become parent-strength: parent Tier health multiplier at full health, one random Ability, parent-Tier nametag colour and XP — while remaining Bequest-neutral special copies that can never split again.

**Blocked by:** 01 Per-Ability config: every number knobbed (copy count knob); 03 Gate means off: XP and nametags (XP payout code gated first); 05 Death order: explosion, split, inheritance (copies spawn after the blast).

**Status:** done

- [x] Each copy is recorded with the parent's Tier, applies the parent Tier's health multiplier once at creation, and spawns at full health (no health-fraction knob)
- [x] Copy count comes from the per-Ability config (ticket 01), default 2
- [x] Each copy receives exactly one random Ability under the split-copy recipient rule (Rupture, Bequest, and Ability-Blacklisted ids excluded; Combust allowed); if none is eligible, Rupture spawns no copies at all
- [x] Copy nametags use the parent Tier's colour; copy XP uses the parent Tier's live multiplier, gated per ticket 03
- [x] Bequest never converts a Split Copy and a Split Copy never sources a Bequest; copies never carry Rupture
- [x] Persisted Split records carry the parent Tier across all Versioned Source Set shims; records without one decode as Cinder (today's behaviour); restores never re-apply health
- [x] Tests cover parent-strength copies, fizzle-on-empty-pool, XP/nametag parentage, and legacy Split decoding

## Comments

- 2026-12-19: `Rolled.Split` carries parent Tier (missing tier decodes as Cinder across all shims); `SplitEffect` resolves parent Tier, fizzles when `SPLIT_COPY` eligible pool is empty, and `applySplitCopyTier` applies parent health multiplier once at full health; nametag colour and XP use the split's Tier; tests updated/added.
