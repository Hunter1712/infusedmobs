# One exact Minecraft version at a time: the Current Version

Edited in place (2026-12-24): this ADR originally mandated one folder per
exact game version. The multi-version layout is retired; the policy below
replaces it. The one-jar-per-**Generation** plan drafted alongside it was
dropped before implementation and is not recorded here.

We support exactly one exact Minecraft version at a time — the **Current
Version**, today `26.4.1`. There is a single root Gradle project
(`src/main`, `src/client`, `src/test`), one jar per **Release**, and one
manifest claim naming exactly that version. Ranges are never claimed: the
`minecraft` predicate in `fabric.mod.json` is the exact Current Version, and
the manifest guard (`ManifestVersionClaimTest`) fails the build if the pin,
the manifest claim, the Artifact Suffix derivation or CI drift apart.

The policy:

- **Switch rule.** The Current Version is the newest Minecraft version that
  has been ported, smoke-tested and Released — not Mojang's ship date. If
  Mojang ships a newer version before the port is ready, the current one
  stays Current until its Release replaces it. The switch is atomic: the
  old version retires in the same change that Releases the new one — no
  overlap window where both get features, no gap where neither is
  supported.
- **No backports, ever.** Fixes (including crashes) land only on the
  Current Version. Retired versions freeze at their last published jar and
  are never patched again — today `1.21.1`, `1.21.11`, `26.2`, `26.3` and
  `26.4` are frozen at mod `2.12.1`, downloadable but unsupported.
- **One project, one smoke surface.** `gradle build` at the root produces
  the single Current Version jar; CI is one JDK 25 job (build + headless
  server smoke to `Done`) plus the docs lint. Adding a version means
  repointing the pins and the manifest claim, smoke-testing, and deleting
  the old claim in the same change — never widening it to a range.

Consequences: the five-folder / five-jar maintenance burden (Shim copies,
manifest claims, guide rows, Modrinth entries, five bug-report surfaces)
collapses to one. In exchange, players on older Minecraft versions stay on
their frozen `2.12.1` jar while development moves on a single version — the
certainty the exact-folder policy bought (never claiming an untested
version) is kept, at one project instead of five.
