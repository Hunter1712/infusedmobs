# 04: Tier needs enough Abilities available

Part of spec 025: Rules review rework.

**What to build:** A Tier whose Ability count exceeds the currently available Ability pool never rolls naturally, so a powered mob always has at least one Ability and every natural Tier is filled in full.

**Blocked by:** 02 Judged once, forever: plain stamp on the mob (the plain outcome is recorded via the stamp).

**Status:** done

- [x] Natural rolls exclude any Tier whose configured Ability count exceeds the eligible pool (natural-recipient exclusions applied, Ability Blacklist applied)
- [x] With one eligible Ability only the Cinder Tier can roll naturally; with zero eligible Abilities no natural infusion occurs and the plain outcome is stamped per ticket 02
- [x] Dimension chance scaling and over-100% proportional renormalisation operate over the remaining eligible Tiers only
- [x] Explicit summon and random summon behaviour are unchanged (random draws still fill with `min(count, eligible)`)
- [x] Roll-decision tests cover pool-starved configurations

## Comments

- 2026-12-20: Done in `5502711, 70b37af`. `decideTier` excludes Tiers whose ability count exceeds the eligible pool before chance scaling/renormalisation; pool-starved tests pass in `gradle :common:test`.
