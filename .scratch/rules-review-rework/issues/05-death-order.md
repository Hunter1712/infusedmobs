# 05: Death order: explosion, split, inheritance

Part of spec 025: Rules review rework.

**What to build:** Death Abilities always fire Combust first, then Rupture, then Bequest, regardless of the order they were rolled in, so split copies and inheritance converts created by the same death are never hurt by the parent's blast.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] Death dispatch fires DEATH Abilities in fixed Combust → Rupture → Bequest priority for every subset and stored roll order
- [x] Copies and converts spawned by the same death take no damage from that death's Combust blast
- [x] A mob killed by a Combust blast fires only its own death Abilities (dominoes allowed; a mob with no death Ability fires nothing)
- [x] Combust itself is otherwise unchanged: radius/damage falloff, no block damage, fixed sound, null attacker, dying mob excluded
- [x] Dispatch tests lock the order for all permutations and subsets

## Comments

- 2026-12-19: `AbilityRegistry.deathOrder` sorts DEATH Abilities Combust → Rupture → Bequest (unknown DEATH ids keep stored order after them); `fireForTrigger` DEATH branch uses it. `DeathOrderTest` covers all permutations/subsets; stored-order test in `BequestDrawTest` updated.
