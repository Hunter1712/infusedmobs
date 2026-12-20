---
number: 25
title: "Rules review rework: judged-once mobs, per-Ability config, gated payouts, fixed death order, parent-matching Split Copies"
state: closed
labels: [ready-for-agent]
created: "2026-12-19T11:14:14Z"
updated: "2026-12-20T12:00:00Z"
assignee: ""
---

## Problem Statement

Several rules in the mod exist without a player-visible or safety reason, and several documented promises do not match the code:

- Tier chances summing over 100% are documented as rarest-first truncation, but the code proportionally renormalises every Tier.
- The Gamerule Gate and World Blacklist are documented as fully disabling infusion, but XP multipliers and nametag writes ignore the gate, and boosted health persists either way.
- A fresh roll that fails in an active dimension is persisted forever, while a mob first seen gated or blacklisted is never persisted and may roll later — two identical-looking vanilla mobs have opposite futures when settings change.
- The persisted roll store randomly prunes plain outcomes past a 50,000-entry cap, which would silently break the first behaviour for ancient mobs.
- "Fully configurable via JSON" is not true: Thorns reflection, Siphon healing, Combust base/minimum damage and radius factor, Bequest radius, Rupture copy count, tick interval, and summon range are hardcoded numbers, while neighbouring Ability numbers are configurable.
- Hurt/tick status-effect numbers are shared across Abilities, so pack authors cannot tune Bane differently from Chill.
- Explicit `spawnChance: 0` means "missing, use default", so there is no per-Tier off-switch; other numeric fields treat explicit 0 as missing too.
- Death Abilities fire in stored roll order, so Combust can kill Bequest heirs before they inherit or blast freshly split copies.
- Rupture copies are always weakest-Tier (Cinder) at 60% health regardless of the parent, with Cinder XP and a grey nametag.
- Vitriol damages all four armour pieces equally on every hit.
- Safe-placement search only reaches about 2.5 blocks, so copies fall back to the corpse spot and summons refuse in cramped terrain more often than necessary.
- Legacy one-way notebook copying lets 26.x worlds import 1.21.x roll files only while the new store is empty — an arbitrary all-or-nothing migration edge.
- The guide contains smaller factual errors (list predicate, summon entity types, nametag colours, Loader minimums, config backup naming, smoke-test claims, Bequest health treatment).
- `docs/agents/review.md` enforces a single diff-time seam rule that the maintainer no longer wants as a standing rule.

## Solution

Rework the rules to a single coherent, documented model, decided case by case during a grilling review:

- **Identity locked:** infused mobs stay common at defaults (~37.5% of hostile spawns, ~62.5% vanilla), individually weak, with no difficulty/biome/time scaling. Tiers stay upgrades only.
- **Judged once, forever:** the first evaluation of a monster mob's UUID decides it permanently — a Tiered roll, or plain forever — whatever the reason (failed roll, Mob Blacklist, World Blacklist dimension, gamerule off). Later setting changes affect only newly evaluated UUIDs. Plain verdicts are stamped invisibly into the mob's own entity saved data instead of occupying the persisted roll store; powered rolls stay in the per-dimension persisted store. No entry cap or pruning remains.
- **Every number configurable:** each Ability gets its own nested config section with its own numbers (defaults unchanged except Vitriol). Structural rules — pool membership, recipient exclusions, placement hazard kinds — stay code-defined and documented. Validation rails stay hardcoded, documented per field, and broken values resolve to the nearest sensible value.
- **Gate means off:** while gated (gamerule off or World Blacklisted dimension), there are no new rolls, no Ability firing, vanilla XP, and no nametag writes or refreshes. Existing mod-written nametags are not stripped, and boosted health bases remain in entity data; both residues are documented honestly.
- **Fixed death order:** Combust, then Rupture, then Bequest, so copies and converts spawn after the blast. Blast victims still fire their own death Abilities (dominoes allowed).
- **Split Copies match the parent:** parent Tier health multiplier, full health, one random Ability, parent-Tier nametag colour and XP, Bequest-neutral, never split again — and Rupture fizzles entirely if no Ability can be given to a copy.
- **Vitriol concentrates:** one random armour piece per hit for higher damage (default 16, tunable).
- **Wider safe search:** placement search reaches up to 5 blocks for both Rupture and summon; the fallback difference stays (copies always appear, summon refuses).
- **Intentional breaking changes** (changelog-documented, worlds stay loadable): shared hurt/tick config fields replaced by per-Ability sections with no auto-migration; `0` sentinel removed for spawn chance; legacy cross-version notebook import removed (upgraded worlds judge old mobs fresh, with the boosted-health residue documented).
- **Docs corrected** to match the decided behaviour everywhere, CONTEXT.md definitions updated (notably Split Copy and the first-evaluation rule), and the review.md seam rule dropped as an enforced rule.

## User Stories

1. As a player, I want a mob's nature to be settled the first time it appears, so that reloading chunks or tweaking settings never changes a mob I have already met.
2. As a player, I want plain mobs I spared to stay plain even after a ban list is lifted, so that explored areas do notretroactively fill with powered mobs.
3. As a player, I want only newly spawned mobs to benefit from raised chances or lifted bans, so that config changes feel like world changes, not mob rewrites.
4. As a player in a dimension where the mod is switched off, I want plain vanilla XP, so that "disabled" feels disabled.
5. As a player in a dimension where the mod is switched off, I want no new powered nametags written, so that the dimension looks vanilla.
6. As a player carrying a named powered mob into a switched-off dimension, I want its existing name to stay rather than vanish, so that nothing surprises me mid-journey.
7. As a player, I want turning the gamerule back on to resume firing for existing powered mobs, so that the switch is a pause, not a wipe.
8. As a pack author, I want every Ability's numbers in its own config section, so that I can tune Bane without touching Chill.
9. As a pack author, I want Thorns reflection, Siphon healing, Combust damage/radius numbers, Bequest radius, Rupture copy count, tick interval, and summon range as config numbers, so that "fully configurable" is finally true for numbers.
10. As a pack author, I want documented minimum/maximum rails per number, so that I know the valid tuning range.
11. As a pack author, I want broken config values (wrong type, below minimum, above maximum) to resolve to the nearest sensible value, so that a typo never crashes or bricks the config.
12. As a pack author, I want to disable an Ability via the disabled-Abilities list rather than zero-valued numbers, so that on/off stays one clear mechanism.
13. As a pack author, I want `spawnChance: 0` to disable a Tier naturally, so that I have a clean per-Tier off-switch.
14. As a pack author, I want Tier health/XP multipliers floored at 1.0 and Ability counts floored at 1, so that Tiers remain upgrades with at least one Ability.
15. As a pack author, I want a Tier skipped entirely when the available Ability pool cannot supply its Ability count, so that a one-Ability world only produces Cinder mobs and an empty pool produces none.
16. As a pack author, I want over-100% Tier chances to shrink all Tiers proportionally, so that effective shares match the documented math.
17. As a server admin, I want banned mobs and banned dimensions to be stamped plain on first sight, so that unblacklisting later only affects new spawns.
18. As a server admin, I want the boss summon command with explicitly named Abilities to override ban lists and Ability counts, so that operator intent wins when typed explicitly.
19. As a server admin, I want random summon draws to respect ban lists and exclusions, so that the boss button without names stays rule-abiding.
20. As a server admin, I want summon to still require the gate on, a summonable Mob type, and a safe spot, so that the command stays a safe tool.
21. As a server admin, I want `/infusedmobs list` to show exactly the monsters that can naturally be powered, so that the list matches natural spawning.
22. As a player killing a mob with Combust, Rupture, and Bequest, I want the explosion to happen before copies spawn or heirs convert, so that new copies and converts are not killed by their own parent's blast.
23. As a player, I want a blast-killed mob to fire only death Abilities it actually has, so that a poison mob never inexplicably explodes but a Combust mob dominoes.
24. As a player killing a Void mob with Rupture, I want its copies to be Void-strong at full health, so that splitting a boss feels consequential.
25. As a player, I want each Split Copy to carry one random Ability (never Rupture or Bequest), so that copies threaten without multiplying splits forever.
26. As a player, I want Split Copies to show the parent Tier's nametag colour and pay parent-Tier XP, so that copies read as the parent's tier.
27. As a player, I want Bequest to never work on or from Split Copies, so that inheritance chains stay bounded.
28. As a player, I want Rupture to produce no copies when no Ability can legally be given to a copy, so that a powered mob never has zero Abilities.
29. As a player, I want Bequest heirs capped by the number of passable Abilities (Bequest itself never passes), nearest first, so that a death helps its pack without infinite inheritance.
30. As a player hit by Vitriol, I want one random armour piece to take concentrated damage, so that acid feels like a targeted threat to a specific piece.
31. As a player hit by any Ability, I want powered effects to remain player-centric (no mob-vs-mob triggering, shield-blocked and Thorns-damage hits do not fire), so that fights stay predictable.
32. As a player, I want tick Abilities to refresh on one shared clock, so that behaviour stays simple and predictable.
33. As a player, I want split copies and summons to find safe spots up to 5 blocks away, so that they rarely appear inside walls or at the corpse spot.
34. As a player, I want split copies to always appear somewhere even in dangerous terrain, so that Rupture never silently fizzles.
35. As a server admin, I want summon to refuse with a message when no safe spot exists within reach, so that I can aim again and retry.
36. As a world owner upgrading the game version, I want old mobs judged fresh under the new rules, so that notebook copying no longer depends on empty-store timing.
37. As a world owner, I want my world to stay loadable across the config breaking changes, so that upgrades never corrupt a save.
38. As a modpack author reading the guide, I want every number, rail, and structural rule documented with examples, so that I can predict behaviour without reading source.
39. As a modpack author, I want ban-list spellings (`namespace:path`, `namespace:*`, `*`, case-sensitive) documented, so that my lists work first time.
40. As a maintainer, I want CONTEXT.md definitions to match the code (Infused Mob always has at least one Ability; Split Copy redefined; first-evaluation rule stated), so that future decisions build on true terms.
41. As a maintainer, I want the guide, README, and project description claims corrected (tier math, gate leaks and residues, summon types, nametag colours, Loader minimums, backup naming, smoke-test status), so that pack authors are not misled.
42. As a maintainer, I want no enforced diff-time rules in review.md, so that review uses judgement per change instead of a standing seam rule.
43. As a maintainer, I want dead code encountered along these paths (unused death target threading, unused hurt parameter, never-cancelling cancellable mixin) removable when touched, so the rework does not preserve accidents.
44. As a player on a long-running explored world, I want no random forgetting of plain mobs at 50,000 entries, so that the judged-once promise holds at any scale.
45. As a player whose powered mob dies or despawns, I want its record cleaned up as today, so that storage only holds living judged mobs.

## Implementation Decisions

- **Locked identity:** Tiers (Cinder/Shade/Doom/Void), default chances (20/10/5/2.5%), Ability counts (1/2/3/4), health/XP multipliers (1×/2×/3×/4×), colours, single uniform roll, ~62.5% vanilla at defaults, and no difficulty/biome/time scaling are unchanged. Tiers remain upgrades only: health/XP multiplier floor 1.0, Ability count floor 1.
- **Judged once, forever (first evaluation):** natural evaluation happens on entity load for `MONSTER` mobs only. Exactly one outcome is recorded per UUID: a persisted Tiered roll, or a plain verdict. Plain verdicts are recorded for every non-roll reason — failed roll, Mob Blacklist match, World Blacklist dimension, gamerule off — and are persisted identically. Non-MONSTER mobs are never evaluated or recorded. Later config/gamerule/blacklist changes never re-judge a recorded UUID; only newly evaluated UUIDs roll fresh. Chunk reloads restore recorded outcomes and never re-roll.
- **Plain stamp storage:** the plain verdict is an invisible mark stored in the mob's own entity saved data, checked during evaluation before any roll. It travels across dimensions and chunk saves with the entity and disappears when the entity is removed. The per-dimension persisted roll store henceforth holds only powered outcomes (Tiered and Split). The live registry/persisted store separation (ADR-0003) otherwise stands; document the stamp's role alongside it.
- **No cap, no pruning:** remove the persisted-store entry cap and Nothing-pruning entirely. Powered records are deleted on kill/discard as today; chunk-unload retains records; the stamp dies with the entity.
- **Dimension travel:** powered live rolls keep the existing carry behaviour (origin persisted record cleared, destination persisted). Plain-stamped mobs stay plain in any dimension because the stamp is entity data. A persisted-powered mob restored in a gated dimension stays tracked quietly (no nametag write) and resumes firing where the gate is active.
- **Tier eligibility:** a Tier whose configured Ability count exceeds the currently eligible Ability pool (after recipient exclusions for natural rolls and the Ability Blacklist) is excluded from natural rolls entirely. One eligible Ability means only Cinder can roll naturally; zero eligible Abilities means no natural infusion (plain verdict). Excluded Tiers do not participate in the roll or its renormalisation.
- **Tier math:** keep proportional renormalisation when total chance × dimension multiplier exceeds 1.0, now over eligible Tiers only. Documentation and Javadoc are corrected; no rarest-first truncation is implemented.
- **Spawn chance zero:** `spawnChance: 0` is a literal 0% (Tier never rolls naturally). Missing fields still default. The 0-as-missing sentinel is removed at least for spawn chance; for all numeric fields, missing/wrong-typed values take the default and numeric out-of-rail values clamp to the nearest rail (this subsumes NaN handling: NaN resolves to the field default). Breaking change, changelog-documented; no config auto-migration.
- **Rails:** validation bounds stay hardcoded in code and are documented per field in the guide. Existing rail values are retained where fields survive; new numeric fields follow the same pattern (fractions bounded within [0, 1]; counts, durations, distances positive). Numbers are never the Ability on/off switch — the Ability Blacklist (`disabledAbilities`) is.
- **Per-Ability config:** replace shared hurt/tick duration/amplifier fields with a nested per-Ability config section. Each Ability declares only its own parameters:
  - Status HURT Abilities (Bane, Chill, Decay, Hex): own `durationTicks` (default 60) and `amplifier` (default 0) each.
  - Hellfire: own fire-seconds (default 5).
  - Vitriol: own armour damage (default **16**, changed from 4).
  - Siphon: own heal fraction of post-mitigation damage (default 1.0).
  - Thorns: own reflect fraction (default 0.15) of damage taken.
  - Status TICK Abilities (Ward, Frenzy, Wraith, Blight): own `durationTicks` (default 60) and `amplifier` (default 0) each.
  - Combust: explosion power (default 4.0), radius factor (default 2.0), base damage (default 4.0), minimum damage (default 1.0).
  - Rupture: copy count (default 2). No health-fraction knob; copies are always full health.
  - Bequest: radius (default 8.0).
  - Globals added/moved: tick interval in ticks (default 20, shared clock retained), summon range in blocks (default 10).
  - Tier fields, `showNametags`, both blacklists, `disabledAbilities`, and world chance multipliers remain global. Bump the config version; old shared fields are ignored as unknown on load (no migration of their values).
- **Gate completion:** the Gamerule Gate (gamerule plus World Blacklist per dimension) is additionally checked for XP payout (gated ⇒ vanilla XP) and for nametag writes/refreshes (gated ⇒ no writing; existing mod-written names are not stripped; player-given names are never touched). Roll, summon, and HURT/TICK/DEATH firing keep their existing gate checks. Boosted health attribute bases persist in entity data regardless; this residue is documented, not stripped.
- **Blacklist scope:** Mob Blacklist and World Blacklist affect first evaluation only (plus Bequest recipient eligibility, which judges converts at conversion time, and summon random draws). Already-powered mobs restore and fire regardless of later blacklist edits. Blacklist grammar is unchanged: exact `namespace:path`, `namespace:*`, or `*`, case-sensitive, trimmed.
- **Fixed DEATH order:** death dispatch fires Combust first, then Rupture, then Bequest, regardless of stored roll order. New copies and converts therefore spawn after the parent's blast and take no blast damage from it. Combust otherwise unchanged: no block damage, no knockback logic, fixed sound, null attacker (no killer credit), hits every living entity except the dying mob within radius. Blast victims' own death Abilities fire normally when killed (dominoes allowed); a victim fires only Abilities it actually has.
- **Bequest unchanged except radius knob:** transferable Abilities are the dead mob's known, eligible (CONVERSION exclusions: never Bequest itself; Ability Blacklist excluded), distinct Ability ids in rolled order; handed one per eligible nearby monster, nearest first, until exhausted. Converts become Cinder Tiered rolls preserving their current health fraction. (This capping behaviour already exists in code; the spec records it as intended.)
- **Split Copy rework:** Rupture spawns the configured copy count of the dying mob's type. Each copy records the parent's Tier, applies the parent Tier's health multiplier once at creation, and spawns at full health. Each copy receives exactly one random Ability drawn under the SPLIT_COPY recipient rule (Rupture, Bequest, and blacklisted Abilities excluded; Combust allowed). If no Ability is eligible for a copy, Rupture spawns no copies at all. Copies persist as Split records carrying the parent Tier (stored shape gains the Tier; records decoded without one default to Cinder, matching today's behaviour). Copy nametags use the parent Tier's colour; copy XP uses the parent Tier's live multiplier (gated as above). Bequest never converts a Split Copy and a Split Copy's Abilities never source a Bequest. Copies never have Rupture. The CONTEXT.md Split Copy definition is rewritten accordingly.
- **Vitriol:** on an offensive HURT proc, one randomly chosen worn armour piece (of helmet/chestplate/leggings/boots actually worn) takes the configured damage; defaults to 16.
- **HURT scope unchanged:** player-centric only (offensive melee and mob-owned projectiles against players; reactive Thorns against player attackers and their projectiles), shield-blocked hits fire nothing, Thorns damage type never re-triggers, attribution is one hop (direct attacker or projectile owner). TICK scope unchanged (self effects on the shared clock, particles/icon behaviour as today).
- **Summon:** explicit Ability ids bypass the Ability Blacklist, recipient matrix, Tier Ability count, Mob Blacklist, and MONSTER category, as today; random draws respect them and fill with `min(count, eligible)` as today. Gate refusal, summonable-entity argument, must-be-Mob result, and safe-placement refusal are unchanged. `/infusedmobs list` is fixed to show naturally eligible monsters (`MONSTER` category) instead of summonable ones; mob-blacklist command suggestions remain summonable types because its argument requires them.
- **Safe placement:** search reach extends to 5 blocks (ring radii extended within that reach; direction order, vertical offsets, footing rule, hazard kinds, and fire/freeze waivers unchanged and code-defined). Rupture copies still always appear (corpse-position fallback); summon still refuses when nothing passes.
- **Versioned persistence:** remove the one-way legacy import of 1.21.x roll files in the 26.x shims. Upgrading a world judges previously recorded mobs fresh on first load (plain-stamped mobs on the new system are unaffected once stamped); the known rough edge — multipliers applying to already-boosted health bases in migrated worlds — is documented. Reverse migration never existed and still does not.
- **Docs:** update CONTEXT.md (Infused Mob ≥1 Ability guarantee; Tier values as defaults; Split Copy redefinition; first-evaluation-forever rule; Gamerule Gate including XP/nametag gating and residues; blacklist first-evaluation scope; smoke-test wording), the guide (per-Ability config reference with rails and defaults, tier math, gate behaviour, death order, Vitriol, safe-search reach, no legacy copying, Bequest health fraction), README/PROJECT_DESCRIPTION ("fully configurable" scoped to numbers with structural rules listed), and CHANGELOG (breaking config changes, Vitriol default, legacy import removal). Correct the minor factual items: `/list` predicate, summon "any entity type" wording, nametag colour description (only the first Ability name carries the Tier colour), Loader minimums (26.4 exception everywhere), config backup suffix behaviour, and split-copy XP/health scaling statements.
- **Review rules:** delete the enforced seam rule from `docs/agents/review.md`; review imposes no standing diff-time rules.
- **Incidental cleanup permitted when touched:** remove the unused DEATH killer threading, unused hurt-trigger parameter, and the never-cancelling cancellable mixin flag if the rework touches those paths. Not required by this spec.

## Testing Decisions

- Good tests assert external behaviour through decision doors, not implementation details: given config/world state, what outcome is decided (roll, plain stamp, config value, firing order, placement). Minecraft-bootstrap-free pure tests remain the default, matching prior art: config parse/clamp tests, roll-decision and track-action tests, registry/store tests, grant-eligibility and draw tests, trigger dispatch tests, effect plan tests (Bequest conversions, Combust damage plan), SafePlacement tests, and command suggestion/parser tests.
- **Seam 1 (existing pure decision doors):** tier roll and first-evaluation decisions; per-Ability config parsing, defaults, explicit values, rails, and broken-value resolution; grant eligibility including Tier-ineligibility and Split fizzle; DEATH dispatch ordering; Bequest conversion planning (already capped — lock with tests); SafePlacement reach to 5 blocks; gate decisions for XP and nametag writing where a pure gate seam exists.
- **Seam 2 (one new door):** plain-stamp write/read round-trip and verdict decoding, tested like the existing persisted-roll encode/decode tests, without launching Minecraft. Stamp presence must short-circuit evaluation exactly like a persisted powered roll short-circuits re-rolling.
- **Seam 3 (manual in-game checklist):** extend the smoke checklist for gated XP/nametags, parent-coloured full-health copies, domino blasts, Vitriol single-piece damage, wider safe placement, and fresh judging on an upgraded world.
- Update or replace existing tests that encode superseded behaviour: shared-field config tests and 0-sentinel expectations, Cinder/60% split-copy expectations, all-four-slots Vitriol expectations, stored-order death dispatch expectations, store-cap pruning tests, legacy-import tests, and ungated XP/nametag expectations. CI's build plus per-version server start remains the compile/load gate for every Versioned Source Set.

## Out of Scope

- Structural rules: the fixed 15-Ability pool and its registration, recipient exclusion matrix (beyond Split Copy stats), placement hazard kinds and waivers, direction order and vertical offsets, ban-list grammar.
- Difficulty, biome, time, or proximity scaling of Tiers or Abilities; sub-vanilla Tier multipliers; Ability count 0 Tiers; per-mob tick timers.
- Mob-vs-mob HURT triggering or any broadening of TriggerType scopes.
- Loot tables, new effects, particles, sounds, blocks/items/entities, GUI, recipes, worldgen, or datapack content.
- Any external registration API for other mods to add Abilities.
- Auto-migration of shared config fields or of legacy roll notebooks (in either direction).
- Stripping boosted health bases or mod-written nametags when the gate turns off or the mod is removed; only honest documentation of the residue.
- Changing Versioned Source Sets, the Reference Shim arrangement, or the five-version Support Policy.

## Further Notes

- The stamp-on-mob design was chosen over a larger central notebook specifically so the judged-once promise survives at any explored-world scale without pruning; powered records remain centralised per dimension under ADR-0003's live/persisted split.
- Bequest's heir cap (one heir per transferable Ability) was discovered already implemented during the review; it is recorded here as intended behaviour rather than new work, and ADR-0006's superseded overflow description should not be revived.
- The fresh-judging-on-upgrade rough edge (health multipliers applied to bases already boosted by a previous version) is accepted and documented rather than detected, since boosted bases are indistinguishable from vanilla bases in entity data.
- All numeric defaults are unchanged from today except Vitriol armour damage (4-per-piece ×4 → 16 to one piece). New knobs start at today's hardcoded values: Thorns 0.15, Siphon fraction 1.0, Combust base 4.0 / minimum 1.0 / radius factor 2.0, Bequest radius 8.0, Rupture copies 2, tick interval 20 ticks, summon range 10 blocks.

## Comments

- 2026-12-20: All 11 child tickets implemented and verified. `gradle :common:test --rerun-tasks` and `bash scripts/check-docs.sh` pass; tickets 01, 02, and 04 closed after confirming their committed work.
