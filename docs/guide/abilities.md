# Abilities

An **Ability** is a named power an Infused Mob can use. Every ability lives in one shared pool, and a mob draws its abilities from that pool based on its Tier's ability count — the only exclusions are fixed and structural: Cinder never draws Bequest, Rupture copies never draw Rupture or Bequest, and Bequest conversions never receive Bequest. A Cinder mob might get a poison hit, a passive speed buff, or a death explosion; a Doom mob draws three from the same pool.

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
- Status-effect Abilities use their **own** configured duration and amplifier (see [configuration.md](configuration.md#per-ability-settings)).
- Numbers are read when the Ability fires, so config changes apply to the next hit without a restart.

| ID | Ability | Outcome |
|----|---------|--------|
| `bane` | **Bane** | Poison for `abilities.bane.durationTicks` (3s default), amplifier `abilities.bane.amplifier` (I default) |
| `chill` | **Chill** | Slowness for its own configured duration/amplifier (3s, I default) |
| `decay` | **Decay** | Wither for its own configured duration/amplifier (3s, I default) |
| `hex` | **Hex** | Weakness for its own configured duration/amplifier (3s, I default) |
| `hellfire` | **Hellfire** | Sets the target on fire for `abilities.hellfire.fireSeconds` (5s default) |
| `siphon` | **Siphon** | Heals the mob for `abilities.siphon.healFraction` (1.0 default) of post-mitigation damage dealt |
| `vitriol` | **Vitriol** | Deals `abilities.vitriol.armorDamage` durability (16 default) to **one random worn armour piece** |
| `thorns` | **Thorns** | Reflects `abilities.thorns.reflectFraction` (15% default) of incoming damage back at the attacking player |

Notes:

- **Siphon** heals the *mob* (not the player), and only when the damage is greater than zero.
- **Vitriol** only affects players. If the victim wears armour, one of the worn pieces (helmet/chestplate/leggings/boots) is chosen uniformly at random and takes the configured damage; with no armour worn, nothing happens and nothing errors.
- **Thorns** works on any incoming player damage, including projectiles; the reflected portion is a fraction of the damage taken and is never itself an ability trigger.

## TICK

TICK abilities apply a **buff to the mob itself** on the shared TICK clock, refreshing every `tickIntervalTicks` (20 ticks = 1 second by default). They have no particles, so you'll only notice them in the mob's behaviour.

| ID | Ability | Outcome |
|----|---------|--------|
| `ward` | **Ward** | Resistance (own duration/amplifier, 3s / I default) |
| `frenzy` | **Frenzy** | Strength (own duration/amplifier, 3s / I default) |
| `wraith` | **Wraith** | Speed (own duration/amplifier, 3s / I default) |
| `blight` | **Blight** | Regeneration (own duration/amplifier, 3s / I default) |

Each Ability has its own `durationTicks` and `amplifier` under `abilities.<id>` (see [configuration.md](configuration.md#per-ability-settings)); the 3-second default outlasts the 1-second refresh, so the buff stays active as long as the mob lives. Only mobs that actually rolled a TICK ability are visited on the shared clock.

## DEATH

DEATH Abilities always fire in the fixed order **Combust → Rupture → Bequest**, whatever order they were rolled in. Copies and converts therefore exist only after the parent's blast, and that blast cannot kill them. A mob killed by a blast still fires its own DEATH Abilities in the same order (dominoes are allowed); a victim with no DEATH Ability fires nothing.

| ID | Ability | Outcome |
|----|---------|--------|
| `combust` | **Combust** | Explodes on death |
| `rupture` | **Rupture** | Splits into `abilities.rupture.copyCount` copies on death (2 default) |
| `bequest` | **Bequest** | Converts nearby vanilla mobs into Cinder allies on death |

### Rupture

When a mob with Rupture dies it spawns **`abilities.rupture.copyCount` copies of itself** (2 by default):

- Each copy **matches its parent's Tier**: it is recorded with the parent Tier, applies the parent Tier's health multiplier once at creation, and spawns at **full health**.
- Each copy gets **exactly one random Ability**, drawn with `rupture`, `bequest` and every Ability-Blacklist id excluded — so a copy can never split again, never draws dead-weight support, and never reintroduces a disabled ability. Any other Ability, including **Combust**, is possible.
- Copies show the **parent Tier's nametag colour** and grant the **parent Tier's XP multiplier**.
- Their split-copy status (including the parent Tier) is persisted **before** they enter the world, so chunk reloads and restarts keep them as copies — they can never be re-rolled into a normal Infused Mob, and restoring never re-applies health. Legacy split records without a Tier decode as Cinder.
- Copies are placed where their body fits: the nearest free spot up to **5 blocks** from the corpse, keeping the corpse's footing when it was grounded and avoiding blocks that damage on contact — fire, soul fire, lava, magma, campfires (incl. soul campfires), powder snow, cactus, sweet berries and wither roses — unless the mob type is immune (fire-family blocks are waived by fire immunity, powder snow by freeze immunity; cactus, sweet berries and wither roses are never waived). If nothing passes, they spawn at the corpse's position, so Rupture still produces copies in cramped or dangerous terrain.
- **If no Ability is eligible for a copy**, Rupture spawns **no copies at all** — a powered mob never has zero Abilities.
- In a blacklisted dimension or with the gamerule off, Rupture spawns **no copies** — the same gate as every other infusion path.

### Combust

When a mob with Combust dies it detonates around itself, before any copies or converts spawn:

- **Radius** = `explosionPower` × `radiusFactor` blocks (8 blocks at the defaults `4.0` × `2.0`).
- **Damage** starts at `baseDamage` (4.0 default) at point-blank and falls off **linearly to `minimumDamage`** (1.0 default) at the rim of the radius.
- It damages **any nearby living entity** except the dying mob itself — this can include the player who killed it and other mobs, including other powered mobs whose own DEATH Abilities then fire.
- It plays an **explosion sound** but causes **no particles and no block damage**. It is not a real explosion.

### Bequest

When a mob with Bequest dies it converts nearby **vanilla** mobs into **Cinder** Infused Mobs:

- Source is the dead mob's own set **minus Bequest itself**, filtered to ids still registered in the Ability pool and enabled on the Ability Blacklist — support is consumed, never inherited, so a sole-Bequest death (or one with no known non-Bequest ids) fizzles.
- Recipients are the nearest **living vanilla hostile (`MONSTER`) mobs** within `abilities.bequest.radius` blocks (8 default) — not already a Tiered mob, not Rupture split copies, not on the Mob Blacklist. Each convert receives exactly one Ability, paired in rolled order; the number of converts is capped by the number of transferable Abilities, nearest first, so once the dead mob's Abilities are exhausted remaining allies stay vanilla.
- Each convert is persisted as a normal Cinder roll, so it keeps its Tier and Ability across chunk reloads and restarts. It becomes Cinder at its **current health fraction** — a damaged ally is not healed to full — and uses the configured Cinder multiplier when it dies.
- Split copies neither give nor receive Bequest.
- Gating is unchanged: blacklisted dimensions and gamerule-off worlds convert nothing.

## The ability pool

| | |
|---|---|
| Total abilities | 15 (8 HURT, 4 TICK, 3 DEATH) |
| Draw | Random, **no duplicates within a mob**, from the whole pool |
| Count | Set by the tier's `abilityCount` (1 / 2 / 3 / 4 by default) |
| Cap | The configured count is clamped to the live pool size (15) |
| Cinder | Never draws `bequest` (a single-Ability support would have nothing to migrate) |

Because the pool mixes all three trigger types, a mob's abilities can be a mix — for example a Doom mob could have one HURT ability, one TICK buff and Combust. A Rupture split copy draws from the same pool but always with `rupture` and `bequest` removed, and its single draw is filtered the same way; Bequest conversions likewise never receive Bequest.

## Ability Blacklist

You can remove specific abilities from **future** rolls without changing the pool size or disabling a mob type. Disable them by id in `disabledAbilities` in the config, or at runtime with `/infusedmobs ability disable <id>`.

A disabled ability is **never newly acquired**:

- natural Tier draws skip it for every Tier;
- Rupture split-copy draws skip it;
- Bequest never migrates it to a convert.

It is not removed from the world:

- `/infusedmobs summon` still accepts it as explicit operator intent, like the Mob Blacklist;
- mobs that already rolled it **keep it**, keep firing it and keep showing it in their nametag — no saved roll is rewritten and no mob is re-rolled when you reload.

Because a Tier only rolls naturally when its `abilityCount` can be filled from the eligible pool, disabling many Abilities can make higher Tiers — or all natural infusion — stop rolling rather than producing undersized mobs. Re-enabling an id restores it to the pool immediately on the next evaluation.

The ability **IDs** above are what you type for `/infusedmobs summon`. See [commands.md](commands.md#infusedmobs-summon) for syntax and tab-completion.
