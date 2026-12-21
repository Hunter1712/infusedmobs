# Installation

## Requirements

| Requirement | Version |
|-------------|---------|
| **Fabric Loader** | 0.19.3 or newer (0.20.1 or newer on 26.4) |
| **Fabric API** | Any build matching your Minecraft version |
| **Java** | 21+ on 1.21.1 / 1.21.11 · 25+ on 26.2 / 26.3 / 26.4 |
| **Side** | Install on **both client and server** |

You must install [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api) first. Infused Mobs has no other dependencies and adds no custom blocks, items, effects or world generation.

> The mod builds against Fabric API `0.116.6+1.21.1`, `0.141.6+1.21.11`, `0.161.0+26.2`, `0.162.0+26.3` and `0.169.3+26.4`, but declares `fabric-api: "*"` — any Fabric API build for your game version works, and you do **not** need to match those exact numbers.

## Steps

1. **Install Fabric Loader 0.19.3+** (0.20.1+ on 26.4) for your Minecraft version.
2. **Install Fabric API** for that same Minecraft version.
3. **Download the jar for your game version** from the single project page:

   | Minecraft | Download |
   |-----------|----------|
   | 1.21.1 | `infusedmobs-2.12.1+1.21.1.jar` |
   | 1.21.11 | `infusedmobs-2.12.1+1.21.11.jar` |
   | 26.2 | `infusedmobs-2.12.1+26.2.jar` |
   | 26.3 | `infusedmobs-2.12.1+26.3.jar` |
   | 26.4 | `infusedmobs-2.12.1+26.4.jar` |

   Each jar loads **only** on the exact Minecraft version it was built and smoke-tested against. Downloading the wrong jar is the most common install mistake.

4. **Drop the jar into your `mods/` folder.**
   - Singleplayer: `.minecraft/mods/`
   - Server: the server's `mods/` folder
5. **Launch the game.** Infused Mobs writes `config/infusedmobs.json` on first run and logs `InfusedMobs initializing...` to the console.

> New in 2.12.1: nametag modes (config version 8) — `showNametags` becomes `nametagMode` (`"off"`/`"on"`/`"hover"`, default `"hover"`: tags under your crosshair only); a legacy `showNametags` migrates `true` to `"on"` and `false` to `"off"`; already-powered mobs keep their Tier XP while gated. New in 2.12.0: per-Ability config sections (config version 7) and reworked infusion rules — judged-once mobs, gate-off nametag writes, fixed DEATH order, parent-matching split copies and 5-block safe placement. Old shared effect fields are not migrated, so re-enter them under `abilities` (see [configuration.md](configuration.md#validation-clamping-and-backfill)). New in 2.11.4: a jar for **26.4** joins the set, and jars now exist for 1.21.11, 26.2, 26.3 and 26.4 alongside 1.21.1. New in 2.11.0 (and still current): an **Ability Blacklist** and a per-dimension **chance multiplier** are configurable without a restart (see [configuration.md](configuration.md)). New in 2.10.0: a fourth tier (**Void**) joins Cinder, Shade and Doom, and tier nametags started hidden by default — they never appeared for players before, and existing configs keep their current `showNametags` value. Old configs gain the `void` tier block automatically on first load (see [configuration.md](configuration.md#validation-clamping-and-backfill)).

## Client vs server

The mod is required on the **server** — all tier rolling, abilities, persistence and gating run server-side. Install the same jar on the **client** as well for the supported setup (the project declares `environment: "*"` and ships on both sides).

Infused mobs' tier nametags are set as vanilla custom names, so they are sent to all nearby players. In the default `hover` mode the name is written hidden and only a modded client draws it (under your crosshair); in `on` mode vanilla draws it everywhere, including for unmodded clients.

## First run

- A config file is generated at `config/infusedmobs.json` in your game/server directory.
- The gamerule `infusedmobs:enabled` defaults to `true` in every world.
- Existing worlds pick up the mod immediately on next load — no world reset required.

## Updating

Replace the old jar with the new one for your version. Your config is preserved: fields added in newer versions are **backfilled from defaults**, and out-of-range values are clamped, so tier settings you edited survive upgrades. The version-7 rework replaced the old shared effect fields with nested per-Ability sections and does **not** migrate those old values — re-enter custom effect settings under `abilities`. See [configuration.md](configuration.md#validation-clamping-and-backfill).

## Uninstalling

Remove the jar. Any infused mobs simply stop being tracked; vanilla behaviour resumes. The per-world file `data/infusedmobs_tiers.dat` (`data/infusedmobs/tiers.dat` on 26.2+) is left behind (it is harmless and unread without the mod) and can be deleted to reclaim the space.

## Troubleshooting install problems

See [faq.md](faq.md). If the game reports a missing dependency, the usual cause is a missing/old **Fabric API**, or the **wrong `+<mc>` jar** for your game version.
