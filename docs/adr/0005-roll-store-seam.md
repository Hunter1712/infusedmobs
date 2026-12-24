# Shared roll-store seam, separate lifetimes

> SUPERSEDED: the `RollStore` interface and its conformance test were removed —
> no caller ever used the seam as a type (shims hold `TierRollStore`, the
> manager holds `InfusedRegistry`), and per-class tests pin each adapter's
> CRUD directly. The lifetimes below stay separate per ADR-0003.
> Amended by the audit fixes (2026-12-24): persisted rolls now live on the
> mob's own saved data; see ADR-0003 supersession note.

`InfusedRegistry` (live Infused Mob state) and `TierRollStore` (persisted
roll state behind every `TierSavedData` Shim) implement one `RollStore`
seam (`get` / `put` / `remove` / `snapshot`). Lifetimes stay separate per
ADR-0003 — live state dies with the mob, persisted state restores on
chunk reload — but both adapters answer the same shape behind one
conformance test (`RollStoreConformanceTest`), so callers learn one
interface and drift between the twins is pinned.

Cleanup now runs through `MobTierManager.applyRemoval`: death and despawn
clear both stores, chunk unload and server stop clear live state only, and a
dimension change is a no-op so the live roll can be copied to the destination
level — no split-brain path.
