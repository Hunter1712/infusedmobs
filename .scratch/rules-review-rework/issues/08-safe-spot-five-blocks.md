# 08: Safe-spot search reaches 5 blocks

Part of spec 025: Rules review rework.

**What to build:** Placement search for Rupture copies and boss summons looks up to 5 blocks away for a safe spot instead of about 2.5, so both find valid space in more terrain.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] Search rings extend the reach to 5 blocks for both Rupture copies and summon; summon still tries its exact target point first
- [x] Direction order, vertical offsets, footing rule, hazard kinds, and fire/freeze waivers are unchanged (code-defined)
- [x] Rupture copies still always appear, falling back to the corpse position when nothing passes; sibling spots still fan apart via the taken set
- [x] Summon still refuses with a message when nothing passes within reach
- [x] Placement tests cover spots found only beyond the old reach, plus unchanged fallback/refusal behaviour

## Comments

- 2026-12-20: `SafePlacement.RINGS` extended from `{1.5, 2.5}` to `{1.5, 2.5, 3.5, 4.5}`; shared by Rupture and summon, so both gain the reach with unchanged order/fallback. `SafePlacementTest` updated for 96 candidates and outer-ring positions. Tests could not be run in this environment (no Java/JAVA_HOME).
