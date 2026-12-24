# Version-divergent command registration lives behind the seam

Issue #024 added 26.4. It changed the command API a shared `common/` file
cannot straddle: `ResourceArgument.resource` lost its `CommandBuildContext`
parameter, the `StringArgumentType` arguments became `StringArgument`,
`Commands.LEVEL_GAMEMASTERS` moved to `CommandPermissionLevels`, and the tree
serialiser only accepts wrapped suggestions and arguments. Because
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
  registration callback's build context crosses as an opaque value because
  pre-26.4 versions still pass it to `ResourceArgument.resource`; 26.4 ignores
  it, so `common/` never names the type.
- `suggestion(handler)` — wraps a shared tab-completion function in the
  version's provider. 26.4 packs the tree for the client and calls
  `CustomSuggestion.castOrThrow` on every provider, so a plain Brigadier lambda
  throws at world load; the 26.4 adapter returns a
  `ServerOnlyCustomSuggestion` (serialised as `AskServer`), while older
  versions just adapt the handler to a plain Brigadier provider.

`InfusedMobsCommand` names only seam methods and plain Brigadier types, so it
compiles unchanged across versions. (Written when five versions were supported;
the Current Version is now 26.4.1 — see ADR 0007, edited in place.)

The cost is one more seam method whenever the command API moves again, and the
opaque build-context parameter that one version ignores. The alternative — five
copies of the command tree — was rejected as the larger and drift-prone diff.
A shim that forgets a member fails to compile; `VersionShimParityTest` also runs
the 26.4 shim's suggestion adapter through
`CustomSuggestion.unwrapOrThrow`, the same call the tree packer makes, so a
provider the packer would reject fails the shared test run rather than a real
world load.
