# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.12.2] - 2026-12-24

### Removed

- **Multi-version support** — exactly one exact Minecraft version is supported at a time (the **Current Version**, `26.4.1` today). Minecraft 1.21.1, 1.21.11, 26.2, 26.3 and 26.4 are frozen at mod `2.12.1`: their jars stay downloadable but are unsupported and will never be patched again. The repository collapses to a single root project building one `+26.4.1` jar; future fixes and features ship only for the Current Version, and switching versions retires the old one atomically. The cutover itself made no gameplay, config-format or saved-data changes; the audit fixes below are the only behaviour deltas since 2.12.1.

### Fixed

- **Audit hardening since 2.12.1** — wrong-typed config sections and lists now salvage per-field instead of resetting the file, and a non-object `worldChanceMultipliers` reads as missing; saved rolls decode per-entry and legacy rolls are adopted across the crash window (the roll attached to the mob wins; the central copy is cleared on dimension change) instead of being lost; nested DEATH abilities are queued and cleaned up (with a per-dispatch budget drained over ticks) instead of being dropped or stranding state. Internal refactors underneath (collapsed Shim copies, single First Evaluation / config-schema / Ability-eligibility / SpawnSequence / InfusionGate / NametagPresentation seams) change no intended behaviour.
- **Blacklist and nametag edges** — removing a World Blacklist entry refreshes nametags immediately, mobs crossing dimensions get their nametag re-presented, `/infusedmobs mob add` refuses non-monster types, and blacklist / chance-multiplier ids require the lowercase resource-id charset. `combust` `minimumDamage` now clamps to `baseDamage`.

## [2.12.1] - 2026-12-21

### Changed

- **Config version 7 → 8: nametag modes** — `showNametags` is replaced by `nametagMode` (`"off"` / `"on"` / `"hover"`), defaulting to `"hover"`: the mod tag is written hidden and drawn by a modded client in vanilla nameplate style only while your crosshair ray (up to 32 blocks, stopped by the first solid block) is on the mob. `"on"` keeps today's always-visible vanilla tags (visible on unmodded clients too); `"off"` writes no tag. A legacy `showNametags: true` migrates to `"on"` and `false` to `"off"`, persisted as version 8; a missing value backfills to `"hover"` and an unknown or wrong-typed value resolves to `"hover"` with a warning. `/infusedmobs nametag [on|off|hover]` sets the mode live (no argument reports it).
- **Gated XP** — already-powered mobs keep their Tier XP multiplier while gated (gamerule off or World Blacklisted dimension); new natural mobs still get a plain verdict, and Ability firing and nametag writes stay stopped.

## [2.12.0] - 2026-12-20

### Changed

- **Config version 6 → 7: per-Ability settings** — every Ability now has its own nested `abilities` section with only its own numbers (status durations/amplifiers, Hellfire fire seconds, Vitriol armour damage, Siphon heal fraction, Thorns reflect fraction, Combust power/radius factor/base/minimum damage, Rupture copy count, Bequest radius), plus global `tickIntervalTicks` (default 20) and `summonRangeBlocks` (default 10). The old shared `hurtEffectDuration`, `hurtEffectAmplifier`, `tickEffectDuration`, `tickEffectAmplifier`, `infernoFireSeconds`, `acidArmorDamage` and `combustExplosionPower` fields are **removed with no auto-migration** — their values are ignored and each Ability starts from its new default. Explicit `spawnChance: 0` now means a literal 0% instead of "missing"; health/XP multipliers floor at 1.0 and Ability counts at 1; wrong-typed and `NaN` numbers take the field default, out-of-rail values clamp to the nearest bound.
- **Vitriol** now damages **one randomly chosen worn armour piece** for a default of **16** durability (was 4 to all four pieces).
- **Judged once, forever** — the first evaluation of a monster mob permanently records either a powered Tiered roll (per-dimension store) or a plain verdict (invisible stamp in the mob's entity saved data). Failed rolls, Mob Blacklist matches, World Blacklisted dimensions and gamerule-off sightings all stamp plain forever; later config, gamerule or blacklist changes affect only newly evaluated mobs. The 50,000-entry cap and plain-outcome pruning are removed.
- **Gate means off** — while gated (gamerule off or World Blacklisted dimension), powered mobs pay vanilla XP and receive no nametag writes or refreshes. Existing mod-written nametags and boosted health bases stay in entity data; player-given names are never touched.
- **Fixed DEATH order** — Combust fires first, then Rupture, then Bequest, regardless of stored roll order, so copies and converts spawn after the blast. Blast victims still fire their own DEATH Abilities (dominoes allowed).
- **Split Copies match their parent** — each Rupture copy carries the parent Tier's health multiplier, spawns at full health, shows the parent Tier's colour, pays the parent Tier's XP, and gets one random Ability (never Rupture or Bequest; blacklist respected). Rupture fizzles when no Ability is eligible. Legacy split records without a Tier decode as Cinder.
- **Tier rolls** now exclude any Tier whose `abilityCount` cannot be filled from the eligible Ability pool; over-100% configured chances are proportionally renormalised over eligible Tiers instead of truncating the common Tier.
- **Safe placement** search reaches up to 5 blocks for both Rupture copies and summon (summon still tries the exact target first and refuses if nothing passes; copies fall back to the corpse position).
- **`/infusedmobs list`** now lists every `MONSTER`-category type that can naturally infuse, regardless of summonability.
- **Config backups** never overwrite an existing backup: the suffix runs `.bak`, `.bak.1`, `.bak.2`, and so on.
- **Documentation** corrected across the guide, README, project description and CONTEXT.md; `docs/agents/review.md` no longer enforces the standing seam rule.

### Removed

- **Legacy cross-version roll import** — the 26.x shims no longer copy 1.21.x roll files on upgrade. Old mobs are judged fresh on first load under current rules; a mob already boosted by the old version can have its health multiplier applied again to its already-boosted base, which is documented.

### Fixed

- **Config wrong-type crash** — text in a numeric field (e.g. `"spawnChance": "high"`) no longer crashes server start; the field takes its default and the rest of the file survives.
- **Gate enforcement at fire time** — turning `infusedmobs:enabled` off or blacklisting a dimension now stops hurt and tick abilities for already-loaded mobs, matching death abilities. A mob carried through a gated dimension into an active one keeps its exact roll instead of re-rolling (which stacked its health multiplier).
- **Summon bypass restored** — `/infusedmobs summon` of a Mob-Blacklisted type keeps its tier and abilities, including after chunk reloads; the Mob Blacklist now gates fresh natural rolls only.
- **`/kill` cleanup** — mobs removed with `/kill` no longer leak their live and saved roll state.
- **Bequest conversion** — converted mobs keep their current health share instead of being healed to full.
- **Saved-roll hygiene** — a mob changing dimension no longer leaves its roll behind in the origin dimension's save; nametag records clear on server stop.
- **Config ceilings** — effect durations, fire seconds, and armor damage now clamp to sane maximums instead of growing without bound.
- **Ungating restores nametags** — turning `infusedmobs:enabled` back on refreshes tags for already-loaded mobs that had restored while gated.
- **Nametag record cleanup** — chunk unload now drops per-mob generated-tag records, so they no longer accumulate for unloaded mobs.
- **Repaired-config message** — now names numbered backups (`.bak.1`, `.bak.2`, …) as well as `.bak`.

## [2.11.4] - 2026-12-15

### Added

- **Minecraft 26.4 support** — a fifth exact jar, `infusedmobs-2.11.4+26.4.jar`, joins 1.21.1, 1.21.11, 26.2 and 26.3. Same Tiers, Abilities, gating, commands and config; the Deep Freeze Frostbite and Freezing content is not specially handled. 26.4 requires Fabric Loader 0.20.1+; the other jars keep 0.19.3+.

### Changed

- **Toolchain** — Fabric Loader 0.20.1, Loom 1.19.7 and Gradle 9.8.0. Internal only.
- **Command registration seam** — version-divergent command nodes (permission level, string arguments, entity argument) now cross `PlatformHooks`, so the shared command tree compiles unchanged for every version. Internal only.

## [2.11.3] - 2026-11-29

### Fixed

- **Warden spawn finalisation** — `/infusedmobs summon` and Rupture split copies now run vanilla `finalizeSpawn` before the mob enters the world. A Warden no longer starts in the digging activity and vanishes within seconds; it keeps the vanilla idle-dig timer (~60 s without a target), and other brain-driven mobs get their spawn-time state seeded too.

## [2.11.2] - 2026-11-29

### Fixed

- **Rupture copy placement** — split copies are no longer placed blindly 1.5 blocks diagonally into a wall and left to suffocate. Each copy now takes the nearest spot where its body fits, keeps the corpse's footing when the corpse was grounded, and avoids fire, lava, magma, campfires, powder snow, cactus, sweet berries and wither roses unless the mob type is immune; both copies fan to opposite sides and still spawn at the corpse's position when nothing passes. `/infusedmobs summon` shares the same search: an already-safe target is kept exactly, an unsafe one is nudged to a free spot with a note in the message, and a fully blocked target is refused.

## [2.11.1] - 2026-11-19

### Changed

- **Internal architecture** — roll decisions, Ability grant rules, blacklist command reporting and config test isolation now sit behind narrower seams. No gameplay, config-format or manifest changes; config version stays 6.

## [2.11.0] - 2026-11-18

### Added

- **Ability Blacklist** — `disabledAbilities` in the config, plus `/infusedmobs ability disable|enable|list`, removes specific Abilities from **future** acquisition without disabling a mob type. Natural Tier draws, Rupture split copies and Bequest migration skip disabled ids; `/infusedmobs summon` still accepts them as explicit operator intent, and mobs that already rolled one keep it, keep firing it and keep their nametag. Unknown ids are dropped with a warning and tab completion lists the live pool.
- **Per-dimension chance multiplier** — `worldChanceMultipliers` scales the total natural infusion rate per dimension while preserving the Tier ratios. Exact ids beat `namespace:*`, which beats `*`; `0.0` stops natural rolls only (summon and Bequest still work), and a factor large enough to pass 100% renormalises to exactly 100%. Out-of-range and non-numeric values clamp or drop with a warning.
- **Minecraft 1.21.11 and 26.2 support** — four jars, four exact manifests, one config version: `2.11.0+1.21.1`, `+1.21.11`, `+26.2` and `+26.3`. Gameplay is identical across them; no jar claims a version range.

### Changed

- **Config version 5 → 6** — old files upgrade automatically on load: `disabledAbilities` and `worldChanceMultipliers` are added empty, with no warnings, and existing tier/effect edits are preserved.
- **Support policy** — one folder per exact game version, ranges never claimed; adding a version adds a folder and its smoke test, retiring one deletes both (ADR 0007).

## [2.10.1] - 2026-11-02

### Fixed

- **Audit fixes** — world restart no longer multiplies max health again (Shade 2×→4×, Doom 3×→9×, Void 4×→16× on reload); unreadable config files are no longer silently overwritten with defaults; chunk unloads no longer leak live tier state; mobs changing dimension now store their roll in the new level; Bequest no longer NPEs on unregistered persisted ability ids; Rupture no longer creates split copies in blacklisted or gamerule-disabled dimensions; hiding nametags no longer clears a mob's custom name; monsters that roll nothing are no longer persisted forever; Infinity/huge multipliers are now clamped by config; 26.3 Thorns duplicate call removed.

## [2.10.0] - 2026-10-30

### Added
- **Void tier** — the fourth Tier (2.5% of hostile spawns, 4 abilities, 4× health/XP, purple nametag) completes the ladder above Doom. Summon it with `/infusedmobs summon void …`; config gains a `void` block with the same four fields as the other tiers, and `abilityCount` is capped at the pool size as before.

### Changed
- **Re-tuned default tiers** — spawn chances 20% / 10% / 5% / 2.5% (Cinder / Shade / Doom / Void) and multipliers 1× / 2× / 3× / 4×: infusion is now a sprinkle of a hostile population rather than its texture, with **about 62.5% of hostile mobs staying vanilla** at defaults (up from 30%). Cinder keeps its single ability but no longer boosts health or XP, so its Rupture copies (and their XP) drop to vanilla figures with it — old configs keep their 2.9.x values.
- **Tier nametags are off by default** — fresh installs and new configs start with `showNametags: false` (abilities still fire; `/infusedmobs nametag on` or the config field shows them). Existing configs keep their current value.
- **Config version 4 → 5** — old files upgrade automatically on load: the missing `void` block is filled from defaults (2.5% / 4 / 4.0 / 4.0) and existing tier/effect edits are preserved.

### Removed
- **Minecraft 1.20.1 support** — 2.9.2 is the last jar for 1.20.1. The repo now ships one project page for 1.21.1 (Java 21+) and 26.3 (Java 25+). This also removes the last gameplay difference between supported versions: 1.20.1's legacy damage event was the only version where a fully-blocked shield hit still fired HURT abilities and Siphon/Thorns saw pre-mitigation damage.

## [2.9.2] - 2026-10-30

### Changed
- **Exact version support** — each jar now declares and loads only the exact Minecraft version it is built and smoke-tested against: 1.20.1, 1.21.1 or 26.3. Players on 1.20.6, 1.21.11, 26.1 or 26.2 must stay on **2.9.1**, the last release that claimed those ranges. Build folders and jars are renamed to match: `infusedmobs-2.9.2+1.20.1.jar`, `+1.21.1.jar`, `+26.3.jar`.

## [2.9.1] - 2026-10-14

### Added
- **Blacklist wildcards** — `worldBlacklist` and `mobBlacklist` entries now accept `namespace:*` (e.g. `backrooms:*` covers every dimension under that namespace — all 72 Backrooms levels in one entry) and `*` (matches everything). `/infusedmobs world add|remove` accepts wildcards; malformed ids (partial patterns like `backrooms:level*`, extra colons, spaces) are rejected at the command and dropped from the config with a warning. No config version change — old files load unchanged.

## [2.9.0] - 2026-10-14

### Added
- **Bequest DEATH ability** — an Infused Mob with Bequest passes its other abilities to nearby living Tiered allies on death (one per heir, nearest first, duplicates slide to the next ally lacking them). Heirs keep their Tier and may overflow its ability count up to the pool cap (15); Rupture split copies neither give nor receive, Cinder never draws Bequest naturally, and `/infusedmobs summon` accepts it for any tier as operator intent.

## [2.8.0] - 2026-09-24

### Added
- **Minecraft 1.20.1 and 1.21.1 support** — one repo now ships all three versions (`2.8.0+1.20.1` / `+1.21.1` / `+26.2`) behind per-version shims; gameplay is identical except shield-block negation, which 1.20.1's legacy damage event cannot report (see the shield note under Changed).
- **Mob Blacklist** — `mobBlacklist` config field (entity type ids, e.g. `minecraft:spider`) excludes types from natural Tier rolls; explicit `/infusedmobs summon` bypasses it as operator intent. Managed at runtime via `/infusedmobs mob add|remove <entity>` and `/infusedmobs mob list` (tab-completes hostile types). Applies on `/infusedmobs reload`, no restart needed.

### Changed
- Internal deepening with no behaviour change: single Infusion seam behind the roll coordinator, live tracking stores the persisted roll with abilities resolved at query time, extracted Combust effect, narrowed platform seam (`spawn` plus `effectToken`), Tier parsing owned by the Tier contract, config pool bound passed in by init.
- Shield docs now scope negation to 1.21.1/26.2 with the 1.20.1 legacy-event carve-out stated outright.

### Fixed
- Bare `/infusedmobs` now shows help (previously did nothing despite help text advertising `/infusedmobs` — show this help).
- **Tier-share correctness fix** — rolls are now a single uniform decision (Doom, then Shade, then Cinder intervals), so effective shares equal the documented contract: 40% Cinder / 20% Shade / 10% Doom with 30% vanilla. Previously sequential independent checks gave ~40% / ~12% / ~4.8% with ~43% vanilla — pack balance now matches the docs. No config change needed; custom spawn chances keep working as interval sizes with rarest first.
- **Thorns honesty fix** — Thorns is now a reactive HURT Ability (fires when the Infused Mob is damaged by a player, reflecting 15% back) instead of a passive TICK no-op with a cross-trigger side-channel. Passive iteration only visits mobs it can actually affect; shield-blocked hits fire nothing on 1.21.1/26.2 (on 1.20.1 the legacy damage event cannot report blocks, so a blocked hit still fires); reflection never re-triggers.
- **Split-copy Cinder parity fix** — Rupture split copies now grant the full documented Cinder experience treatment through the same health/XP path as Tiered rolls (previously Cinder health only, vanilla XP).

## [2.7.1] - 2026-08-02

### Added
- **Gamerule** — `infusedmobs:enabled` (default `true`) fully disables the mod in a world (no tiers, abilities, or nametags; `/infusedmobs summon` refused). Persists in the world save, survives restarts, works in world-creation gamerule screens, and can be set at launch by modpack makers (datapacks / gamerule-modifying mods). Combined with the config settings: the mod is active unless blacklisted **or** `enabled` is off
- **Gamerule registration** — `ModGameRules` registers the rule into `BuiltInRegistries.GAME_RULE` during mod init (26.2 registry-based gamerule system) with null-safe reads that fall back to the rule default when a world save has no stored value

### Removed
- **Announcements scrapped entirely** — the first-encounter chat message ("⚡ DOOM Zombie has: ..."), the `showAnnouncements` config field, the `/infusedmobs announce` command, and the `infusedmobs:announcements` gamerule are all gone. Config version bumped to 3; old configs upgrade automatically (the stale field is ignored)

### Changed
- **`/infusedmobs summon` respects gamerules** — refuses with a clear message when `infusedmobs:enabled` is off (distinct from the blacklist message)
- **`/infusedmobs help`** — documents the gamerule
- **Rupture split copies draw any ability except Rupture** — a copy's random ability can now be anything (including Combust); only Rupture itself is excluded, since it would split forever. Previously all DEATH abilities were filtered out
- **Internal refactor** — sealed persistence model (`Tiered` / `Split` / `Nothing`) in the world save, id-based ability-draw exclusions, single hurt handler with a thorns-damage guard (no reentrancy state), extracted testable command helpers

### Fixed
- **`/infusedmobs summon` persistence** — summoned mobs now save their tier + abilities to the world save; on chunk reload or world restart the exact summon is restored instead of being silently re-rolled
- **Split copies keep their Cinder HP across chunk reloads** — restored copies re-apply the 1.5× health multiplier and 60% spawn health
- **Corrupted saved tier data degrades safely** — an unknown tier value in `infusedmobs_tiers.dat` no longer fails world load; the mob falls back to vanilla (codec reports errors instead of throwing)
- **Config write failures are logged** — silent disk errors when saving `infusedmobs.json` now produce a warning instead of failing invisibly

## [2.7.0] - 2026-08-01

### Added
- **World blacklist** — `worldBlacklist` config field (list of dimension IDs, e.g. `"minecraft:overworld"`). In blacklisted worlds mobs spawn as vanilla — no tiers, no abilities, no nametags. Managed at runtime via `/infusedmobs world add|remove <world>` and `/infusedmobs world list` (with tab-completion of loaded dimension IDs)
- **Announcement toggle** — `showAnnouncements` config field (default `true`) disables the first-encounter chat announcement ("⚡ DOOM Zombie has: ...") while abilities still fire. Toggled via `/infusedmobs announce [on|off]`
- **Config backfill on upgrade** — new fields are backfilled from defaults when loading a pre-2.7.0 config, preserving existing tier/effect settings (prevents announcements silently disabling after upgrade)

### Changed
- **`/infusedmobs summon` respects the blacklist** — refuses to summon in blacklisted worlds with a clear failure message
- **`assignSpecificTier()` returns boolean** — `false` (no modification) when the level is blacklisted, guarding against future callers

### Fixed
- **Gson null blacklist** — a config file missing `worldBlacklist` is accepted and backfilled to empty instead of being rejected
- **`/infusedmobs world add|remove` parse error** — dimension IDs like `minecraft:overworld` failed with "Expected whitespace to end one argument" because the `string()` argument type rejects `:`. Now uses `IdentifierArgument`, so unquoted resource IDs parse correctly (and `overworld` shorthand defaults to `minecraft:overworld`); tab-completion highlighting works too

## [2.6.0] - 2026-07-29

### Added
- **Command tree** — `/infusedmobs` with `help`, `nametag [on|off]`, `list`, `summon <tier> [entity] [abilities]`, `reload` subcommands (gamemaster-level permission)
- **Entity tab-completions** — `/infusedmobs summon` now suggests only MONSTER-category entities
- **Ability tab-completions** — space-separated, prefix-filtered, skips already-picked abilities, trailing-space detection for multi-word suggestions
- **Ability validation with fuzzy matching** — unknown ability IDs show "Did you mean?" suggestions via Levenshtein distance
- **Crosshair spawn** — `/infusedmobs summon` spawns at the block the player is looking at (10-block raycast)
- **`/infusedmobs list`** — lists all hostile mob types that can receive a tier
- **Global nametag toggle** — `showNametags` field in config, toggled via `/infusedmobs nametag`
- **Config reload** — `/infusedmobs reload` re-reads `config/infusedmobs.json` at runtime without restart
- **Projectile HURT trigger** — projectiles fired by infused mobs (arrows, fire charges, etc.) now trigger their HURT abilities
- **`MobTier.colourCode()`** — consolidated colour mapping as single source of truth
- **Random ability fallback** — summoning without abilities draws random ones per tier config

### Changed
- **Ability IDs aligned to display names** — `venom`→`bane`, `freeze`→`chill`, `inferno`→`hellfire`, `acid`→`vitriol`, `fortify`→`ward`, `fury`→`frenzy`, `gust`→`wraith`, `bloom`→`blight` (also renamed `fission`→`rupture` in earlier 2.6.0)
- **Simplified summon syntax** — removed `[pos]` argument; always spawns at crosshair; eliminated command priority conflicts with greedyString
- **Improved input validation** — `parseAbilities` now shows fuzzy-matched "Did you mean?" for unknown IDs
- **`hurt()` → `hurtServer()`** — fixed deprecated method call in Combust and Thorns
- **Removed duplicate `findMob`** — `MobTickTrigger` now uses shared `MobTierManager.findMob`
- **Tier colours consolidated** — all colour lookups go through `MobTier.colourCode()` instead of duplicated switches
- **Removed `/infusedmobs info`** — replaced by nametag toggle and `/infusedmobs list`
- **Ability suggestions use spaces** — comma-separated → space-separated (e.g., `bane thorns`)
- **Cached Gson instances** — `ModConfig` reuses static GSON and GSON_PRETTY instead of creating new ones each read/write
- **Split copy ability draw** — retries if a DEATH ability is drawn, preventing empty-ability split copies

### Fixed
- **Entity default fallback bug** — `BuiltInRegistries.ENTITY_TYPE.getValue()` returns default (PIG) for unknown keys; switched to `getOptional()`
- **Tier re-roll bug** — summon command's tier argument was cosmetic; tier was re-rolled by `assignTier()` until `assignSpecificTier()` was added
- **Stale comments** — AbilityRegistry TICK timer said "2 seconds" (corrected to "1 second"); docs refreshed across README + MODRINTH_DESCRIPTION
- **Tab-completion trailing space** — pressing space after an ability now shows remaining abilities instead of `<abilities>` hint
- **Unused imports** — cleaned up in `MobTickTrigger`, `InfusedMobsCommand` (duplicate ArrayList/List)

## [2.5.0] - 2026-07-27

### Added
- **26 unit tests** (up from 21) — new config validation tests for `abilityCount`, `spawnChance`, null tiers
- **Config validation hardened** — `isValid()` now checks all tier fields; old configs fall back to defaults

### Changed
- **Unified ability pool** — abilities drawn from all trigger types mixed together
  - Cinder: 1 ability, Shade: 2, Doom: 3 (was per-type HURT/TICK/DEATH counts)
- **Spawn rates increased** — Cinder 40%, Shade 20%, Doom 10% (was 10%/5%/2.5%)
- **Debuff pass** — all HURT/TICK effects are level I, 3s duration (was II–III, 5s)
  - Chill no longer hardcoded to level III — uses config amplifier like everything else
- **Version bump to 2.5.0**

### Removed
- `BY_TRIGGER` index (dead code — populated but never read since unified pool)
- Redundant shuffle in `getRandomAbilities`
- Stale metadata (fabric.mod.json still referenced Ember/Surge/Tempest)

### Fixed
- Config validation missing `abilityCount` check — old configs silently got 0 abilities

## [2.4.0] - 2026-07-26

### Added
- **Persistent tier state** (`TierSavedData.java`) — mobs keep their tier (or rolled-nothing state) across world reloads
- **Despawn cleanup** (`EntityRemoveMixin`) — tier tracking cleaned up when mobs despawn, not just on death
- **Immutable collection safety** — codec deserialization wrapped in `HashMap`/`HashSet` to prevent crash

### Fixed
- **Duplicated nametags** — `mob.getName()` was reading previously-set custom names; now uses `getType().getDescription()` for the base entity name
- **Duplicated announcement** — same fix in `MobHurtTrigger` chat message

### Changed
- **No particles on TICK abilities** — status effects on mobs (Strength, Resistance, etc.) no longer show particles
- **Combust quieted** — silent area damage instead of explosion (no particles, no block damage)
- Version bump to 2.4.0

## [2.3.0] - 2026-07-25

### Added
- **Configuration system** (`ModConfig.java`) — JSON-driven config at `config/infusedmobs.json` with:
  - Per-tier overrides (spawn chance, ability counts, health/XP multipliers)
  - HURT/TICK effect durations and amplifiers
  - Inferno fire duration, Acid armor damage, Combust explosion power
  - Auto-generates defaults on first run
- **Unit test suite** (20 tests) — Pure-logic tests for `DamageContext`, `MobTier`, `ModConfig`, `AbilityRegistry`
- **Fission split copies** now receive full Ember-tier stats:
  - 3× health multiplier
  - 1 random HURT ability (no Fission/Combust to prevent infinite recursion)
  - 60% of boosted max health
  - Greyscale nametag

### Changed
- **Performance optimizations**:
  - `MobTickTrigger` now iterates tracked UUIDs (O(tracked)) instead of scanning all entities (O(entities))
  - `AbilityRegistry` pre-indexes abilities by trigger type (`EnumMap`) for O(1) filtering
  - `getRandomAbilities` pre-sizes result list and copies candidate pool to avoid mutating cache
- **Code cleanup**:
  - Removed deprecated `assignSplitAbility()` method
  - Extracted helper methods in `AbilityRegistry` (`registerHurtEffect`, `registerTickEffect`)
  - Extracted announcement/firing logic in `MobHurtTrigger`
  - Extracted `placeCopy()` helper in `SplitEffect`
  - Consolidated nametag building in `MobTierManager` (`setNametag` shared method)
  - Replaced magic numbers with named constants (`SPLIT_HEALTH_FRACTION`, `COPY_COUNT`, `COPY_OFFSET`, `TICK_INTERVAL`, `ARMOR_SLOTS`)
  - Fixed typo "EMBERE" → "EMBER" in test assertions
  - Inlined single-use UUID local in `MobDeathTrigger`
  - Added `MinecraftServer` import in `MobTickTrigger` (removed fully-qualified reference)

### Fixed
- `MobSpawnMixin` flag order: tier assignment now only runs on server level (no behavioral change, just cleaner)

## [2.2.0] - 2026-07-25

### Added
- **Combust** DEATH ability — explodes on death (configurable power)
- **Strict ability spread** — tiers now have fixed HURT/TICK/DEATH counts (Ember 1/0/0, Surge 1/1/0, Tempest 1/1/1)

### Changed
- Renamed project from "MobAbilities" → "Infused Mobs"
- Elemental theme: tiers now Ember/Surge/Tempest (was Necro/...)
- Rebalanced tier spawn chances and multipliers

## [2.1.0] - 2026-07-24

### Changed
- Elemental theme overhaul
- Cleanups and testing tweaks

## [2.0.0] - 2026-07-23

### Changed
- Complete redesign: tier system, balance, naming

## [1.1.0] - 2026-07-22

### Fixed
- Memory leaks, build errors, performance

## [1.0.0] - 2026-07-21

### Added
- Initial release: MobAbilities for MC 26.2