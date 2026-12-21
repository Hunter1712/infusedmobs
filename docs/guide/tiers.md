# Tiers

A **Tier** is the power level an Infused Mob rolls on its first evaluation. It decides how many Abilities the mob gets, how tough it is, and what colour its nametag is. A mob judged plain stays vanilla.

## The four tiers

| Tier | Colour | Spawn chance | Abilities | Max health | XP reward |
|------|--------|--------------|-----------|------------|-----------|
| **Cinder** | §aGreen | 20% | 1 | 1× | 1× |
| **Shade** | §eYellow | 10% | 2 | 2× | 2× |
| **Doom** | §cRed | 5% | 3 | 3× | 3× |
| **Void** | §5Purple | 2.5% | 4 | 4× | 4× |

At defaults that leaves roughly **62.5% of hostile mobs vanilla** (1 − 0.2 − 0.1 − 0.05 − 0.025) — infusion is a sprinkle, not the texture of the game. Cinder carries no stat boost at all (vanilla health, vanilla XP); its one ability is the whole difference, and every number above is configurable — see [configuration.md](configuration.md).

Spawn chance, ability count, health multiplier and XP multiplier are the four per-tier tunables. Their defaults live in one place in the code and flow into the config, so the table above is always the config's default state.

## How the roll works

All four chances are resolved in a **single uniform roll** in `[0, 1)`:

| Roll range | Result |
|------------|--------|
| `[0.0, 0.025)` | **Void** |
| `[0.025, 0.075)` | **Doom** |
| `[0.075, 0.175)` | **Shade** |
| `[0.175, 0.375)` | **Cinder** |
| `[0.375, 1.0)` | nothing — vanilla |

Because the intervals are disjoint and sized exactly by each Tier's configured chance, the **effective share of each Tier equals its configured chance** (2.5% / 5% / 10% / 20% at defaults). There is no second roll and no chance of an "empty" tier slot.

If your configured chances add up to more than 100%, the intervals are **proportionally renormalised** to total exactly 100%, keeping the same shares between Tiers. No Tier is truncated or dropped.

> The single-roll rule lives in its own unit-tested class; see [docs/adr/](../adr/) for the surrounding architecture.

## Which Tiers can roll

A Tier only rolls naturally when its configured `abilityCount` can actually be filled from the Abilities available to it:

- Cinder draws with **Bequest excluded** (a lone support Ability would have nothing to migrate).
- Shade, Doom and Void draw from the whole pool.
- The **Ability Blacklist** removes disabled ids from both pools.

A Tier that cannot fill its count is skipped entirely — it takes no share of the roll. With one eligible Ability, only Cinder can roll naturally; with none, no natural infusion happens at all and the mob is judged plain. This is why disabling many Abilities makes infusion rarer instead of producing undersized Tiers.

### Per-dimension chance multiplier

`worldChanceMultipliers` in the config scales every interval above by the same factor, so the Tier ratios never change:

- `0.5` halves the total rate (defaults become 1.25% / 2.5% / 5% / 10%, leaving 81.25% vanilla); `2.0` doubles it.
- If the scaled total would pass 100%, the intervals are proportionally renormalised to fill exactly 100% with the ratios intact, over the eligible Tiers only.
- `0.0` rolls nothing naturally in that dimension, while `/infusedmobs summon` and Bequest still work there.
- Exact dimension ids beat `namespace:*`, which beats `*`; an absent dimension uses `1.0`. A blacklisted dimension or the gamerule off still rolls nothing.

See [configuration.md](configuration.md#per-dimension-chance-multiplier) for the JSON shape and validation.

## Which mobs can be infused

- Only mobs in the **`MONSTER` category** — zombies, skeletons, spiders, creepers, and other hostile mobs.
- **Animals, villagers and other non-hostiles are never infused** naturally, and are never evaluated or stamped.
- Mobs on the **Mob Blacklist** are excluded from natural rolls (see [configuration.md](configuration.md#mob-blacklist)).
- Worlds that are blacklisted, or where the gamerule is off, roll nothing at all (see [configuration.md](configuration.md#gating)).
- The `/infusedmobs summon` command **bypasses the category and Mob Blacklist**, so it can tier any summonable mob on demand — see [commands.md](commands.md#infusedmobs-summon).

## When the roll happens, and that it sticks

The Tier is decided at the mob's **first evaluation** — when a monster mob first enters the world — and that verdict is **permanent for the mob's UUID**:

- A successful roll becomes a **powered record** in the per-dimension save file.
- Every non-roll outcome — failed roll, Mob Blacklist match, World Blacklist dimension, or gamerule off — writes an invisible **plain stamp** into the mob's own entity saved data.

Either verdict is permanent. On chunk reloads, world restarts and dimension travel the mob restores the *exact same* outcome — it is never re-rolled, a plain mob never becomes infused later, and stats are never multiplied twice. Tanking a ban or raising a chance affects only newly evaluated mobs.

- **Health** is set to `base max health × health multiplier` on the first roll, and the mob is fully healed. Reloads keep the saved health, so the multiplier is not applied again and damage you dealt is not undone.
- **XP** is the mob's normal reward multiplied by the Tier's XP multiplier, rounded to the nearest whole point. The multiplier is read from the config, so changing a Tier's XP value affects future kills. Already-powered mobs keep their Tier XP even while gated.
- **Abilities** are drawn at random from the shared pool, with no duplicates within one mob (see [abilities.md](abilities.md)). Cinder never draws Bequest; Bequest converts gain exactly one Ability as Cinder (see [abilities.md](abilities.md#bequest)).

Powered records are stored per world in `data/infusedmobs_tiers.dat` (`data/infusedmobs/tiers.dat` on 26.2+). Corrupted or unknown saved data degrades to "vanilla" rather than failing the world load. Live tracking is cleared when the mob dies, despawns, leaves the loaded world, or the server stops. Death and despawn also clear the persisted record; chunk unload and server stop keep it, so reloads restore the same Tier. There is **no entry cap and no pruning** — the store holds only powered records and grows with living powered mobs.

Upgrading a world from 1.21.x to a 26.x version **judges old mobs fresh**: the old cross-version roll import is gone, so mobs with no 26.x record are evaluated anew under current rules. Known rough edge: a mob that was already boosted by the old version can have its health multiplier applied again to its already-boosted base, since boosted and vanilla bases are indistinguishable in entity data.

## Nametags

Each Infused Mob gets a coloured nametag showing its ability names and its vanilla mob name:

```
§aBane§7, Thorns §fZombie
```

- The **Tier colour** starts the tag (green/yellow/red/purple for Cinder/Shade/Doom/Void) and colours the **first** Ability name.
- Later Ability names and the commas after the first are grey.
- The mob's **vanilla name** is white at the end.
- A player-given custom name is never overwritten or stripped.

Nametag visibility is global, via the `nametagMode` config field or `/infusedmobs nametag on|off|hover`: `off` writes no tag, `on` shows it always (vanilla renders it, also on unmodded clients), and `hover` — the default — shows it only under your crosshair, up to 32 blocks away and never through a wall (modded client required). Abilities fire the same in every mode. While gated, no nametag is written or refreshed; an existing mod-written tag is left in place.

**Rupture split copies** (see [abilities.md](abilities.md#rupture)) carry their parent's Tier, so they show the **parent Tier's colour** and grant the parent Tier's XP multiplier.
