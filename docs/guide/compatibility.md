# Compatibility

## Supported versions

One project page ships five supported versions. Download the jar whose `+<mc>` suffix matches your game version.

| Mod loader | Minecraft | Java | Fabric API (built against) | Jar |
|------------|-----------|------|----------------------------|-----|
| Fabric | 1.21.1 | 21+ | `0.116.6+1.21.1` | `infusedmobs-<mod>+1.21.1.jar` |
| Fabric | 1.21.11 | 21+ | `0.141.6+1.21.11` | `infusedmobs-<mod>+1.21.11.jar` |
| Fabric | 26.2 | 25+ | `0.161.0+26.2` | `infusedmobs-<mod>+26.2.jar` |
| Fabric | 26.3 | 25+ | `0.162.0+26.3` | `infusedmobs-<mod>+26.3.jar` |
| Fabric | 26.4 | 25+ | `0.169.3+26.4` | `infusedmobs-<mod>+26.4.jar` |

**Support policy:** one folder per exact game version — ranges are never claimed. Adding a version adds a folder and its smoke test; retiring a version deletes both. 1.20.1 was supported through 2.9.2 and is dropped from 2.10.0 onward.

The Fabric API numbers are the versions the mod was **built and tested against**. The mod declares `fabric-api: "*"`, so any Fabric API build for your game version works — you don't need to match those exact numbers.

## Dependencies

| Dependency | Required? | Notes |
|------------|-----------|-------|
| **Fabric Loader** | Yes | `0.19.3` or newer (`0.20.1` or newer on 26.4) |
| **Fabric API** | Yes | Any build matching your Minecraft version |
| Anything else | No | No hard dependencies |

## Client / server

| Side | Required | Why |
|------|----------|-----|
| Server | **Yes** | All logic — rolls, abilities, persistence, gating — runs server-side |
| Client | **Yes** (supported configuration) | The mod ships `environment: "*"` and is installed on both sides; tier nametags are sent as vanilla custom names (hover-mode tags are drawn only by a modded client) |

## What it does **not** add

- **No custom status effects** — every ability uses a vanilla effect.
- **No blocks, items, entities or world generation.**
- **No custom GUI or keybinds.**

Because of this, the mod is **safe to add to or remove from an existing save**. When removed, mobs simply stop being tracked and vanilla behaviour resumes; the per-world file `data/infusedmobs_tiers.dat` (`data/infusedmobs/tiers.dat` on 26.2+) is left behind harmless. Reinstalling later restores the tiers of mobs still alive in that save. One exception: carrying a 1.21.x world into a 26.2+ jar (different save file) re-judges old powered mobs fresh, and an already-boosted mob can receive its health multiplier a second time — see [faq.md](faq.md#known-behaviour-not-bugs).

## Persistence and mixins

- Infused rolls are stored per world in `data/infusedmobs_tiers.dat` (`data/infusedmobs/tiers.dat` on 26.2+), keyed by mob UUID, and restored exactly on reload. Plain first-evaluation verdicts are an invisible stamp in the mob's own entity saved data, so they travel with the entity across chunks and dimensions. Corrupted data degrades to vanilla instead of failing the world load.
- The mod registers two required mixins, `EntityRemoveMixin` (cleanup on despawn) and `LivingEntityMixin` (XP multiplier). They inject narrowly and cancel nothing, so conflicts with other mods are unlikely — but if you run a large pack and see a mixin failure, check for another mod touching entity removal or XP rewards.

## Version-specific behaviour

The five versions are **intentionally not byte-identical**. The differences are all internal (API shapes, not gameplay) — see [version-differences.md](version-differences.md) for the full list.

## Licence

**All Rights Reserved** — see [LICENSE](../../LICENSE). Modpack inclusion with credit is permitted; redistribution and derivatives require permission. See [modpack-authors.md](modpack-authors.md) for how that applies to packs.
