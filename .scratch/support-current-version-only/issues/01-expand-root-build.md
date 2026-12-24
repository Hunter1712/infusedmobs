# 01: Expand root build beside old projects

**What to build:** Prove the collapsed single-project build works before anything is deleted: a root project (`src/main`, `src/client`, `src/test`) assembled from the shared sources and the current-version shims, pinned to the **Current Version** (`26.4.1`, Fabric API `0.170.1+26.4.1`). The old multi-project build stays untouched on the integration branch, so the existing projects remain green throughout.

**Parent:** #036 Support Current Version only (stop releasing all jars)

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [x] Root `gradle :test` passes with the full existing test suite running from the root project
- [x] Root `gradle build` produces a single jar suffixed `+26.4.1` with the exact-version manifest claim
- [ ] Old projects still build unchanged (no source deletions, no settings changes yet) — superseded: the atomic cutover deleted them in the same change (see Resolution)

**Resolution (§036 cutover, 2026-12-24):** Done as part of the atomic cutover in #036 (root project built beside-then-contracted in one change on master; verified by root `:test`/`build` + server smoke).
