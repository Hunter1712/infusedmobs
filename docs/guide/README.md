# Infused Mobs — Guide

**Infused Mobs** is a Fabric mod that turns ordinary hostile mobs into *Infused Mobs*: mobs that spawn with an occult **Tier** and a random set of **Abilities**. Every ability comes from one shared pool, so a Cinder zombie, a Shade skeleton and a Doom creeper can each surprise you differently.

This guide is the detailed reference. The one-screen pitch and download links live on the Modrinth and CurseForge project pages.

> **Reusing this guide:** you may copy guide text into modpack docs, wikis or personal notes with credit to *Infused Mobs* / **hunter1712**. The mod's code, assets and jar are **All Rights Reserved** — see [LICENSE](../../LICENSE).

## 60-second quickstart

1. Install **Fabric Loader 0.20.1+**.
2. Install **[Fabric API](https://modrinth.com/mod/fabric-api)** for Minecraft 26.4.1.
3. Drop the `+26.4.1` jar into your `mods/` folder.
4. Launch. The mod generates `config/infusedmobs.json` on first run.
5. Hostile mobs now spawn infused. Tier nametags default to **hover** — they appear only under your crosshair (up to 32 blocks, never through walls). Set `nametagMode` to `"on"`/`"off"`/`"hover"` or run `/infusedmobs nametag on|off|hover` to change that.

One exact Minecraft version is supported at a time — currently **26.4.1** (Java 25+), jar `infusedmobs-<mod>+26.4.1.jar`. Older versions are frozen at mod `2.12.1` and unsupported.

Full details in [installation.md](installation.md) and [compatibility.md](compatibility.md).

## Pages

| Page | What it covers |
|------|----------------|
| [Installation](installation.md) | Loader/API requirements, picking the right jar, client vs server, first run |
| [Tiers](tiers.md) | Cinder / Shade / Doom / Void, spawn odds, stat multipliers, nametags |
| [Abilities](abilities.md) | HURT / TICK / DEATH tables, exact effects, shield rules, Rupture splitting |
| [Commands](commands.md) | Every `/infusedmobs` subcommand and the gamerule |
| [Configuration](configuration.md) | Every JSON field, defaults, valid ranges, clamping, gating lists |
| [Compatibility](compatibility.md) | Supported versions, dependencies, safe add/remove |
| [Version differences](version-differences.md) | The one supported version and its internal shims (nothing player-visible) |
| [Modpack authors](modpack-authors.md) | Licence terms, launch-time gating, balance defaults |
| [FAQ & troubleshooting](faq.md) | Common questions and known behaviour |

## Elsewhere in this repo

- [CHANGELOG.md](../../CHANGELOG.md) — full version history
- [LICENSE](../../LICENSE) — All Rights Reserved terms (incl. modpack clause)
- [CONTEXT.md](../../CONTEXT.md) — the project's domain vocabulary
- [docs/adr/](../adr/) — architecture decision records (developer-facing)
- [docs/smoke-checklist.md](../smoke-checklist.md) — manual in-game test checklist
