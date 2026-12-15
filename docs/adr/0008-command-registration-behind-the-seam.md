# Version-divergent command registration lives behind the seam

Issue #024 added 26.4. It changed the command API a Shared `common/` file
cannot straddle: `ResourceArgument.resource` lost its `CommandBuildContext`
parameter, the `StringArgumentType` arguments became `StringArgument`, and
`Commands.LEVEL_GAMEMASTERS` moved to `CommandPermissionLevels`. Because
`common/src/main/java` is compiled into every jar, a per-version copy of
`InfusedMobsCommand` was the alternative — the whole command tree duplicated
five times.

Instead `PlatformHooks` owns command registration wherever the API diverges:

- `gamemasterPermission()` — the permission predicate, so the pre-26.4
  `Commands.LEVEL_GAMEMASTERS` and the 26.4 `CommandPermissionLevels` constant
  never appear in `common/`.
- `worldIdArgument` / `wordArgument` / `greedyArgument` — the argument node,
  whichever string argument type the version serialises.
- `stringValue` — reading the string back out of a `CommandContext`.
- `entityArgument(name, buildContext)` — the registry-backed entity node. The
  `buildContext` parameter is kept because pre-26.4 versions need it; 26.4
  ignores it.

`InfusedMobsCommand` names only seam methods and plain Brigadier types, so it
compiles unchanged for all five versions. Suggestion lambdas stay in `common/`
and are attached by the command itself; only the node they attach to crosses
the seam.

The cost is one more seam method whenever the command API moves again, and the
`buildContext` parameter that one version ignores. The alternative — five
copies of the command tree — was rejected as the larger and drift-prone diff.
`VersionShimParityTest` calls every new member through the 26.4 Reference Shim
so a shim that forgets one fails the shared test run.
