# Infused Mobs

> **Hostile mobs spawn with occult-infused tiers and randomized abilities — every number configurable via JSON.**

**Infused Mobs** makes every hostile encounter a gamble. Vanilla monsters spawn with one of four occult tiers and draw from a shared pool of 15 abilities — a poison hit here, a speed buff there, a death explosion when you least want one. Infused mobs are common, but their individual effects are kept deliberately weak, and every number is tunable. Structural rules — pool membership, recipient exclusions, death order, placement hazard kinds and blacklist grammar — stay code-defined and documented.

## Tiers

- 🟢 **Cinder** — 20% of hostile spawns · 1 ability · 1× health & XP · green nametag
- 🟡 **Shade** — 10% of hostile spawns · 2 abilities · 2× health & XP · yellow nametag
- 🔴 **Doom** — 5% of hostile spawns · 3 abilities · 3× health & XP · red nametag
- 🟣 **Void** — 2.5% of hostile spawns · 4 abilities · 4× health & XP · purple nametag

Tiers roll as a single uniform decision, so at default settings about **62.5% of hostile mobs stay vanilla**. Abilities range from damage-over-time and passive buffs to death-time splitting and explosions.

## Requirements

- **Fabric Loader 0.19.3+** (**0.20.1+** on 26.4) and **Fabric API**
- Minecraft **1.21.1** or **1.21.11** (Java 21+), or **26.2**, **26.3** or **26.4** (Java 25+) — download the jar for your exact game version (e.g. `infusedmobs-2.12.1+1.21.11.jar`, `infusedmobs-2.12.1+26.4.jar`)
- Install on both client and server

## Installation

1. Install Fabric Loader and Fabric API for your Minecraft version.
2. Download the jar matching your Minecraft version.
3. Place it in your `mods/` folder and launch.
4. The config generates at `config/infusedmobs.json` on first run.

## Full documentation

📖 **[Infused Mobs guide](https://github.com/Hunter1712/infusedmobs/tree/master/docs/guide)** — abilities, commands, configuration, gating, version differences and modpack notes.

## Links

- **Guide / wiki:** https://github.com/Hunter1712/infusedmobs/tree/master/docs/guide
- **Source:** https://github.com/Hunter1712/infusedmobs
- **Issues:** https://github.com/Hunter1712/infusedmobs/issues
- **Changelog:** https://github.com/Hunter1712/infusedmobs/blob/master/CHANGELOG.md
- **Fabric API:** https://modrinth.com/mod/fabric-api

## Licence

**All Rights Reserved** — see the [LICENSE](https://github.com/Hunter1712/infusedmobs/blob/master/LICENSE). Modpack inclusion with credit is permitted; redistribution and derivatives require permission.
