# Configuration

Every number in Infused Mobs — spawn odds, ability counts, stat scaling, effect strength and the gating lists — is driven by one JSON file:

```
config/infusedmobs.json
```

It is generated with defaults on first run. Edit it and run `/infusedmobs reload`, or use the in-game commands (see [commands.md](commands.md)).

Structural rules are **not** configurable: pool membership (the 15 Abilities), recipient exclusions (Cinder never draws Bequest; split copies never draw Rupture or Bequest), the death firing order, placement hazard kinds and search directions, and the blacklist id grammar are code-defined and documented where they apply.

## Default file

```json
{
  "cinder": {
    "spawnChance": 0.2,
    "abilityCount": 1,
    "healthMultiplier": 1.0,
    "xpMultiplier": 1.0
  },
  "shade": {
    "spawnChance": 0.1,
    "abilityCount": 2,
    "healthMultiplier": 2.0,
    "xpMultiplier": 2.0
  },
  "doom": {
    "spawnChance": 0.05,
    "abilityCount": 3,
    "healthMultiplier": 3.0,
    "xpMultiplier": 3.0
  },
  "void": {
    "spawnChance": 0.025,
    "abilityCount": 4,
    "healthMultiplier": 4.0,
    "xpMultiplier": 4.0
  },
  "abilities": {
    "bane": { "durationTicks": 60, "amplifier": 0 },
    "chill": { "durationTicks": 60, "amplifier": 0 },
    "decay": { "durationTicks": 60, "amplifier": 0 },
    "hex": { "durationTicks": 60, "amplifier": 0 },
    "hellfire": { "fireSeconds": 5 },
    "vitriol": { "armorDamage": 16 },
    "siphon": { "healFraction": 1.0 },
    "thorns": { "reflectFraction": 0.15 },
    "ward": { "durationTicks": 60, "amplifier": 0 },
    "frenzy": { "durationTicks": 60, "amplifier": 0 },
    "wraith": { "durationTicks": 60, "amplifier": 0 },
    "blight": { "durationTicks": 60, "amplifier": 0 },
    "rupture": { "copyCount": 2 },
    "combust": {
      "explosionPower": 4.0,
      "radiusFactor": 2.0,
      "baseDamage": 4.0,
      "minimumDamage": 1.0
    },
    "bequest": { "radius": 8.0 }
  },
  "tickIntervalTicks": 20,
  "summonRangeBlocks": 10.0,
  "nametagMode": "hover",
  "worldBlacklist": [],
  "mobBlacklist": [],
  "disabledAbilities": [],
  "worldChanceMultipliers": {},
  "configVersion": 8
}
```

## Per-tier settings

Each of `cinder`, `shade`, `doom` and `void` takes the same four fields.

| Field | Type | Default (Cinder / Shade / Doom / Void) | Valid range |
|-------|------|-------------------------------|-------------|
| `spawnChance` | number | `0.2` / `0.1` / `0.05` / `0.025` | `0 … 1` |
| `abilityCount` | integer | `1` / `2` / `3` / `4` | `1 … 15` (the pool size) |
| `healthMultiplier` | number | `1.0` / `2.0` / `3.0` / `4.0` | `1.0 … 1000.0` |
| `xpMultiplier` | number | `1.0` / `2.0` / `3.0` / `4.0` | `1.0 … 1000.0` |

- `spawnChance` is the tier's **effective** share of hostile spawns (the roll is a single uniform interval — see [tiers.md](tiers.md#how-the-roll-works)). The four don't have to sum to 1; the remainder rolls vanilla. An explicit `0` disables that Tier's natural rolls — it is a real value, not "missing".
- A Tier whose `abilityCount` exceeds the Abilities actually available to it is skipped by natural rolls entirely (see [tiers.md](tiers.md#which-tiers-can-roll)).
- `abilityCount` is capped at the live Ability pool size (15). Cinder draws from the pool with Bequest excluded.
- `healthMultiplier` scales the mob's max health; `xpMultiplier` scales its XP reward. Both are floors: values below `1.0` clamp to `1.0`, so a Tier always remains an upgrade.

## Per-Ability settings

Every Ability has its own section under `abilities`; tuning one never touches another. Sections not listed below don't exist.

| Section | Field | Default | Valid range | Applies to |
|---------|-------|---------|-------------|------------|
| `bane`, `chill`, `decay`, `hex` | `durationTicks` | `60` | `1 … 72000` | That HURT effect |
| `bane`, `chill`, `decay`, `hex` | `amplifier` | `0` | `0 … 5` | That HURT effect |
| `hellfire` | `fireSeconds` | `5` | `1 … 3600` | Hellfire burn time |
| `vitriol` | `armorDamage` | `16` | `1 … 10000` | One random worn armour piece |
| `siphon` | `healFraction` | `1.0` | `0 … 1` | Fraction of damage dealt healed |
| `thorns` | `reflectFraction` | `0.15` | `0 … 1` | Fraction of damage taken reflected |
| `ward`, `frenzy`, `wraith`, `blight` | `durationTicks` | `60` | `1 … 72000` | That TICK effect |
| `ward`, `frenzy`, `wraith`, `blight` | `amplifier` | `0` | `0 … 5` | That TICK effect |
| `rupture` | `copyCount` | `2` | `1 … 16` | Copies spawned on death |
| `combust` | `explosionPower` | `4.0` | `0.5 … 10.0` | Blast power |
| `combust` | `radiusFactor` | `2.0` | `0.1 … 10.0` | Blocks of radius per power |
| `combust` | `baseDamage` | `4.0` | `0 … 1000` | Point-blank damage |
| `combust` | `minimumDamage` | `1.0` | `0 … 1000` | Damage at the rim |
| `bequest` | `radius` | `8.0` | `1 … 100` | Heir-search radius (blocks) |

Notes:

- **Durations are in ticks** — 20 ticks = 1 second, so the default `60` is 3 seconds. (`hellfire.fireSeconds` is the exception and is in seconds.)
- **Amplifiers are zero-based**: `0` = level I, `1` = level II, and so on.
- **Combust** radius is `explosionPower × radiusFactor` blocks (8 by default), and damage falls off linearly from `baseDamage` at point-blank to `minimumDamage` at the rim. Combust still causes no block damage.
- **Rupture** copies are always full health; there is no health-fraction knob.
- **Numbers are never the on/off switch for an Ability** — use `disabledAbilities` below.

## Global settings

| Field | Type | Default | Valid range | Applies to |
|-------|------|---------|-------------|------------|
| `tickIntervalTicks` | integer (ticks) | `20` | `1 … 1200` | Shared TICK clock |
| `summonRangeBlocks` | number (blocks) | `10.0` | `1 … 100` | `/infusedmobs summon` raycast reach |
| `nametagMode` | string | `"hover"` | `"off"` / `"on"` / `"hover"` | Tier nametag visibility (see notes) |
| `worldBlacklist` | list of strings | `[]` | `namespace:path`, `namespace:*`, `*` | Gating (below) |
| `mobBlacklist` | list of strings | `[]` | `namespace:path`, `namespace:*`, `*` | First evaluation (below) |
| `disabledAbilities` | list of strings | `[]` | registered Ability ids | Future acquisition (below) |
| `worldChanceMultipliers` | object | `{}` | dimension id → `0.0 … 10.0` | Infusion rate (below) |
| `configVersion` | integer | `8` | — | Internal; **do not edit** |

Notes:

- `nametagMode` is the same setting toggled by `/infusedmobs nametag` — the command rewrites this field. `"off"` writes no tag, `"on"` writes it always-visible (vanilla renders it, including on unmodded clients), and `"hover"` (the default) writes it hidden so a modded client draws it only under your crosshair, up to 32 blocks away and never through a wall.
- Pre-v8 configs migrate on first load: `showNametags: true` becomes `"on"` and `false` becomes `"off"`, persisted as config version 8. A missing `nametagMode` backfills to `"hover"` silently; an unknown or wrong-typed value resolves to `"hover"` with a warning, keeping the rest of the file.
- `tickIntervalTicks` is the one clock all TICK Abilities share; `20` means once per second.

## Gating

Two controls decide whether the mod is active in a dimension. It is active only when **both** gates are open.

| Gate | Scope | Set by |
|------|-------|--------|
| `infusedmobs:enabled` gamerule | Per world save | `/gamerule`, datapacks, gamerule mods |
| `worldBlacklist` | Per dimension | Config or `/infusedmobs world …` (incl. wildcards) |

The per-dimension decision is:

```
active  ⇔  dimension matches NO worldBlacklist entry (exact or wildcard)  AND  infusedmobs:enabled is true
```

The **World Blacklist dominates**: if a dimension is blacklisted, the gamerule value is irrelevant there.

While gated, the mod is off in every path that matters:

- no new natural Tier rolls — a monster first seen while gated gets a **plain verdict** forever;
- `/infusedmobs summon` is refused;
- HURT, TICK and DEATH Abilities do not fire;
- killed powered mobs still pay their **Tier XP** multiplier;
- no nametag writes or refreshes — reloading a chunk or running `/infusedmobs nametag on` writes nothing there.

Residues while gated, documented honestly:

- an **existing mod-written nametag is not stripped** — it stays until the mod writes a new one or the mob is removed;
- a **player-given custom name is never touched** in any state;
- **boosted health bases remain in entity data** — a powered mob keeps its raised max health while gated; only its rewards and effects pause.

## Judged once

The first evaluation of a monster mob permanently decides it, in or out of a gated dimension:

- a successful roll becomes a persisted powered record in the per-dimension save file;
- every other outcome — failed roll, Mob Blacklist, World Blacklist, gamerule off — writes an invisible **plain stamp** into the mob's own entity saved data.

The stamp travels with the mob across chunks and dimensions and disappears when the mob does. A stamped mob never rolls later, however the settings change. Already-powered mobs keep their roll and resume firing when the gate reopens. Only newly evaluated mobs are affected by later config, gamerule or blacklist edits. There is no entry cap or pruning: powered records are deleted on death or despawn, and chunk unloads keep them.

### World Blacklist

Dimension ids where the mod is disabled, e.g.:

```json
"worldBlacklist": ["minecraft:overworld", "mythic:underworld"]
```

To blacklist a mod's dimensions in bulk, use a **namespace wildcard** — one entry covers every dimension under that namespace:

```json
"worldBlacklist": ["backrooms:*"]
```

- `backrooms:*` disables the mod in every `backrooms:…` dimension (e.g. all 72 Backrooms levels) without listing each one.
- `*` alone matches every dimension — equivalent to disabling the mod globally. Prefer the `infusedmobs:enabled` gamerule for per-save control; use `*` only when you want it off everywhere the config applies.
- Only trailing wildcards are supported: `backrooms:*` works, partial patterns like `backrooms:level*` do not and are dropped with a warning.

### Mob Blacklist

Entity type ids that are judged plain on **first evaluation** only.

```json
"mobBlacklist": ["minecraft:spider", "spiders:polymerized_spider"]
```

- A blacklisted type's fresh spawn is stamped plain forever, so removing the entry later only affects newly spawned spiders.
- An already-powered mob of a blacklisted type restores and keeps firing — the list never rewrites existing rolls.
- Explicit `/infusedmobs summon` **bypasses** this list.

The same wildcard shapes work here (`spiders:*` covers every type under that namespace), set via the config file.

Both lists accept vanilla or modded ids. Entries are trimmed, blanks are dropped, duplicates are collapsed (first occurrence kept), and ids that aren't shaped `namespace:path`, `namespace:*` or `*` — including partial patterns (`backrooms:level*`), extra colons (`a:b:c`), entries with spaces, and anything outside the lowercase resource-id charset (letters `a–z`, digits, `_`, `-`, `.` in the namespace, also `/` in the path; e.g. `Minecraft:Overworld` or `minecraft:overworld!` can never match a real id) — are dropped with a warning. Matching is case-sensitive, so uppercase entries are always refused rather than saved inert.

## Ability Blacklist

Ability ids excluded from **future acquisition**. A disabled ability is never drawn by a natural Tier roll, a Rupture split copy or a Bequest conversion.

```json
"disabledAbilities": ["combust", "thorns"]
```

- Ids are the bare ability ids from [abilities.md](abilities.md) (`bane`, `thorns`, `rupture`, …), **not** `namespace:path` resource ids.
- `/infusedmobs summon` **bypasses** this list — explicit operator intent can still summon a disabled ability.
- **Non-retroactive**: mobs that already rolled a disabled ability keep it, keep firing it and keep it in their nametag. Reloading never rewrites or re-rolls an existing mob.
- Disabling Abilities can make a Tier ineligible for natural rolls when its `abilityCount` can no longer be filled (see [tiers.md](tiers.md#which-tiers-can-roll)).
- Entries are trimmed, blanks dropped, duplicates collapsed, and unknown ids dropped with a warning — one typo does not discard the rest of the list.
- Manage it at runtime with `/infusedmobs ability disable|enable|list`; both commands persist immediately.

## Per-dimension chance multiplier

`worldChanceMultipliers` scales the **total** infusion rate in a dimension without changing the Tier ratios:

```json
"worldChanceMultipliers": {
  "minecraft:overworld": 0.5,
  "minecraft:the_nether": 2.0,
  "twilightforest:*": 0.0
}
```

- The multiplier scales every eligible Tier chance together: their intervals shrink or grow by the same factor, so the shares between Cinder, Shade, Doom and Void stay as configured.
- `1.0` (or an absent dimension) is exactly today's rate and distribution.
- `0.5` halves the total rate, `2.0` doubles it. Above `1 / total-chance` the intervals are **proportionally renormalised to exactly 100%** with the ratios intact, so very large factors cannot overflow the roll.
- `0.0` stops **natural** rolls in that dimension only. The mod stays active there: `/infusedmobs summon` and Bequest conversions still work. This is the difference from the World Blacklist, which disables every path.
- Precedence: an exact dimension id wins over a `namespace:*` wildcard, which wins over the global `*` key, which falls back to `1.0`.
- The World Blacklist and Gamerule Gate still dominate — a blacklisted dimension or a disabled gamerule rolls nothing at any multiplier.
- Changes apply on the next roll after `/infusedmobs reload`. Existing Infused Mobs and persisted rolls are untouched, and Rupture split-copy stats and Bequest conversions are unaffected because they are not chance-driven.
- Values are clamped into `0.0 … 10.0`; non-numeric values and malformed dimension ids are dropped with a warning.

## Validation, clamping and backfill

On load (at startup and on `/infusedmobs reload`) the config is **repaired rather than discarded**:

1. **Malformed JSON** (unparseable) → the file is moved to `infusedmobs.json.bak` and a fresh default file is written; an existing backup is never overwritten, so the next one becomes `infusedmobs.json.bak.1`, then `.bak.2`, and so on. A non-object root (a bare array, number or string instead of a JSON object) takes this same backup path. A file that cannot be read (I/O error) is left untouched and defaults are used in memory; config-changing commands will not write to disk until a load succeeds.
2. **Valid JSON** → every out-of-range value is **clamped to its nearest bound**, with one warning per fix in the log. For example:
   - `spawnChance` above `1` clamps to `1.0`; a negative value clamps to `0.0`; missing, `NaN` or a wrong type falls back to that tier's default chance. An explicit `0` stays `0` and disables that Tier.
   - `abilityCount` clamps into `1 … 15`.
   - multipliers below `1.0` clamp to `1.0`; above `1000` (including infinity) clamp to `1000`.
   - per-Ability numbers clamp to their own rails (see the tables above); `tickIntervalTicks` to `1 … 1200`, `summonRangeBlocks` to `1 … 100`.
   - A number written with the wrong type (for example `"spawnChance": "high"`) reads as missing and takes that field's default; the rest of the file is kept.
   - A whole section or list written with the wrong type (for example `"cinder": 42`, `"abilities": "oops"` or `"worldBlacklist": "minecraft:overworld"`) also reads as missing and takes that field's default — one mistyped section never discards the rest of the file. Only unparseable JSON and non-object roots (see 1 above) replace the whole file.
   - malformed blacklist ids are dropped (anything not shaped `namespace:path`, `namespace:*` or `*` in the lowercase resource-id charset).
   - `disabledAbilities` ids not registered in the live Ability pool are dropped with a warning; valid ids are kept.
   - `worldChanceMultipliers` drops malformed dimension ids and non-numeric values, clamps each value into `0.0 … 10.0`, and treats `NaN` as the neutral `1.0`.
3. **Missing fields** (e.g. an older config) are **backfilled from defaults**, so your existing tier edits survive an upgrade. Unknown or removed fields (such as the old shared `hurtEffectDuration` / `tickEffectDuration` fields and `showAnnouncements`) are ignored.

If anything was repaired, the corrected file is **written back to disk**. A valid, in-range, current-version config is left untouched.

> This corrects a common misconception: it isn't only malformed JSON that gets rewritten. A config missing newer fields, or holding any out-of-range value, is normalised and saved. See `configVersion` in the file — `8` is current, and older versions are backfilled.

`configVersion` is internal bookkeeping (`v1` = 2.6.0, `v2` = 2.7.0 added `worldBlacklist`, `v3` = announcements removed, `v4` = 2.8.0 added `mobBlacklist`, `v5` = 2.10.0 added the `void` tier, `v6` = 2.11.0 added `disabledAbilities` and `worldChanceMultipliers`, `v7` = 2.12.0 added nested `abilities` sections and the global `tickIntervalTicks` / `summonRangeBlocks`, `v8` = current, replaced `showNametags` with `nametagMode`). Leave it alone.

**Upgrading from v6 or earlier:** the shared `hurtEffectDuration`, `hurtEffectAmplifier`, `tickEffectDuration`, `tickEffectAmplifier`, `infernoFireSeconds`, `acidArmorDamage` and `combustExplosionPower` fields are **not migrated**. Their values are ignored; every Ability starts from its own default. Re-enter any custom effects under the matching `abilities` section.

## Reloading

- `/infusedmobs reload` re-reads the file and refreshes nametags — no restart needed.
- Ability effect values are read **at fire time**, so duration/amplifier changes apply to the next hit or tick.
- World Blacklist and gamerule changes stop abilities (hurt, tick, and death) from firing right away, including for already-loaded mobs, and stop nametag writes while gated (already-powered mobs keep their Tier XP).
- Mob Blacklist changes apply to future evaluations only; already-judged mobs keep their verdict.
- Ability Blacklist changes apply to future draws; already-rolled mobs keep their ability.
- Tier spawn chances apply to future evaluations; already-judged mobs keep their persisted roll or plain stamp.
