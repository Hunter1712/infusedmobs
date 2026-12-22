# Commands

All `/infusedmobs` subcommands require **gamemaster permission (operator level 2)**. Bare `/infusedmobs` prints the same help as `/infusedmobs help`.

| Command | What it does |
|---------|--------------|
| `/infusedmobs help` | List every subcommand |
| `/infusedmobs nametag [on\|off\|hover]` | Show or set the tier-nametag mode (persisted to config) |
| `/infusedmobs world add\|remove <world>` | Add/remove a dimension (or `namespace:*` wildcard) on the **World Blacklist** |
| `/infusedmobs world list` | Show the World Blacklist |
| `/infusedmobs mob add\|remove <entity>` | Add/remove a type on the **Mob Blacklist** |
| `/infusedmobs mob list` | Show the Mob Blacklist |
| `/infusedmobs ability disable\|enable <id>` | Add/remove an Ability on the **Ability Blacklist** |
| `/infusedmobs ability list` | Show every Ability and whether it is enabled |
| `/infusedmobs list` | List monster types eligible for natural infusion |
| `/infusedmobs summon <tier> [entity] [abilities]` | Spawn an Infused Mob at your crosshair |
| `/infusedmobs reload` | Re-read `config/infusedmobs.json` from disk |
| `/gamerule infusedmobs:enabled [true\|false]` | Enable/disable the mod in the current world |

---

## `/infusedmobs nametag [on|off|hover]`

Sets the tier-nametag mode **globally** and persists the choice to `nametagMode` in the config. With no argument it just reports the current mode. Changing it instantly refreshes every loaded Infused Mob — except in gated dimensions, where nothing is written or stripped.

- `on` shows tags always, rendered by vanilla (including on unmodded clients).
- `hover` (the default) shows a tag only while your crosshair is on the mob, up to 32 blocks away and never through a wall. This needs a modded client; unmodded clients see no tag in hover mode.
- `off` hides all tier tags. Abilities **still fire** — you simply can't see the tag.
- This is the same setting as the config field `nametagMode`; use whichever you prefer.

## `/infusedmobs world add|remove <world>` and `world list`

Manages the **World Blacklist** — dimensions where the mod is disabled: no new rolls or summon, no Ability firing and no nametag writes; already-powered mobs keep their Tier XP. In a blacklisted dimension, mobs spawn vanilla (no tiers, abilities or nametags) and `/infusedmobs summon` is refused.

- `<world>` is a dimension id such as `minecraft:overworld` or `minecraft:the_nether`. The `minecraft:` namespace may be omitted (`overworld` = `minecraft:overworld`).
- To blacklist a mod's dimensions in bulk, pass a **namespace wildcard** such as `backrooms:*` — it matches every dimension under that namespace. `/infusedmobs world add backrooms:*` is equivalent to adding the config entry `"backrooms:*"`.
- Tab-completion offers the dimension you're standing in plus every loaded dimension.
- Changes are persisted to `worldBlacklist` in the config immediately. Running `world` or `world list` with an empty list reports that the mod is active everywhere.

## `/infusedmobs mob add|remove <entity>` and `mob list`

Manages the **Mob Blacklist** — entity types excluded from *natural* infusion. Blacklisted types always spawn vanilla.

- `<entity>` is an entity type id such as `minecraft:spider`; tab-completion offers infusable hostile types. Namespace wildcards (`spiders:*`) are config-file only — the command accepts exact ids.
- `mob add` refuses non-monster types (such as a villager): natural infusion only ever evaluates monster-category types, so a blacklist entry for one could never take effect. `mob remove` accepts any type, so stale entries can still be cleared.
- **`/infusedmobs summon` bypasses this list** — it is explicit operator intent, so you can still summon a blacklisted type as an Infused Mob.
- Changes are persisted to `mobBlacklist` in the config immediately. No restart is needed. Like the World Blacklist, this applies on first evaluation only: mobs already judged keep their verdict and keep firing, and newly spawned mobs of that type are judged plain forever.

## `/infusedmobs ability disable|enable <id>` and `ability list`

Manages the **Ability Blacklist** — abilities that future rolls may not draw.

- `<id>` is a bare ability id such as `combust` or `thorns`; tab-completion offers every registered ability.
- `disable` stops the ability being **newly acquired** by natural rolls, Rupture split-copy draws and Bequest migration. `enable` puts it back.
- **`/infusedmobs summon` bypasses this list** — explicit operator intent can still summon a disabled ability.
- **Non-retroactive**: mobs that already rolled the ability keep it, keep firing it and keep their nametag. Removed only from future draws.
- An unknown id is rejected with a "did you mean" hint; the list is unchanged.
- Changes are persisted to `disabledAbilities` in the config immediately and also work through `/infusedmobs reload` after hand-editing.
- `ability list` shows every ability, green (enabled) or red (disabled).

## `/infusedmobs list`

Lists all **monster-category mob types** — the natural-roll candidates, regardless of whether they can be summoned — including types that cannot be summoned, and before the Mob Blacklist is applied. Use it to see what's eligible before deciding what to blacklist. Mob-blacklist tab-completion stays limited to summonable types because that command's argument requires them.

## `/infusedmobs reload`

Re-reads `config/infusedmobs.json` from disk and refreshes nametags, with **no restart**. Use it after hand-editing the config. Effect durations, amplifiers, blacklists and multipliers all take effect on the next relevant event.

> Reloading a **valid, in-range** config doesn't rewrite the file. If the file is missing fields or has out-of-range values, the corrected version is written back — see [configuration.md](configuration.md#validation-clamping-and-backfill).

---

## `/infusedmobs summon <tier> [entity] [abilities]`

Spawns an Infused Mob at the block you're looking at (up to `summonRangeBlocks` away, 10 blocks by default; console callers spawn at their position).

| Argument | Required? | Notes |
|----------|-----------|-------|
| `<tier>` | Yes | `cinder`, `shade`, `doom` or `void` (case-insensitive) |
| `[entity]` | No | Any summonable entity type that is a Mob; defaults to `zombie` |
| `[abilities]` | No | Space-separated ability IDs, e.g. `bane thorns` |

Rules:

- **Abilities require an entity argument.** Type `/infusedmobs summon doom zombie bane thorns`, not `/infusedmobs summon doom bane thorns`.
- If you omit `[abilities]`, the mob draws random abilities for its tier (1/2/3/4 by default), respecting the Ability Blacklist and the recipient exclusions, and filling with `min(count, eligible)`.
- Explicit Ability IDs **bypass the Ability Blacklist, recipient exclusions and Tier ability count** as operator intent.
- Ability IDs are tab-completed and fuzzy-checked. A typo produces an **unknown ID** error with a "did you mean" hint and the valid ID list — nothing is spawned.
- Summon **bypasses the Mob Blacklist and the MONSTER-category restriction**, so you can tier any summonable mob, including passive ones. Non-mob entities are rejected.
- Summon **refuses** in a blacklisted dimension or when `infusedmobs:enabled` is `false`, with a distinct message telling you which gate is closed.
- **Placement is checked.** If the target spot is blocked or inside a contact-hazard block, the mob is nudged to the nearest free spot up to **5 blocks** away and the message notes the adjustment; if nothing passes, the command refuses and nothing spawns. An already-safe target is used exactly as given. Hazard kinds and waivers are code-defined (see [abilities.md](abilities.md#rupture)).
- The result is persisted exactly as chosen: the mob keeps the tier and ability set you gave it across chunk reloads and restarts — it is never re-rolled.

Examples:

```mcfunction
/infusedmobs summon cinder
/infusedmobs summon shade skeleton
/infusedmobs summon doom zombie bane thorns siphon
```

The valid ability IDs are listed in [abilities.md](abilities.md).

---

## Gamerule: `infusedmobs:enabled`

The mod ships one gamerule for per-world control at launch:

| Gamerule | Default | Category | Persists |
|----------|---------|----------|----------|
| `infusedmobs:enabled` | `true` | Mobs | In the world save |

When set to `false`, the mod is **disabled in that world**: mobs spawn vanilla (new monster mobs are judged plain forever), existing powered mobs stop firing Abilities, no nametags are written or refreshed, and `/infusedmobs summon` is refused. Existing mod-written nametags are left in place, player-given names are never touched, and boosted health bases stay in entity data — see [configuration.md](configuration.md#gating).

```mcfunction
/gamerule infusedmobs:enabled false
```

The gamerule is combined with the World Blacklist: the mod is active in a dimension only if that dimension is **not blacklisted** *and* the gamerule is on. The blacklist dominates. It persists across restarts and can be set by datapacks or gamerule-modifying mods at pack launch. See [configuration.md](configuration.md#gating) for the full decision logic.
