# FAQ & troubleshooting

## Install / launch

**Do I need Fabric API?**
Yes. Install Fabric API for Minecraft 26.4.1 alongside Fabric Loader 0.20.1+.

**The game says I'm missing a dependency.**
Usually a missing or outdated **Fabric API**, or the **wrong jar** for your game version. The supported jar declares its exact game version — `+26.4.1` will not load on any other Minecraft version. See [installation.md](installation.md).

**Why did 1.20.1 support end, and will there be NeoForge?**

1.20.1 never reached full parity with the modern versions — it ran on a legacy damage event that couldn't report shield blocks, so a blocked hit still fired HURT abilities and Siphon/Thorns saw pre-mitigation damage. Maintaining that one-off build alongside the supported version was a lot for a solo developer, so 2.9.2 is the last 1.20.1 jar. (1.21.1–26.4 later froze the same way, at 2.12.1.)

I'm a solo developer, and supporting many version/mod-loader combinations takes real time. NeoForge is on my radar as a possible future loader, but nothing is planned or promised yet.

**Does it work with vanilla clients?**
The supported setup installs the mod on **both client and server**. All logic is server-side, and tier nametags are vanilla custom names, but install the same jar on both sides to match the tested configuration. See [compatibility.md](compatibility.md#client--server).

**Will it break my existing world?**
No. Add or remove it freely; it adds no blocks, items, effects or worldgen. Removing it leaves a harmless `data/infusedmobs/tiers.dat` in the world folder. See [compatibility.md](compatibility.md).

## Gameplay

**Why do some mobs still spawn vanilla?**
By design. At default settings the four tier chances sum to 37.5%, so about **62.5% of hostile mobs stay vanilla**. That's the single-roll model, not a bug — see [tiers.md](tiers.md#how-the-roll-works).

**Why isn't my cow/villager infused?**
Only **hostile (`MONSTER` category)** mobs roll naturally. Animals, villagers and other non-hostiles never do. `/infusedmobs summon` can bypass this for testing.

**A blocked hit still triggered poison/slowness.**
On every supported version a shield block negates **all** HURT abilities — poison, slowness, fire, Siphon, Vitriol and Thorns alike. See [abilities.md](abilities.md).

**Why does the Rupture copy match its parent and not split again?**
By design. Split copies carry their parent's Tier — health multiplier, full health, nametag colour and XP — and draw one Ability with `rupture` and `bequest` excluded so they can never split infinitely. See [abilities.md](abilities.md#rupture).

**Combust didn't break any blocks.**
Correct. Combust is a damage-and-sound effect only — no block damage and no particles. Raise `abilities.combust.explosionPower` (and/or `radiusFactor`) for a bigger radius, not for terrain damage.

**I can't tell which abilities a mob has.**
They're intentionally low-key: TICK buffs show no particles, and HURT abilities only reveal themselves when they hit you. Aim at the mob to see its tag (default hover mode), or use `/infusedmobs nametag on` to always show them.

**Do mobs keep their tier across restart?**
Yes — rolls are persisted by UUID and restored exactly, with no re-roll and no stat stacking. If a mob clearly loses or gains a tier across a restart, please report it (version + steps + expected vs actual).

## Config

**I edited the config but nothing changed.**
Run `/infusedmobs reload`. Ability values are read when they fire, so changes apply to the next hit/tick; spawn chances apply to future first evaluations. Already-judged mobs keep their Tier or plain verdict.

**My config file got rewritten.**
That happens when it's **malformed JSON**, **missing fields**, or has **out-of-range values** — the mod repairs and saves it. A malformed file is backed up as `infusedmobs.json.bak` (or `.bak.1`, `.bak.2`, … if a backup already exists). See [configuration.md](configuration.md#validation-clamping-and-backfill). Check the log for the exact field warnings.

**How do I disable infusion entirely?**
Any of:
- `/gamerule infusedmobs:enabled false` (per world save)
- add the dimension to `worldBlacklist`

While gated, new monsters are judged plain forever, existing powered mobs stop firing, keep their Tier XP, and no nametags are written. Existing mod-written names and boosted health bases remain in entity data.

**How do I disable one Tier?**
Set that Tier's `spawnChance` to `0`. An explicit zero is a real 0% and the Tier never rolls naturally. Setting it back later affects only newly evaluated mobs; already-judged mobs keep their verdict.

**How do I keep only certain mobs vanilla?**
Add them to `mobBlacklist`, via config or `/infusedmobs mob add <entity>`. Namespace wildcards (`spiders:*`) work too but are config-file only. Note this affects **first evaluation** only (mobs already judged keep their verdict) and `/infusedmobs summon` still works. See [configuration.md](configuration.md#mob-blacklist).

**Do modded mobs work?**
Yes — any entity type in the hostile category can roll, and you can blacklist modded ids (`namespace:path`, or `modid:*` wildcards via the config) like any other. `/infusedmobs summon` accepts modded mobs too.

**How do I disable the mod in all of a mod's dimensions?**
Add a namespace wildcard to `worldBlacklist`, e.g. `"backrooms:*"` covers every `backrooms:…` dimension without listing each one. The same entry works via `/infusedmobs world add backrooms:*`. See [configuration.md](configuration.md#world-blacklist).

## Performance & development

**Does it cost performance?**
It's light. Only mobs that actually rolled a **TICK** ability are visited each second; everything else is event-driven. Tracking is cleaned up on death, despawn, chunk unload and server stop.

**Can I add my own abilities or effects?**
No. The ability pool is fixed and uses vanilla effects only. The source is public for reference and transparency under an All Rights Reserved licence — see [LICENSE](../../LICENSE) and [modpack-authors.md](modpack-authors.md).

**How do I report a bug?**
Open an issue on the [GitHub issue tracker](https://github.com/hunter1712/infusedmobs/issues) with: mod version, Minecraft version, steps to reproduce, and what happened vs what you expected. The [smoke checklist](../smoke-checklist.md) is a good template for a full manual pass.

## Known behaviour (not bugs)

- Rupture copies match their parent Tier, spawn at full health, use the parent Tier's colour and XP, and never re-split.
- Nametags use vanilla colour codes (Tier `§a`/`§e`/`§c`/`§5`, ability separator `§7`, mob name `§f`). In `on` mode they're visible without any client mod; the default `hover` mode is drawn by the modded client only under your crosshair. Only the first Ability name keeps the Tier colour; later names are grey.
- Older config files are backfilled on load, preserving your tier settings; the removed shared effect fields are ignored (re-enter them per Ability).
- Corrupted tier data in a save degrades that mob to vanilla instead of failing the world load.
- Upgrading a world saved by an older frozen jar judges old mobs fresh under the new rules; a mob boosted by the old version can have its health multiplier applied again to its already-boosted base.
