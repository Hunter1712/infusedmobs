# Infused Mobs

A Fabric mod for Minecraft **26.4.1** that gives vanilla hostile mobs **occult-infused tiers** with randomized abilities — every number configurable via JSON. Structural rules stay code-defined: the 15-Ability pool, recipient exclusions (Cinder never Bequest; split copies never Rupture or Bequest), death order, placement hazards and the blacklist id grammar.

One exact Minecraft version is supported at a time — currently **26.4.1** (Java 25+). New releases ship a single jar for it, `infusedmobs-<mod>+26.4.1.jar`.

Older versions — 1.21.1, 1.21.11, 26.2, 26.3 and 26.4 — are frozen at mod `2.12.1`: their jars stay downloadable below the supported list but are unsupported and will never be patched again. (1.20.1 froze earlier, at 2.9.2.)

## Quick install

1. Install **Fabric Loader 0.20.1+**.
2. Install **[Fabric API](https://modrinth.com/mod/fabric-api)** for Minecraft 26.4.1.
3. Drop the `+26.4.1` jar in your `mods/` folder.
4. Launch — `config/infusedmobs.json` generates on first run.

## Tiers

- **Cinder** — 20% · 1 ability · 1× HP/XP · green
- **Shade** — 10% · 2 abilities · 2× HP/XP · yellow
- **Doom** — 5% · 3 abilities · 3× HP/XP · red
- **Void** — 2.5% · 4 abilities · 4× HP/XP · purple

Tiers roll as a single uniform decision, so the effective shares equal the configured chances and about **62.5% of hostile mobs stay vanilla** at defaults. Tier nametags default to **hover** — shown only under your crosshair, up to 32 blocks away; `nametagMode` / `/infusedmobs nametag on|off|hover` controls them.

## Documentation

📖 **[Read the full guide →](docs/guide/README.md)**

- [Installation](docs/guide/installation.md) · [Tiers](docs/guide/tiers.md) · [Abilities](docs/guide/abilities.md)
- [Commands](docs/guide/commands.md) · [Configuration](docs/guide/configuration.md) · [Compatibility](docs/guide/compatibility.md)
- [Version differences](docs/guide/version-differences.md) · [Modpack authors](docs/guide/modpack-authors.md) · [FAQ](docs/guide/faq.md)

## Building from source

```bash
./gradlew build
```

The jar lands in `build/libs/` (e.g. `build/libs/infusedmobs-2.12.2+26.4.1.jar`). Run Gradle on JDK 25. Build with system Gradle (`gradle build`); the wrapper is kept for contributors without a local install. Tests: `gradle :test`.

## Licence

**All Rights Reserved** — see [LICENSE](LICENSE). Modpack inclusion with credit is permitted; redistribution and derivatives require permission. See the [modpack author guide](docs/guide/modpack-authors.md).

Full version history: [CHANGELOG.md](CHANGELOG.md).
