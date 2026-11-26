# Abilities

An **Ability** is a named power an Infused Mob can use. Every ability lives in one shared pool, and a mob draws its abilities from that pool based only on its Tier's ability count — there are no per-tier restricted lists. A Cinder mob might get a poison hit, a passive speed buff, or a death explosion; a Doom mob draws three from the same pool.

There are **15 abilities** across three **TriggerTypes**:

| TriggerType | Fires when… |
|---------|-------------|
| **HURT** | damage is exchanged between an Infused Mob and a player |
| **TICK** | passively, every second, while the mob is alive |
| **DEATH** | the mob dies |

## HURT

HURT covers two directions in one event:

- **Offensive** abilities fire when an **Infused Mob damages a player** — a melee hit or a projectile the mob fired (arrow, fire charge, trident, etc.).
- **Reactive** Thorns fires when an **Infused Mob is damaged by a player**.

Rules that apply to all HURT abilities:

- **Players only.** Mob-vs-mob hits never trigger abilities.
- **A shield block negates every HURT ability** on every supported version — a fully-blocked hit fires none of them, Thorns included.
- **Thorns reflection never re-triggers abilities** — the reflected damage uses a distinct damage type, so two Thorns mobs can't ping-pong forever.
- Effect-based abilities use the configured HURT duration and amplifier (see [configuration.md](configuration.md)).

| ID | Ability | Outcome |
|----|---------|--------|
| `bane` | **Bane** | Poison I for the configured HURT duration (3s default) |
| `chill` | **Chill** | Slowness I for the configured HURT duration |
| `decay` | **Decay** | Wither I for the configured HURT duration |
| `hex` | **Hex** | Weakness I for the configured HURT duration |
| `hellfire` | **Hellfire** | Sets the target on fire for `infernoFireSeconds` (5s default) |
| `siphon` | **Siphon** | The mob heals for the damage it dealt |
| `vitriol` | **Vitriol** | Deals `acidArmorDamage` durability (4 default) to every worn armour piece |
| `thorns` | **Thorns** | Reflects **15%** of incoming damage back at the attacking player |

Notes:

- **Hellfire's config field is named `infernoFireSeconds`** for historical reasons; it is the fire duration, not a separate ability.
- **Siphon** heals the *mob* (not the player) by the damage dealt, and only when the damage is greater than zero.
- **Vitriol** only affects players, and damages all four armour slots by the same amount.
- **Thorns** works on any incoming player damage, including projectiles; the reflected portion is 15% of the damage taken and is never itself an ability trigger.

## TICK

TICK abilities apply a **buff to the mob itself**, refreshing every second. They have no particles, so you'll only notice them in the mob's behaviour.

| ID | Ability | Outcome |
|----|---------|--------|
| `ward` | **Ward** | Resistance I |
| `frenzy` | **Frenzy** | Strength I |
| `wraith` | **Wraith** | Speed I |
| `blight` | **Blight** | Regeneration I |

Duration and amplifier are configurable (`tickEffectDuration`, `tickEffectAmplifier`); the 3-second default means the buff is always active as long as the mob lives. Only mobs that actually rolled a TICK ability are processed each second.

## DEATH

| ID | Ability | Outcome |
|----|---------|--------|
| `rupture` | **Rupture** | Splits into 2 copies on death |
| `combust` | **Combust** | Explodes on death |
| `bequest` | **Bequest** | Converts nearby vanilla mobs into Cinder allies on death |

### Rupture

When a mob with Rupture dies it spawns **2 copies of itself**:

- Each copy has **Cinder stats** — vanilla max health at the Cinder 1.0× multiplier — but starts at **60% of it**.
- Each copy gets **1 random ability**, drawn with `rupture`, `bequest` and every Ability-Blacklist id excluded — so a copy can never split again, never draws dead-weight support, and never reintroduces a disabled ability. Any other ability, including **Combust**, is possible.
- Copies show a **grey nametag** with no Tier colour, and grant the **Cinder XP multiplier** (vanilla at defaults).
- Their split-copy status is persisted **before** they enter the world, so chunk reloads and restarts keep them as copies — they can never be re-rolled into a normal Infused Mob.
- Copies are placed where their body fits: the nearest free spot to the corpse, starting from the same diagonals as before, then a wider ring, keeping the corpse's footing and avoiding blocks that damage on contact — fire, soul fire, lava, magma, campfires, powder snow, cactus, sweet berries and wither roses — unless the mob type is immune. If nothing passes, they spawn at the corpse's position, so Rupture always produces two copies.
- In a blacklisted dimension or with the gamerule off, Rupture spawns **no copies** — the same gate as every other infusion path.

### Combust

When a mob with Combust dies it detonates around itself:

- **Radius** = `combustExplosionPower` × 2 blocks (8 blocks at the default power of `4.0`).
- **Damage** starts at 4.0 at point-blank and falls off **linearly to a minimum of 1.0** at the rim of the radius.
- It damages **any nearby living entity** except the dying mob itself — this can include the player who killed it and other mobs.
- It plays an **explosion sound** but causes **no particles and no block damage**. It is not a real explosion.

### Bequest

When a mob with Bequest dies it converts nearby **vanilla** mobs into **Cinder** Infused Mobs:

- Source is the dead mob's own set **minus Bequest itself**, filtered to ids still registered in the Ability pool and enabled on the Ability Blacklist — support is consumed, never inherited, so a sole-Bequest death (or one with no known non-Bequest ids) fizzles.
- Recipients are the nearest **living vanilla hostile mobs** within **8 blocks** — not already an Infused Mob, not Rupture split copies, not on the Mob Blacklist. Each convert receives exactly one Ability, paired in rolled order; once the dead mob's abilities are exhausted, remaining allies stay vanilla.
- Each convert is persisted as a normal Cinder roll, so it keeps its Tier and Ability across chunk reloads and restarts. Its stats use the configured Cinder multiplier (1.0× at defaults).
- Gating is unchanged: blacklisted dimensions and gamerule-off worlds convert nothing.

## The ability pool

| | |
|---|---|
| Total abilities | 15 (8 HURT, 4 TICK, 3 DEATH) |
| Draw | Random, **no duplicates within a mob**, from the whole pool |
| Count | Set by the tier's `abilityCount` (1 / 2 / 3 / 4 by default) |
| Cap | The configured count is clamped to the live pool size (15) |
| Cinder | Never draws `bequest` (a single-Ability support would have nothing to migrate) |

Because the pool mixes all three trigger types, a mob's abilities can be a mix — for example a Doom mob could have one HURT ability, one TICK buff and Combust. A Rupture copy draws from the same pool but always with `rupture` and `bequest` removed, and its single draw is filtered the same way.

## Ability Blacklist

You can remove specific abilities from **future** rolls without changing the pool size or disabling a mob type. Disable them by id in `disabledAbilities` in the config, or at runtime with `/infusedmobs ability disable <id>`.

A disabled ability is **never newly acquired**:

- natural Tier draws skip it for every Tier;
- Rupture split-copy draws skip it;
- Bequest never migrates it to a convert.

It is not removed from the world:

- `/infusedmobs summon` still accepts it as explicit operator intent, like the Mob Blacklist;
- mobs that already rolled it **keep it**, keep firing it and keep showing it in their nametag — no saved roll is rewritten and no mob is re-rolled when you reload.

Because `abilityCount` is still clamped to the full pool size, disabling many abilities makes draws **shorter** rather than failing. Re-enabling an id restores it to the pool immediately on the next roll.

The ability **IDs** above are what you type for `/infusedmobs summon`. See [commands.md](commands.md#infusedmobs-summon) for syntax and tab-completion.
