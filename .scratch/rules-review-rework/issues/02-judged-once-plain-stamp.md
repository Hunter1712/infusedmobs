# 02: Judged once, forever: plain stamp on the mob

Part of spec 025: Rules review rework.

**What to build:** The first time a monster mob is evaluated, its outcome is permanent — a powered Tiered roll in the persisted store, or plain forever via an invisible stamp in the mob's own saved data — whatever the reason. Settings changes afterwards only affect newly evaluated mobs.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] First evaluation of a `MONSTER` mob records exactly one outcome: powered roll persisted, or plain stamp written into entity saved data; plain is recorded for failed rolls, Mob Blacklist matches, World Blacklist dimensions, and gamerule-off first sightings alike
- [x] Non-MONSTER mobs are never evaluated or stamped
- [x] A plain stamp short-circuits later evaluation on chunk reload and after dimension travel, even if bans lift or chances rise; powered rolls restore as today and are never re-rolled
- [x] The persisted store holds only powered outcomes; the 50,000-entry cap and plain-entry pruning are removed
- [x] Kill/discard still deletes a powered mob's persisted record; chunk unload retains both record and stamp
- [x] Pre-existing persisted plain outcomes from older saves are honoured on first load under the new code: the mob receives the plain stamp, its central plain entry is dropped, and it is never re-rolled
- [x] Stamp write/read round-trip tests (new seam) and first-evaluation decision tests pass; ADR-0003 is amended to describe the stamp beside the twin stores

## Comments

- 2026-12-20: Done in `1b665ce, 2b17890`. `PlainStamp` entity saved data short-circuits first evaluation; store cap/pruning removed and stale legacy plain entries migrate to the stamp. ADR-0003 amended. `gradle :common:test` passes.
