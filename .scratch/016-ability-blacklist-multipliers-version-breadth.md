---
number: 16
title: "2.11.0: Ability Blacklist, per-dimension chance multiplier, and 1.21.11/26.2 support"
state: closed
labels: [ready-for-agent]
created: "2026-11-17T17:20:00Z"
updated: "2026-11-19T13:02:02Z"
assignee: ""
---

## Problem Statement

Three gaps hold the mod back for pack authors and for reach:

- **Abilities are all-or-nothing.** An Ability can only be avoided by blacklisting the whole mob type that might roll it. A pack author who dislikes Combust's terrain-adjacent knockback, or Thorns in a PvP server, has no lever short of disabling the mod. There is no way to tune the pool at all.
- **Infusion pressure is flat per dimension.** The only per-dimension control is the World Blacklist, which is all-or-nothing: no way to make the Nether more dangerous or a peaceful dimension quieter while keeping the mod active there.
- **Only two exact game versions are listed.** Each jar is pinned to the exact version it was built and smoke-tested against, which is correct, but only `1.21.1` and `26.3` have jars. Players on `1.21.11` or `26.2` — both large, active cohorts — cannot install the mod at all, and the project does not appear when they browse their version.

## Solution

Ship one `2.11.0` release with three changes:

1. **Ability Blacklist** — a config list plus `/infusedmobs ability disable|enable|list` that prevents disabled Abilities from being *newly acquired* by natural draws, Rupture split-copy draws, and Bequest migration. Summon keeps accepting them as explicit operator intent, and mobs that already rolled one keep it.
2. **Per-dimension chance multiplier** — a config map of dimension ids (exact, namespace wildcard, or `*`) to a multiplier that scales the total infusion rate in that dimension while preserving Tier ratios, separate from the World Blacklist.
3. **Two more exact-version folders** — `1.21.11` and `26.2`, alongside `1.21.1` and `26.3`. Four jars, four exact manifests, no version ranges ever.

All three ship under one `mod_version` (`2.11.0`) and one config version (`6`).

## User Stories

1. As a modpack author, I want to disable an Ability by id, so that I can remove a specific effect from every future roll without disabling the mod.
2. As a modpack author, I want to disable Abilities by editing JSON and running `/infusedmobs reload`, so that I can tune a pack without operator commands.
3. As a server operator, I want `/infusedmobs ability disable <id>` and `enable <id>`, so that I can change the pool at runtime and have it persisted.
4. As a server operator, I want `/infusedmobs ability list`, so that I can see which Abilities are enabled and disabled before and after a change.
5. As a server operator, I want unknown Ability ids rejected with a clear message, so that a typo never silently changes nothing.
6. As a server operator, I want Ability id tab-completion on the command, so that I do not have to remember ids.
7. As a server operator, I want re-enabling a disabled Ability to restore it to the pool, so that the change is reversible.
8. As a survival player, I want a disabled Ability to never be drawn for any Tier, so that the setting actually removes it from play.
9. As a survival player, I want Rupture split copies to never draw a disabled Ability, so that copies cannot reintroduce it.
10. As a survival player, I want Bequest to never transfer a disabled Ability to a convert, so that the support path cannot reintroduce it.
11. As a server operator, I want `/infusedmobs summon` to still accept a disabled Ability, so that I can stage a specific fight as explicit intent.
12. As a survival player, I want an Infused Mob that already rolled a disabled Ability to keep it, so that a reload does not silently strip power mid-fight.
13. As a survival player, I want that existing Ability to keep firing and keep appearing in the nametag, so that the mob stays consistent with its roll.
14. As a modpack author, I want a config file with no Ability Blacklist to upgrade with an empty list, so that nothing changes for existing installs.
15. As a modpack author, I want malformed or unknown ids dropped with a warning while valid entries are kept, so that one typo does not discard the whole file.
16. As a modpack author, I want disabling many Abilities to shorten draws rather than break them, so that an aggressive pool trim still produces playable mobs.
17. As a modpack author, I want to set the Nether to a higher multiplier, so that the dimension feels more dangerous without changing the overworld.
18. As a modpack author, I want to set a dimension to `0.0`, so that natural infusion stops there while the mod remains active for summon and Bequest.
19. As a modpack author, I want namespace wildcards such as `backrooms:*`, so that a mod's whole dimension family is tunable with one entry.
20. As a modpack author, I want an exact dimension id to win over a wildcard, so that a single dimension can be an exception inside a wildcard rule.
21. As a modpack author, I want `*` as a global default multiplier, so that I can raise or lower the whole mod and then make per-dimension exceptions.
22. As a modpack author, I want the multiplier to scale the infusion *rate* while preserving Tier ratios, so that raising it does not starve Cinder or over-produce Void.
23. As a modpack author, I want a high multiplier to cap total infusion at 100% while keeping the ratios, so that the setting never produces nonsense.
24. As a modpack author, I want out-of-range and non-numeric values clamped with a warning, so that a bad value does not take the server down or silently disable everything.
25. As a modpack author, I want invalid dimension ids dropped with a warning, so that a typo is visible and harmless.
26. As a modpack author, I want the multiplier to apply only to future natural rolls, so that existing Infused Mobs keep their rolls.
27. As a server operator, I want the World Blacklist to still dominate the multiplier, so that "disabled" and "quieter" never conflict.
28. As a server operator, I want `/infusedmobs reload` to apply both new settings without a restart, so that tuning stays fast.
29. As a player on 1.21.11, I want a jar built for exactly 1.21.11, so that I can install the mod on my game version.
30. As a player on 26.2, I want a jar built for exactly 26.2, so that I can install the mod on my game version.
31. As a player, I want each jar to refuse versions it was not built for, so that I never get a confusing half-working install.
32. As a maintainer, I want every jar to declare exactly one game version, so that I never promise an untested minor.
33. As a maintainer, I want the existing manifest guard to cover new folders automatically, so that adding a folder cannot reintroduce a range claim.
34. As a maintainer, I want CI to compile each version folder separately, so that a Shim that breaks one game version fails the build.
35. As a maintainer, I want four Modrinth entries published under one release, each listing exactly one game version, so that discovery works per version without range claims.
36. As a manual tester, I want a smoke checklist entry per version folder, so that every shipped jar is exercised at spawn, ability fire, death and reload.
37. As a guide reader, I want the install and version tables to list exactly four versions, so that I know which jar to download.
38. As a guide reader, I want the Ability Blacklist and multiplier documented with the exact-vs-wildcard precedence and the `0.0` versus World Blacklist distinction, so that the settings are never surprising.
39. As a guide reader, I want the version-difference page to state that gameplay is identical across all four versions, so that I can switch versions without relearning the mod.
40. As a maintainer, I want the Support Policy recorded as "one folder per exact game version, no ranges", so that future me cannot drift back to ranges for a quick download bump.
41. As a player on any supported version, I want Tiers, Abilities, gating, commands and config to behave identically, so that documentation is true everywhere.

## Implementation Decisions

### Config (version 5 → 6)

- Two new fields on the config instance: `disabledAbilities` (list of Ability ids, default empty) and `worldChanceMultipliers` (map of dimension id to multiplier, default empty).
- Both are normalised defensively: trimmed, null/blank dropped, duplicates collapsed preserving first-seen order.
- `disabledAbilities` entries are validated against the live Ability pool at load time (the pool is registered before the config loads) and dropped with one warning per unknown id.
- `worldChanceMultipliers` keys reuse the existing blacklist id validation (exact `namespace:path`, `namespace:*`, `*`); values are clamped to `[0.0, 10.0]`, with NaN falling back to `1.0`; invalid entries are dropped with a warning.
- `backfillFromDefaults` fills both fields for version-5 files so existing installs upgrade silently; `defaults()` keeps both empty.
- Add helpers on the config instance: `isAbilityDisabled(id)` and `chanceMultiplier(worldId)`, with matching precedence exact id → `namespace:*` → `*` → `1.0`.
- Add `withDisabledAbilities(list)` alongside the existing blacklist mutators so the command can persist atomically through the existing swap-instance path.

### Ability Blacklist semantics

- "Disabled" means **never newly acquired** by the mod's automatic paths, not "removed from the world".
- Filter points, and only these:
  - the live random draw (which is also what Rupture split-copy draws use),
  - Bequest's conversion plan, which already receives the config instance.
- Summon deliberately bypasses the list, exactly like the Mob Blacklist, because it is explicit operator intent.
- Existing persisted rolls are untouched: no saved-data rewrite, no live-registry mutation, no nametag refresh, and no re-roll on reload. A `shortcut:` comment records this limit where the filter lives.
- Because the tier ability-count clamp still uses the full pool size, a heavily trimmed pool produces shorter draws rather than config rewrites; re-enabling restores normal counts.
- The draw filter lives behind the existing draw seam: the live entry point reads the config once and merges disabled ids into the exclusion set. The seeded draw core stays pure so deterministic distribution tests need no config bootstrap. No new seam is introduced.

### Commands

- New `/infusedmobs ability disable|enable <id>` and `/infusedmobs ability list`.
- The add/remove matrix reuses the existing pure blacklist edit rule rather than duplicating add/remove logic.
- Unknown ids fail with the same style of message the summon command uses for unknown Ability ids.
- Tab completion is sourced from the live Ability pool.
- Every mutation persists through the existing config swap path; `/infusedmobs help` gains the new subcommand.
- The multiplier is config-file only: no command, no listing format.

### Per-dimension chance multiplier

- Extend the existing pure Tier decision helper to take a multiplier. The caller resolves the dimension id through the platform seam and reads the multiplier from config; the decision helper stays free of Minecraft types.
- Scaling rule: multiply all four configured Tier chances by the factor. If the scaled total exceeds 1.0, renormalise every chance so the total is exactly 1.0, preserving the ratios. A factor of `1.0` reproduces current behaviour exactly.
- Rationale: scaling each Tier independently would starve Cinder at high values and read as a bug; scaling the rate keeps the documented ladder intact.
- The World Blacklist and Gamerule Gate still dominate: a blacklisted or rule-disabled dimension rolls nothing regardless of multiplier. A multiplier of `0.0` only stops natural rolls; summon and Bequest continue to work because the mod is still active.
- Split-copy Cinder stats and Bequest conversions are not chance-driven and are unaffected.
- Dimension lookup is done once per assignment, via the existing platform hook; no new platform method.

### Version support (four exact folders)

- Four Versioned Source Sets: `1.21.1`, `1.21.11`, `26.2`, `26.3`. Each jar declares exactly one game version, and every jar refuses every other version.
- **No ranges, ever**: no `>=`, `<`, `~`, `*`, arrays, or multi-version Modrinth entries for the game version. Java, loader and Fabric API dependency ranges remain as they are; the restriction is specifically the `minecraft` claim.
- `26.2` is a copy of the `26.3` folder: the three Shim files are identical apart from a Javadoc line, so only the Gradle properties, the manifest claim and the Javadoc need editing. It still ships as its own folder and jar rather than sharing the 26.3 jar.
- `1.21.11` is a new Shim blend: `ResourceLocation` identifiers and Fabric gamerule registration from the 1.21.1 adapter, with reasoned spawns, post-mitigation damage and codec-based persistence from the 26.3 adapter. Exact API names are resolved by compiling against 1.21.11; the plan must not assume they are unchanged.
- Build configuration: each folder keeps `version = "<mod_version>+<folder>"` so the Artifact Suffix needs no special handling; `1.21.11` and `1.21.1` compile for Java 21, `26.2` and `26.3` for Java 25, with matching mixin compatibility levels.
- CI gets one build job per folder plus all four jar globs in the aggregate artifact step.
- The existing manifest guard already discovers folders from `settings.gradle` and fails on any manifest claim that differs from that folder's `minecraft_version`. It is the enforcement point for "no ranges" and needs no edit.
- Guests of the Support Policy: replace "two generations, minor versions never chased" with "one folder per exact game version; ranges are never claimed; adding a version adds a folder and its smoke test; retiring a version deletes both". Record the change in a new ADR and reconcile the older multi-project ADR.
- Docs: install and version-difference tables list exactly four versions; the modpack/FAQ pages state play is identical across them.
- Release: `2.11.0` published as four jar entries (`+1.21.1`, `+1.21.11`, `+26.2`, `+26.3`), each Modrinth entry selecting exactly one game version.

### Release scope

- `mod_version` becomes `2.11.0`; changelog gains an Added section for both config features and the two new versions, plus a Changed note for the config version bump.
- No Ability is added or rebalanced; the pool stays at 15 and existing distribution tests keep their expected counts.

## Testing Decisions

- A good test asserts external behaviour through the highest existing seam and needs no Minecraft bootstrap: what a draw can contain, what the config reports after parsing, what a conversion plan hands out, what Tier a roll produces, what the manifest claims. Tests must not assert private loop structure or read source text.
- Seams, all pre-existing:
  - **Draw seam** — the live draw entry point takes the config instance explicitly (new overload) so tests pin the exclusion matrix with an explicit instance; the seeded draw core stays the deterministic source. Prior art: the seeded draw and ability registry tests.
  - **Config seam** — the existing instance-level parse, clamp and backfill path, driven by the test `InstanceBuilder`. Prior art: config parse, clamp and IO tests.
  - **Tier decision seam** — the pure roll-to-Tier helper, extended with a multiplier. Prior art: the existing Tier manager tests.
  - **Conversion plan seam** — the pure Bequest plan, which already receives the config. Prior art: the Bequest effect tests.
  - **Command edit seam** — the pure add/remove matrix reused by the new ability command; handlers stay thin and untested, matching the existing blacklist commands.
  - **Manifest guard** — the existing settings-driven manifest test, which automatically covers new folders.
- Cases to cover:
  - Config: clean v6 file, v5 upgrade, both fields present/absent/null, unknown ability ids dropped, malformed multiplier keys dropped, values clamped at both ends and NaN, duplicates collapsed, no spurious warnings on a clean file.
  - Draw: a disabled Ability never appears across seeds for any Tier; split-copy draws exclude it; unknown disabled ids are harmless; a fully trimmed pool yields a short list, not an exception.
  - Bequest: a disabled Ability is never in a conversion plan; known-but-disabled is treated differently from unknown.
  - Multiplier: factor `1.0` matches the current distribution exactly; `0.0` yields no Tier; `0.5` halves the total; `2.0` doubles it; a large factor caps at 100% with ratios intact; exact beats wildcard; `*` applies as the default; absent dimension is `1.0`; over-budget configured chances behave deterministically.
  - Manifest: four folders, four exact claims, no range operators.
- Smoke testing is manual and per folder, using the existing checklist at spawn, ability fire, death, reload and config upgrade. No smoke pass may be inferred from another version.
- Commands are verified by hand (disable, list, reload, summon with a disabled id) rather than via a command-source test harness, matching current practice.

## Out of Scope

- 1.20.1 support (deliberately dropped; not restored).
- `1.21.9`, `1.21.10`, `26.1`, `26.1.1`, `26.1.2`, and any other additional version folders.
- Any version range, shared multi-version jar, or multi-version Modrinth entry.
- Per-Ability weights or rarity tiers; the Ability pool stays uniform.
- Stripping a disabled Ability from mobs that already rolled it, including persisted-data rewrites or re-rolls.
- A command for the dimension multiplier.
- New Abilities, new TriggerTypes, new custom effects, items, loot, particles or sounds.
- Changing Tier spawn chances, multipliers, or Ability balance.
- A config GUI.
- Download-marketing work such as gallery assets or descriptions.

## Further Notes

- **Why now:** public Modrinth numbers show roughly flat daily downloads (~9/day since launch), with a dip in the last few days that is most likely the `2.10.1` release spike decaying. The version work is justified by discovery and by the two large unreached cohorts (`1.21.11`, `26.2`), not by a regression. Success should be judged on per-version downloads after two weeks, not on the next few days.
- **Cost accepted:** four folders means four builds and four smoke passes every release, four Modrinth entries, and four bug-report surfaces. If that becomes too heavy, retire the oldest version by deleting its folder, CI job and listing rather than by widening a claim.
- **Seam note:** the whole change fits existing seams — one draw entry point, one config instance, one Tier decision helper, one Bequest plan, one command edit matrix, one manifest guard. No new seam is proposed, which keeps the next change cheap to test.
- **Config risk:** version-6 backfill is the most fragile part of the release. A v5 file must load with both new fields defaulted and receive no warnings; a corrupted or unreadable file must retain the existing backup/refusal behaviour.
- **Range risk:** the manifest guard compares the manifest to that folder's `minecraft_version`, so a copied folder whose `minecraft_version` was not updated will pass the guard. Only its own smoke test catches that; do not skip it.

## Comments

### 2026-11-19T13:02:02Z - agent

Closed: all three changes shipped in 2.11.0 as four exact jars with config
version 6, and the codebase is now at 2.11.1. The spec text below is kept as
the original plan; the Ability Blacklist, per-dimension chance multiplier,
`1.21.11` and `26.2` folders, ADR 0007 and the guide updates are all present in
the current tree.
