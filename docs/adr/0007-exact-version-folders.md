# One folder per exact game version, ranges never claimed

Updated by issues #019, #023 and #024. The supported set is `1.21.1`,
`1.21.11`, `26.2`, `26.3` and `26.4`, one Versioned Source Set each.

We ship one jar per exact Minecraft version instead of a jar that claims a
range. Each folder's `fabric.mod.json` names exactly one `minecraft` version,
and the manifest guard (`ManifestVersionClaimTest`) fails the build if a
folder's claim differs from its `gradle.properties`. A worked range claim
silently promises untested minors: a player installs it on a version nobody
smoke-tested and reports the resulting breakage as ours.

The policy:

- **Adding a version adds a folder and its smoke test.** Copy the nearest
  Versioned Source Set, pin its `minecraft_version`, `fabric_api_version`,
  Java release, mixin compatibility and manifest claim, then add its CI build
  job, aggregate jar glob, guide row and Modrinth entry.
- **Retiring a version deletes both.** Delete the folder, its CI job, its
  guide row and its Modrinth entry. Never widen a neighbour's claim to cover
  it.
- **No ranges, ever.** No `>=`, `<`, `~`, `*`, arrays or multi-version
  Modrinth entries for the `minecraft` claim. Java, Loader and Fabric API
  dependency ranges are unchanged — the restriction is specifically the game
  version.

Consequences: each release builds and smoke-tests five jars, publishes five
Modrinth entries, and carries five bug-report surfaces. That is accepted in
exchange for never shipping a claim we did not test. The 26.2 and 26.3
folders are near-copies of each other; the 1.21.11 folder is a near-copy of
26.3 with a string-id `SavedDataType` and the older gamerule read path,
compiled against Java 21. 26.4 is near-copy too except for the command API,
which ADR 0008 moves behind the seam. The shim duplication is inherent and is
recorded as accepted in ADR 0002.
