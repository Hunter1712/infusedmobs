# Configuration

Everything about Infused Mobs — spawn odds, ability counts, stat scaling, effect strength and the gating lists — is driven by one JSON file:

```
config/infusedmobs.json
```

It is generated with defaults on first run. Edit it and run `/infusedmobs reload`, or use the in-game commands (see [commands.md](commands.md)).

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
  "hurtEffectDuration": 60,
  "hurtEffectAmplifier": 0,
  "tickEffectDuration": 60,
  "tickEffectAmplifier": 0,
  "infernoFireSeconds": 5,
  "acidArmorDamage": 4,
  "combustExplosionPower": 4.0,
  "showNametags": false,
  "worldBlacklist": [],
  "mobBlacklist": [],
  "disabledAbilities": [],
  "worldChanceMultipliers": {},
  "configVersion": 6
}
```

## Per-tier settings

Each of `cinder`, `shade`, `doom` and `void` takes the same four fields.

| Field | Type | Default (Cinder / Shade / Doom / Void) | Valid range |
|-------|------|-------------------------------|-------------|
| `spawnChance` | number | `0.2` / `0.1` / `0.05` / `0.025` | `(0, 1]` |
| `abilityCount` | integer | `1` / `2` / `3` / `4` | `1 … 15` (the pool size) |
| `healthMultiplier` | number | `1.0` / `2.0` / `3.0` / `4.0` | `1.0 … 1000.0` |
| `xpMultiplier` | number | `1.0` / `2.0` / `3.0` / `4.0` | `1.0 … 1000.0` |

- `spawnChance` is the tier's **effective** share of hostile spawns (the roll is a single uniform interval — see [tiers.md](tiers.md#how-the-roll-works)). The four don't have to sum to 1; the remainder rolls vanilla.
- `abilityCount` is capped at the live ability pool size (15). It controls how many abilities the tier draws; there is no per-tier ability selection except Cinder never drawing Bequest.
- `healthMultiplier` scales the mob's max health; `xpMultiplier` scales its XP reward.

## Global settings

| Field | Type | Default | Valid range | Applies to |
|-------|------|---------|-------------|------------|
| `hurtEffectDuration` | integer (ticks) | `60` | `1 … 72000` | Bane, Chill, Decay, Hex |
| `hurtEffectAmplifier` | integer | `0` | `0 … 5` | Bane, Chill, Decay, Hex |
| `tickEffectDuration` | integer (ticks) | `60` | `1 … 72000` | Ward, Frenzy, Wraith, Blight |
| `tickEffectAmplifier` | integer | `0` | `0 … 5` | Ward, Frenzy, Wraith, Blight |
| `infernoFireSeconds` | integer (seconds) | `5` | `1 … 3600` | Hellfire |
| `acidArmorDamage` | integer | `4` | `1 … 10000` | Vitriol |
| `combustExplosionPower` | number | `4.0` | `0.5 … 10.0` | Combust |
| `showNametags` | boolean | `false` | `true`/`false` | Tier nametag visibility |
| `worldBlacklist` | list of strings | `[]` | `namespace:path`, `namespace:*`, `*` | Gating (below) |
| `mobBlacklist` | list of strings | `[]` | `namespace:path`, `namespace:*`, `*` | Gating (below) |
| `disabledAbilities` | list of strings | `[]` | registered Ability ids | Future rolls (below) |
| `worldChanceMultipliers` | object | `{}` | dimension id → `0.0 … 10.0` | Infusion rate (below) |
| `configVersion` | integer | `6` | — | Internal; **do not edit** |

Notes:

- **Durations are in ticks** — 20 ticks = 1 second, so the default `60` is 3 seconds. (`infernoFireSeconds` is the exception and is in seconds.)
- **Amplifiers are zero-based**: `0` = level I, `1` = level II, and so on.
- `infernoFireSeconds` keeps the name of the old ability spelling; it sets **Hellfire**'s burn time.
- `combustExplosionPower` controls the Combust radius (`power × 2` blocks) and its damage. `4.0` matches TNT's power; `0.5` is a small pop, `10` is huge. Combust still causes no block damage.
- `showNametags` is the same setting toggled by `/infusedmobs nametag` — the command rewrites this field.

## Gating

Three independent controls decide whether a mob is infused. A mob is infused only when **all** applicable gates are open.

| Gate | Scope | Set by |
|------|-------|--------|
| `infusedmobs:enabled` gamerule | Per world save | `/gamerule`, datapacks, gamerule mods |
| `worldBlacklist` | Per dimension | Config or `/infusedmobs world …` (incl. wildcards) |
| `mobBlacklist` | Per entity type | Config, or `/infusedmobs mob …` (exact ids; wildcards via config) |

The per-dimension decision is:

```
active  ⇔  dimension matches NO worldBlacklist entry (exact or wildcard)  AND  infusedmobs:enabled is true
```

The **World Blacklist dominates**: if a dimension is blacklisted, the gamerule value is irrelevant there. In an inactive dimension, mobs spawn vanilla and `/infusedmobs summon` is refused.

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

Entity type ids excluded from **natural** infusion. Explicit `/infusedmobs summon` **bypasses** this list.

```json
"mobBlacklist": ["minecraft:spider", "spiders:polymerized_spider"]
```

The same wildcard shapes work here (`spiders:*` covers every type under that namespace), set via the config file.

Both lists accept vanilla or modded ids. Entries are trimmed, blanks are dropped, duplicates are collapsed (first occurrence kept), and ids that aren't shaped `namespace:path`, `namespace:*` or `*` — including partial patterns (`backrooms:level*`), extra colons (`a:b:c`) and entries with spaces — are dropped with a warning.

## Ability Blacklist

Ability ids excluded from **future acquisition**. A disabled ability is never drawn by a natural Tier roll, a Rupture split copy or a Bequest conversion.

```json
"disabledAbilities": ["combust", "thorns"]
```

- Ids are the bare ability ids from [abilities.md](abilities.md) (`bane`, `thorns`, `rupture`, …), **not** `namespace:path` resource ids.
- `/infusedmobs summon` **bypasses** this list — explicit operator intent can still summon a disabled ability.
- **Non-retroactive**: mobs that already rolled a disabled ability keep it, keep firing it and keep it in their nametag. Reloading never rewrites or re-rolls an existing mob.
- Entries are trimmed, blanks dropped, duplicates collapsed, and unknown ids dropped with a warning — one typo does not discard the rest of the list.
- Because each Tier's `abilityCount` still clamps to the full pool size, disabling many abilities makes draws shorter rather than raising an error.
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

- The multiplier scales every Tier chance together: all four intervals shrink or grow by the same factor, so the shares between Cinder, Shade, Doom and Void stay as configured.
- `1.0` (or an absent dimension) is exactly today's rate and distribution.
- `0.5` halves the total rate, `2.0` doubles it. Above `1 / total-chance` the intervals are **renormalised to exactly 100%** with the ratios intact, so very large factors cannot overflow the roll.
- `0.0` stops **natural** rolls in that dimension only. The mod stays active there: `/infusedmobs summon` and Bequest conversions still work. This is the difference from the World Blacklist, which disables every path.
- Precedence: an exact dimension id wins over a `namespace:*` wildcard, which wins over the global `*` key, which falls back to `1.0`.
- The World Blacklist and Gamerule Gate still dominate — a blacklisted dimension or a disabled gamerule rolls nothing at any multiplier.
- Changes apply on the next roll after `/infusedmobs reload`. Existing Infused Mobs and persisted rolls are untouched, and Rupture split-copy stats and Bequest conversions are unaffected because they are not chance-driven.
- Values are clamped into `0.0 … 10.0`; non-numeric values and malformed dimension ids are dropped with a warning.

## Validation, clamping and backfill

On load (at startup and on `/infusedmobs reload`) the config is **repaired rather than discarded**:

1. **Malformed JSON** (unparseable) → the file is moved to `infusedmobs.json.bak` and a fresh default file is written. A file that cannot be read (I/O error) is left untouched and defaults are used in memory; config-changing commands will not write to disk until a load succeeds.
2. **Valid JSON** → every out-of-range value is **clamped to its nearest bound**, with one warning per fix in the log. For example:
   - `spawnChance` above `1` clamps to `1.0`; zero, negative or `NaN` falls back to that tier's default chance (the open lower bound has no nearest value).
   - `abilityCount` clamps into `1 … 15`.
   - multipliers below `1.0` clamp to `1.0`; above `1000` (including infinity) clamp to `1000`.
   - `combustExplosionPower` clamps into `0.5 … 10`; effect durations clamp to `1 … 72000` ticks, `infernoFireSeconds` to `1 … 3600`, and `acidArmorDamage` to `1 … 10000`, so one extra zero cannot make an effect permanent.
   - A number written with the wrong type (for example `"spawnChance": "high"`) reads as missing and takes that field's default; the rest of the file is kept.
   - malformed blacklist ids are dropped (anything not shaped `namespace:path`, `namespace:*` or `*`).
   - `disabledAbilities` ids not registered in the live Ability pool are dropped with a warning; valid ids are kept.
   - `worldChanceMultipliers` drops malformed dimension ids and non-numeric values, clamps each value into `0.0 … 10.0`, and treats `NaN` as the neutral `1.0`.
3. **Missing fields** (e.g. an older config) are **backfilled from defaults**, so your existing tier/effect edits survive an upgrade. Unknown or removed fields (such as `showAnnouncements` from older versions) are ignored.

If anything was repaired, the corrected file is **written back to disk**. A valid, in-range, current-version config is left untouched.

> This corrects a common misconception: it isn't only malformed JSON that gets rewritten. A config missing newer fields, or holding any out-of-range value, is normalised and saved. See `configVersion` in the file — `6` is current, and older versions are backfilled.

`configVersion` is internal bookkeeping (`v1` = 2.6.0, `v2` = 2.7.0 added `worldBlacklist`, `v3` = announcements removed, `v4` = 2.8.0 added `mobBlacklist`, `v5` = 2.10.0 added the `void` tier, `v6` = 2.11.0, current in 2.11.4, added `disabledAbilities` and `worldChanceMultipliers`). Leave it alone.

## Reloading

- `/infusedmobs reload` re-reads the file and refreshes nametags — no restart needed.
- Ability effect values are read **at fire time**, so duration/amplifier changes apply to the next hit or tick.
- World Blacklist and gamerule changes stop abilities (hurt, tick, and death) from firing right away, including for already-loaded mobs. Mob Blacklist changes apply to future natural rolls; already-rolled mobs keep their tier until they die.
- Ability Blacklist changes apply to future draws; already-rolled mobs keep their ability.
- Tier spawn chances apply to future rolls; already-assigned mobs keep their persisted roll.
