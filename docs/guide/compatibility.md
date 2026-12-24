# Compatibility

## Supported versions

Exactly one exact Minecraft version is supported at a time — currently **26.4.1**. New releases ship a single jar for it, `infusedmobs-<mod>+26.4.1.jar`.

| Mod loader | Minecraft | Java | Fabric API (built against) | Jar |
|------------|-----------|------|----------------------------|-----|
| Fabric | 26.4.1 | 25+ | `0.170.1+26.4.1` | `infusedmobs-<mod>+26.4.1.jar` |

**Support policy:** one exact version at a time — ranges are never claimed. Switching versions retires the old one in the same Release (no overlap, no gap), and retired versions are never patched again. 1.21.1, 1.21.11, 26.2, 26.3 and 26.4 are frozen at mod `2.12.1` (downloadable, unsupported); 1.20.1 froze at 2.9.2.

The Fabric API number is the version the mod was **built and tested against**. The mod declares `fabric-api: "*"`, so any Fabric API build for Minecraft 26.4.1 works — you don't need to match that exact number.

## Dependencies

| Dependency | Required? | Notes |
|------------|-----------|-------|
| **Fabric Loader** | Yes | `0.20.1` or newer |
| **Fabric API** | Yes | Any build matching Minecraft 26.4.1 |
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

Because of this, the mod is **safe to add to or remove from an existing save**. When removed, mobs simply stop being tracked and vanilla behaviour resumes; the per-world file `data/infusedmobs/tiers.dat` is left behind harmless. Reinstalling later restores the tiers of mobs still alive in that save. One exception: carrying a world saved by an older frozen jar (different save file) into the 26.4.1 jar re-judges old powered mobs fresh, and an already-boosted mob can receive its health multiplier a second time — see [faq.md](faq.md#known-behaviour-not-bugs).

## Persistence and mixins

- Infused rolls are stored per world in `data/infusedmobs/tiers.dat`, keyed by mob UUID, and restored exactly on reload. Plain first-evaluation verdicts are an invisible stamp in the mob's own entity saved data, so they travel with the entity across chunks and dimensions. Corrupted data degrades to vanilla instead of failing the world load.
- The mod registers two required mixins, `EntityRemoveMixin` (cleanup on despawn) and `LivingEntityMixin` (XP multiplier). They inject narrowly and cancel nothing, so conflicts with other mods are unlikely — but if you run a large pack and see a mixin failure, check for another mod touching entity removal or XP rewards.

## Version-specific behaviour

There is one supported version, so there are no per-version behavioural differences to document — internal API adaptation lives in the mod's shims; gameplay is identical by construction. See [version-differences.md](version-differences.md).

## Licence

**All Rights Reserved** — see [LICENSE](../../LICENSE). Modpack inclusion with credit is permitted; redistribution and derivatives require permission. See [modpack-authors.md](modpack-authors.md) for how that applies to packs.
