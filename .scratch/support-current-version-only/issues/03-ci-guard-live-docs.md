# 03: CI, manifest guard and live docs claim Current Version only

**What to build:** Every user-facing surface now claims exactly the **Current Version** (`26.4.1`). CI collapses to one JDK 25 job (root build + headless server smoke) plus the docs lint. The manifest guard shrinks to a root-aware single-version check (pins == manifest claim == suffix == CI) and fails the build on any skew, preserving the tripwire for the next version switch without the deleted multi-folder checks. Live docs (README, project description, guide, smoke checklist, agent deploy/review paths) name one supported version; the changelog records the frozen set under Unreleased with no version bump.

**Parent:** #036 Support Current Version only (stop releasing all jars)

**Blocked by:** 02 Contract — delete old projects, retire Generation plan

**Status:** ready-for-agent

- [x] CI has a single build job + server smoke + docs-lint; no per-version matrix or aggregate job remains
- [x] Manifest guard passes on the repo and fails on an introduced pin/claim skew (negative case covered)
- [x] Live docs name only `26.4.1` as supported; frozen versions marked unsupported, last jar `2.12.1`
- [x] CHANGELOG has an Unreleased Removed note; `mod_version` unchanged
- [x] Historical records (past changelog entries, research docs, closed issues, other ADR bodies) are untouched

**Resolution (§036 cutover, 2026-12-24):** Done: CI collapsed to one JDK 25 build+smoke job plus docs-lint; `ManifestVersionClaimTest` shrunk to a root-aware single-version guard with negative cases (pin skew, range claim, suffix skew, CI skew, subproject wiring); live docs name only 26.4.1; CHANGELOG Unreleased Removed note added, `mod_version` unchanged.
