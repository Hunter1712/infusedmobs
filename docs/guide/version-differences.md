# Version differences

Infused Mobs ships **five exact Minecraft versions** from one shared code base, with a small version-specific **shim** per version where Mojang/Fabric APIs diverge. From a player's point of view the mod behaves identically on all five — every version reports damage post-mitigation, honours shield blocks, and has the same Tiers, Abilities, gating, commands and config. There are **no player-visible differences**, and no jar claims a version range.

## Requirements

| Requirement | 1.21.1 | 1.21.11 | 26.2 | 26.3 | 26.4 |
|-------------|--------|---------|------|------|------|
| **Java** | 21+ | 21+ | 25+ | 25+ | 25+ |
| **Fabric Loader** | 0.19.3+ | 0.19.3+ | 0.19.3+ | 0.19.3+ | 0.20.1+ |
| **Built against Fabric API** | `0.116.6+1.21.1` | `0.141.6+1.21.11` | `0.161.0+26.2` | `0.162.0+26.3` | `0.169.3+26.4` |
| **Mixin compatibility** | `JAVA_21` | `JAVA_21` | `JAVA_25` | `JAVA_25` | `JAVA_25` |

The Fabric API numbers are what each jar was built and smoke-tested against. Every jar declares `fabric-api: "*"`, so any Fabric API build for your game version works.

## Same everywhere

- Tier chances, multipliers, ability effects, durations, Rupture splitting, Combust falloff, Bequest migration, nametags, commands and the gamerule.
- Single-roll spawn logic and full UUID persistence (mobs keep their roll across reloads).
- Config file name, fields, defaults, clamping and backfill, including the Ability Blacklist and per-dimension chance multiplier.
- `infusedmobs:enabled` gamerule: default `true`, category Mobs, per-world save.
- **Shield blocks negate HURT abilities** on every version, and the damage fed to Siphon and Thorns is post-mitigation on every version.
- The 26.4 Frostbite and Freezing content is not specially handled; it follows the same vanilla rules as any other damage source.

## Internal differences (for the curious)

None of these change gameplay; they exist because the underlying APIs differ.

| Concern | 1.21.1 | 1.21.11 | 26.2 / 26.3 | 26.4 |
|---------|--------|---------|-------------|------|
| Damage event | `AFTER_DAMAGE` (post-mitigation, reports blocked) | `AFTER_DAMAGE` | `AFTER_DAMAGE` | `AFTER_DAMAGE` |
| Gamerule registration | Fabric `GameRuleRegistry` | vanilla `BuiltInRegistries.GAME_RULE` + `GameRule` codec | vanilla `BuiltInRegistries.GAME_RULE` + `GameRule` codec | same, with `BooleanArgument` in place of `BoolArgumentType` |
| Tier persistence | NBT `Factory`/function path | `SavedDataType` + `Codec` (string id) | `SavedDataType` + `Codec` (identifier id) | `SavedDataType` + `Codec` (identifier id) |
| Persisted file | `data/infusedmobs_tiers.dat` | `data/infusedmobs_tiers.dat` | `data/infusedmobs/tiers.dat` | `data/infusedmobs/tiers.dat` |
| Dimension ids | `ResourceLocation` | `Identifier` | `Identifier` | `Identifier` |
| Status effects | `Holder<MobEffect>` | `Holder<MobEffect>` | `Holder<MobEffect>` | `Holder<MobEffect>` |
| Spawn creation | `EntityType#create(level)` | `EntityType#create(level, EntitySpawnReason)` | `EntityType#create(level, EntitySpawnReason)` | `EntityType#create(level, EntitySpawnReason)` |
| Command arguments | `StringArgumentType`, `Commands.LEVEL_GAMEMASTERS` | same | same | `StringArgument`, `CommandPermissionLevels.LEVEL_GAMEMASTERS`; `ResourceArgument.resource` drops the build context |
| Build plugin | `fabric-loom-remap` + Mojang mappings | `fabric-loom-remap` + Mojang mappings | `fabric-loom` (unobfuscated) | `fabric-loom` (unobfuscated) |

The per-version shims are documented as an accepted duplication — there is no preprocessor that would thin them further. Version-divergent command registration crosses the `PlatformHooks` seam (ADR 0008). The architecture decisions are recorded in [docs/adr/](../adr/) and the domain vocabulary in [CONTEXT.md](../../CONTEXT.md).
