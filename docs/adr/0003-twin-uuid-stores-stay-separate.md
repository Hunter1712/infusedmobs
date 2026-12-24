# Twin UUID stores stay separate (live InfusedMob vs persisted Rolled), with a plain stamp on the mob

> SUPERSEDED on the persisted half (audit fixes, 2026-12-24): powered rolls
> no longer live in the per-dimension `TierSavedData` store; they are
> persisted on the mob's own saved data (a persistent Fabric attachment,
> same file as the boosted health bases), adopted from the central store
> on first load for older saves. `TierSavedData`/`TierRollStore` remain
> only for that legacy adoption and clear. Split-brain between the entity
> file and the central file (crash keeps boosted health, loses the roll,
> re-multiplies on next load) is the reason. The live-store lifetime and
> the plain stamp rules below are unchanged; the stamp now writes
> `Boolean.TRUE` directly (the `PlainStamp` wrapper class was inlined).

`InfusedRegistry` (in-memory live Infused Mob state behind the `MobTierManager` Infusion seam) and `TierRollStore` (persisted roll state behind every `TierSavedData` Shim) share a UUID-keyed track/find/untrack/snapshot shape. We keep them separate because their lifetimes differ — live state dies with the mob (death/despawn cleanup) and is dropped on chunk unload or server stop, persisted state is per-level save data restored on chunk reload — and today there is exactly one consumer of each, so a unified store would be a hypothetical seam. Revisit when two adapters need the same view.

The first evaluation of a `MONSTER` mob is permanent and records exactly one outcome. Powered outcomes (a Tiered roll or a Rupture Split copy) stay in the per-dimension persisted store, which henceforth holds only powered outcomes and needs no entry cap or pruning. Plain outcomes (a failed roll, Mob Blacklist match, World Blacklist dimension, or gamerule-off first sighting) are instead recorded as an invisible stamp in the mob's own entity saved data via Fabric's persistent attachment API (`PlainStamp` behind each version's `PlatformHooks`). The stamp travels with the entity across chunk saves and dimension travel, dies with the entity, and short-circuits every later evaluation before any roll — so bans lifting or chances rising never re-judge an already-met mob. A pre-existing persisted plain entry (`Rolled.Nothing`) from an older save migrates to the stamp and is cleared once on first load. The stamp is not a third UUID store: it is entity data owned by the mob, checked before these two stores participate in the decision.
