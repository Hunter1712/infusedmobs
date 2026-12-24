# 02: Contract — delete old projects, retire Generation plan

**What to build:** Make the root project the only build. Delete the shared-sources project and every frozen version folder (frozen sources remain recoverable from git history), delete the unimplemented one-jar-per-**Generation** ADR and its spec issue, and edit the exact-version ADR in place to the latest-only policy. `CONTEXT.md`'s Versioning terms are rewritten: **Current Version** is added, **Support Policy** becomes single-version, and the multi-project terms (**Reference Shim**, **Versioned Source Set**) are retired.

**Parent:** #036 Support Current Version only (stop releasing all jars)

**Blocked by:** 01 Expand root build beside old projects

**Status:** ready-for-agent

- [x] Root is the only Gradle project; no `common/` or `versions/` folders remain
- [x] ADR 0009 and issue 035 files are deleted; ADR 0007 states the latest-only policy
- [x] `CONTEXT.md` defines **Current Version** and a single-version **Support Policy**; frozen set recorded as unsupported with last jar `2.12.1`
- [x] Root `gradle build` still passes after deletion

**Resolution (§036 cutover, 2026-12-24):** Done: `common/` and `versions/` deleted, ADR 0009 + issue 035 deleted outright, ADR 0007 edited in place, CONTEXT.md Versioning rewritten (Current Version added; Reference Shim/Versioned Source Set retired). Root `gradle build` passes.
