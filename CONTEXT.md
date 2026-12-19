# Infused Mobs

A Fabric mod that gives vanilla hostile mobs occult-infused tiers with randomized abilities, configurable via JSON and gated per dimension by world blacklist and per-save gamerule.

## Language

### Infusion

**Infused Mob**:
A hostile Mob that was assigned a Tier and one or more Abilities at spawn.
_Avoid_: Tiered Mob, Infused Entity

**Tier**:
A power level — Cinder (20%, 1 ability, 1× HP/XP, green), Shade (10%, 2, 2×, yellow), Doom (5%, 3, 3×, red) or Void (2.5%, 4, 4×, purple) — that sets spawn chance, ability count and multipliers.
_Avoid_: Level, Rank, Difficulty

**Ability**:
A named power such as Bane or Thorns that an Infused Mob can use. Rupture spawning two Cinder-stat copies is part of the Ability contract.
_Avoid_: Effect, Skill, Power

**Split Copy**:
A Tier-less mob spawned by Rupture on death, carrying Cinder stats and one Ability; it never splits again and neither gives nor receives Bequest.
_Avoid_: Clone, Fragment, Duplicate

**TriggerType**:
The moment an Ability fires: HURT on damage involving an Infused Mob and a player (offensive melee plus mob-owned projectiles, or reactive Thorns when the Infused Mob is damaged), TICK passively each second, or DEATH on death.
_Avoid_: Event Type, Ability Type, Trigger

### Gating

**World Blacklist**:
A config list of dimension ids and namespace wildcards (e.g. `minecraft:overworld`, `backrooms:*`) where infusion is disabled for matching dimensions.
_Avoid_: Dimension Blacklist, World Ban, Blacklisted World

**Mob Blacklist**:
A config list of entity type ids and namespace wildcards (e.g. `minecraft:spider`, `spiders:*`) excluded from natural Tier rolls; the summon command bypasses it as explicit operator intent.
_Avoid_: Entity Blacklist, Mob Ban

**Gamerule Gate**:
A per-save boolean gamerule `infusedmobs:enabled` combined per dimension with the World Blacklist; infusion is active in a dimension only if that dimension matches no blacklist entry (exact or wildcard) and the gamerule is true.
_Avoid_: Enabled Flag, Global Toggle

### Versioning

**Versioned Source Set**:
A per-generation Gradle subproject (`1.21.1`, `1.21.11`, `26.2`, `26.3`, `26.4`) plus `common` that holds shared code; each version compiles `common/src/main/java` plus its own shims and `fabric.mod.json`. The folder is named for the exact game version it builds and is smoke-tested against, and its jar loads only on that version via its `minecraft` predicate.
_Avoid_: Version overlay, Chiseled source set

**Shim**:
A small file duplicated per version where Mojang/Fabric APIs diverge (e.g. `gamerules/ModGameRules.java`, `tier/TierSavedData.java`, `infusedmobs.mixins.json` with `JAVA_21`/`JAVA_25`).
_Avoid_: Version-specific file, Compat layer

**Reference Shim**:
The newest version folder (`26.4`) whose shims and Minecraft API `common/` compiles against, wired in `common/build.gradle`. It only gives `common/` something to compile against; each jar compiles `common/` against its own folder's shims.
_Avoid_: Primary version, Default shim

**Artifact Suffix**:
The `+mc` qualifier appended to `mod_version` for published jars (`2.11.4+1.21.1`, `2.11.4+1.21.11`, `2.11.4+26.2`, `2.11.4+26.3`, `2.11.4+26.4`) so Modrinth channels stay distinct. The qualifier is the exact built game version, which is also the Gradle project name.
_Avoid_: Version suffix, Build suffix

**Release**:
Publishing a single jar for a single **Versioned Source Set**. Bumping `mod_version`, tagging, and smoke-testing are separate acts; a release cycle may **Release** any subset of supported versions, namely those whose code changed since their last **Release**.
_Avoid_: Bump, Tag

**Support Policy**:
Five exact versions are supported today — `1.21.1`, `1.21.11`, `26.2`, `26.3` and `26.4`, one folder each. Ranges are never claimed: adding a version adds a folder and its smoke test, and retiring a version deletes both. 1.20.1 was supported through 2.9.2.
_Avoid_: Supported range, Minor support
