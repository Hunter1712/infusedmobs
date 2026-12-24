# 04: Integrate and verify the cutover

**What to build:** Land the integration branch and verify the finished cutover end-to-end: full test suite, single `+26.4.1` jar in the root build output, dedicated-server smoke reaching `Done`, and the docs consistency check. The maintainer then runs the in-game gameplay smoke checklist on a real `26.4.1` instance before any future Release claims support — server-start CI cannot exercise client paths, and this ticket does not pretend otherwise.

**Parent:** #036 Support Current Version only (stop releasing all jars)

**Blocked by:** 03 CI, manifest guard and live docs claim Current Version only

**Status:** ready-for-agent

- [x] Integration branch merged; `gradle :test` and `gradle build` pass on the merged tree — superseded: landed as one atomic commit on master, no integration branch (see Resolution)
- [x] Build output contains exactly one mod jar, suffixed `+26.4.1`, and no frozen-version jars
- [x] Headless server smoke reaches `Done (`; docs consistency check passes
- [ ] Maintainer gameplay smoke on a real `26.4.1` instance recorded (pass, or failures filed as follow-ups) — pending by design, see Resolution

**Resolution (§036 cutover, 2026-12-24):** Done except maintainer gameplay smoke: `gradle :test` green, `gradle build` produces exactly `infusedmobs-2.12.1+26.4.1.jar` in root `build/libs/`, headless server smoke reaches `Done (`, `bash scripts/check-docs.sh` passes. Maintainer gameplay smoke on a real 26.4.1 instance still pending before the next Release (client paths cannot be exercised by CI) — recorded on #036.
