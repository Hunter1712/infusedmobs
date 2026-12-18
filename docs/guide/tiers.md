# Tiers

A **Tier** is the power level an Infused Mob rolls at spawn. It decides how many Abilities the mob gets, how tough it is, and what colour its nametag is. A mob that rolls no Tier stays vanilla.

## The four tiers

| Tier | Colour | Spawn chance | Abilities | Max health | XP reward |
|------|--------|--------------|-----------|------------|-----------|
| **Cinder** | §aGreen | 20% | 1 | 1× | 1× |
| **Shade** | §eYellow | 10% | 2 | 2× | 2× |
| **Doom** | §cRed | 5% | 3 | 3× | 3× |
| **Void** | §5Purple | 2.5% | 4 | 4× | 4× |

At defaults that leaves roughly **62.5% of hostile mobs vanilla** (1 − 0.2 − 0.1 − 0.05 − 0.025) — infusion is a sprinkle, not the texture of the game. Cinder carries no stat boost at all (vanilla health, vanilla XP); its one ability is the whole difference, and everything above is configurable — see [configuration.md](configuration.md).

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

Because the intervals are disjoint and sized exactly by each tier's configured chance, the **effective share of each tier equals its configured chance** (2.5% / 5% / 10% / 20% at defaults). There is no second roll and no chance of an "empty" tier slot.

The tiers are checked **rarest first** (Void, then Doom, then Shade, then Cinder). If your configured chances add up to more than 100%, this means the *common* tier is truncated first — the rare tier is never the one you lose.

> The single-roll rule lives in its own unit-tested class; see [docs/adr/](../adr/) for the surrounding architecture.

### Per-dimension chance multiplier

`worldChanceMultipliers` in the config scales every interval above by the same factor, so the Tier ratios never change:

- `0.5` halves the total rate (defaults become 1.25% / 2.5% / 5% / 10%, leaving 81.25% vanilla); `2.0` doubles it.
- If the scaled total would pass 100%, the intervals are renormalised to fill exactly 100% with the ratios intact.
- `0.0` rolls nothing naturally in that dimension, while `/infusedmobs summon` and Bequest still work there.
- Exact dimension ids beat `namespace:*`, which beats `*`; an absent dimension uses `1.0`. A blacklisted dimension or the gamerule off still rolls nothing.

See [configuration.md](configuration.md#per-dimension-chance-multiplier) for the JSON shape and validation.

## Which mobs can be infused

- Only mobs in the **`MONSTER` category** — zombies, skeletons, spiders, creepers, and other hostile mobs.
- **Animals, villagers and other non-hostiles are never infused** naturally.
- Mobs on the **Mob Blacklist** are excluded from natural rolls (see [configuration.md](configuration.md#mob-blacklist)).
- Worlds that are blacklisted, or where the gamerule is off, roll nothing at all (see [configuration.md](configuration.md#gating)).
- The `/infusedmobs summon` command **bypasses the category and Mob Blacklist**, so it can tier any mob on demand — see [commands.md](commands.md#infusedmobs-summon).

## When the roll happens, and that it sticks

The Tier is decided when the mob first enters the world, then **persisted by the mob's UUID**. On chunk reloads and world restarts the mob restores the *exact same* Tier and ability set — it is never re-rolled, and stats are never multiplied twice.

- **Health** is set to `base max health × health multiplier` on the first roll, and the mob is fully healed. Reloads keep the saved health, so the multiplier is not applied again and damage you dealt is not undone.
- **XP** is the mob's normal reward multiplied by the tier's XP multiplier, rounded to the nearest whole point. The multiplier is read from the config, so changing a tier's XP value affects future kills.
- **Abilities** are drawn at random from the shared pool, with no duplicates within one mob (see [abilities.md](abilities.md)). Cinder never draws Bequest; Bequest converts gain exactly one Ability as Cinder (see [abilities.md](abilities.md#bequest)).

Persistence is stored per world in `data/infusedmobs_tiers.dat` (`data/infusedmobs/tiers.dat` on 26.2+). Corrupted or unknown saved data degrades to "vanilla" rather than failing the world load. Live tracking is cleared when the mob dies, despawns, leaves the loaded world, or the server stops. Death and despawn also clear the persisted roll; chunk unload and server stop keep it, so reloads restore the same Tier. Empty rolls are saved too, and they are pruned first when the saved-roll store reaches its safety cap. Real rolls are never dropped — the store simply grows past the cap — so a tiered mob can never re-roll and stack its health multiplier on reload.

## Nametags

Each Infused Mob gets a coloured nametag showing its ability names and its vanilla mob name:

```
§aBane§7, Thorns §fZombie
```

- The **tier colour** starts the tag (green/yellow/red/purple for Cinder/Shade/Doom/Void).
- Ability names follow in the tier colour, separated by grey commas.
- The mob's **vanilla name** is white at the end.

Nametags can be hidden globally with the `showNametags` config field or `/infusedmobs nametag off` — abilities still fire, you just don't see the tag. See [commands.md](commands.md#infusedmobs-nametag-onoff).

**Rupture split copies** (see [abilities.md](abilities.md#rupture)) are not a Tier: they carry Cinder *stats* but show a **grey** nametag with no tier colour.
