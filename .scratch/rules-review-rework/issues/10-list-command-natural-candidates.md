# 10: List command matches natural spawning

Part of spec 025: Rules review rework.

**What to build:** `/infusedmobs list` shows exactly the monsters that can naturally become powered, instead of the narrower summonable subset.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] `/infusedmobs list` reports entity types by the natural eligibility predicate (monster category), regardless of summonability
- [x] Mob-blacklist command suggestions remain summonable monster types, matching that argument's own requirement
- [x] Command tests cover types that are monsters but not summonable
