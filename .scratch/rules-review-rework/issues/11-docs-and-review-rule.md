# 11: Docs corrected, review rule dropped

Part of spec 025: Rules review rework.

**What to build:** All documentation matches the reworked behaviour, and the standing diff-time review rule is removed, so players and pack authors are never misled by stale promises.

**Blocked by:** 01 Per-Ability config: every number knobbed; 02 Judged once, forever: plain stamp on the mob; 03 Gate means off: XP and nametags; 04 Tier needs enough Abilities available; 05 Death order: explosion, split, inheritance; 06 Split Copies match parent Tier; 07 Vitriol: one random armour piece; 08 Safe-spot search reaches 5 blocks; 09 Legacy notebook import removed; 10 List command matches natural spawning.

**Status:** done

- [x] CONTEXT.md updated: Infused Mob always has at least one Ability; Tier values stated as defaults; Split Copy redefined (parent Tier, full health, one Ability, parent name/XP, Bequest-neutral, never splits); first-evaluation-forever rule; Gamerule Gate including XP/nametag gating and the boosted-health/name residues; blacklist first-evaluation scope; smoke-test wording corrected
- [x] Guide corrected end to end: per-Ability config reference with documented rails and defaults, proportional Tier renormalisation, gate behaviour, fixed death order and domino rule, Vitriol single-piece, parent-matching Split Copies, 5-block safe search, Bequest health-fraction statement, no legacy import with the fresh-judging/boosted-health warning, and the minor factual fixes (list predicate, summon entity types, nametag colours, Loader minimums including the 26.4 exception, config backup naming, split-copy scaling)
- [x] README and project description scope "fully configurable" to numbers, listing the structural rules that stay code-defined
- [x] CHANGELOG records the breaking config changes (nested per-Ability sections, shared fields removed with no auto-migration, spawnChance 0 semantics), the Vitriol default/behaviour change, and the legacy import removal
- [x] `docs/agents/review.md` no longer enforces the seam rule; no standing diff-time rules remain
- [x] The docs check script passes
