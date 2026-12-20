# 09: Legacy notebook import removed

Part of spec 025: Rules review rework.

**What to build:** The 26.x versions no longer import 1.21.x roll notebooks; opening an older world on 26.x judges its mobs fresh under current rules the first time each is evaluated.

**Blocked by:** None (can start immediately).

**Status:** done

- [x] No legacy roll-file import runs on any 26.x Versioned Source Set; a pre-existing 26.x notebook is unaffected, and old-format files are left untouched on disk
- [x] Upgrading a 1.21.x world treats previously recorded mobs as unevaluated on first load (fresh judging, including ticket 02's stamp for plain outcomes once that lands)
- [x] No reverse (26.x → 1.21.x) path is introduced
- [x] Shim parity tests across the 26.x versions are updated and pass

## Comments

- 2026-12-20: Removed legacy `migrateLegacy`/`importLegacyTag` from all 26.x `TierSavedData` shims; `get` just loads the 26.x store. Dropped legacy-import tests from `TierSavedDataTest`. `./gradlew :common:test` and 26.2/26.3/26.4 compile pass.
