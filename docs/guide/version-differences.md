# Version differences

Infused Mobs supports **one exact Minecraft version at a time** — currently **26.4.1** — from a single root project, with small **shims** where Mojang/Fabric APIs diverge from plain portability. There are no other supported versions to differ from: older versions (1.21.1, 1.21.11, 26.2, 26.3, 26.4) are frozen at mod `2.12.1`, unsupported and never patched again. No jar claims a version range; the shipped jar loads only on 26.4.1.

## Requirements

| Requirement | 26.4.1 |
|-------------|--------|
| **Java** | 25+ |
| **Fabric Loader** | 0.20.1+ |
| **Built against Fabric API** | `0.170.1+26.4.1` |
| **Mixin compatibility** | `JAVA_25` |

The Fabric API number is what the jar was built and smoke-tested against. The jar declares `fabric-api: "*"`, so any Fabric API build for Minecraft 26.4.1 works.

## Behaviour

- Tier chances, multipliers, ability effects, durations, Rupture splitting, Combust falloff, Bequest migration, nametags, commands and the gamerule — one build, one behaviour.
- Single-roll spawn judgement and full UUID persistence (mobs keep their roll across reloads), stored in `data/infusedmobs/tiers.dat`.
- Config file name, fields, defaults, clamping and backfill, including the Ability Blacklist and per-dimension chance multiplier.
- `infusedmobs:enabled` gamerule: default `true`, category Mobs, per-world save.
- **Shield blocks negate HURT abilities**, and the damage fed to Siphon and Thorns is post-mitigation.

## Internal adaptation (for the curious)

Where the 26.x APIs diverge, small shims isolate them (`gamerules/ModGameRules.java`, `tier/TierSavedData.java`, command registration behind the `PlatformHooks` seam — see [docs/adr/0008](../adr/0008-command-registration-behind-the-seam.md)). None of this changes gameplay. The architecture decisions are recorded in [docs/adr/](../adr/) and the domain vocabulary in [CONTEXT.md](../../CONTEXT.md). When the supported version switches, the shims are repointed to the new version's APIs in the same atomic change.
