---
number: 27
title: "Fix audit findings: config/save leniency, id validation, death dispatch, shim parity guards"
state: closed
labels: [ready-for-agent]
created: "2026-12-22T12:00:00Z"
updated: "2026-12-22T12:00:00Z"
assignee: ""
---

## Problem Statement

A full-repository audit (2026-12-22) found correctness and safety gaps that
today's extensive pure-logic tests do not cover. As a server owner, I can
lose my whole config to one mistyped section, believe a dimension is
blacklisted when it is not, and lose every persisted roll in a dimension to
one corrupt saved entry. As a maintainer, shim fixes can silently land in
only some Versioned Source Sets, the client hover mixin is never exercised
by CI, a packed Combust horde can stall or crash the server thread through
unbounded death-dispatch nesting, and a singleplayer world can stay resident
in memory after quitting.

Concrete defects, in the order this spec fixes them:

- A wrong-typed config section or list (e.g. `"worldBlacklist"` written as a
  plain string instead of an array, or `"cinder": 42`) throws out of parsing
  and resets the entire file to defaults (recoverable only from the `.bak`),
  contradicting the documented "valid JSON is repaired, the rest of the file
  survives" rule that already holds for wrong-typed numbers.
- Blacklist and chance-multiplier entries outside the lowercase
  resource-id charset (e.g. `Minecraft:Overworld`, `minecraft:overworld!`)
  pass validation, persist, and are reported as success, but can never match
  a real dimension or entity id, since matching is case-sensitive against
  lowercase ids. The World Blacklist silently does nothing.
- On modern Versioned Source Sets, the per-dimension saved-roll codec
  decodes the whole map all-or-nothing: one corrupt entry (bad UUID key,
  numeric ability id, non-string kind/tier) loses every roll in that
  dimension, and affected mobs re-roll on load. The 1.21.1 loader already
  skips bad entries one by one, and the shared roll model promises lenient
  decoding that never fails the load.
- DEATH effects fire nested inside `die()`: a Combust kill of another
  Combust mob reenters death dispatch synchronously, with no depth bound.
  Dominoes are intended behaviour, but a packed horde nests arbitrarily deep
  and rescans the blast radius per level.
- If a DEATH effect throws (e.g. spawn/finalize fails for a broken modded
  entity type), that mob's tracking cleanup is skipped.
- Byte-identical Shim copies (VersionPlatform 26.2≡26.3; TierSavedData
  26.2≡26.3≡26.4; ModGameRules 26.2≡26.3; HoverNameTagMixin in four
  versions; build files per generation) have no drift enforcement, and the
  CI server smoke never loads client mixins or touches a first spawn. The
  sharpest live wire: copying the modern hover mixin over the 1.21.1 one
  (wrong `shouldShowName` descriptor) crashes the client on launch while
  compile and server smoke stay green.
- The manifest/drift test does not check four wiring spots: settings
  projectDir mappings, CI matrix JDK per project, the root properties ≡
  Reference Shim folder coupling, and mixins `compatibilityLevel` vs the
  Java release and manifest java claim.
- The 1.21.1 gamerule poller (no game-rule event exists there) holds the
  last `MinecraftServer` strongly in a permanently registered callback, so
  an exited singleplayer world stays in memory in the menu.
- `/infusedmobs mob add` accepts non-MONSTER types (e.g. a villager),
  persists a forever-inert Mob Blacklist entry, and replies that it “now
  always spawns vanilla”, when natural infusion never evaluates it anyway.
- The client hover pick cache keys on eye position and view direction, so
  panning the camera reruns a full 32-block raycast and entity scan every
  frame, although mobs and blocks only move per tick.

## Solution

Fix the ten defects above with the smallest changes that preserve every
documented rule (First Evaluation permanence, the DEATH firing order
Combust → Rupture → Bequest, dominoes allowed, case-sensitive blacklist
matching, the ADR-0003 twin-store lifetimes, and the ADR-0007 one-folder-
per-version copy policy), and close the enforcement gaps in the existing
drift test so the copies and wiring stay honest.

- Config parsing salvages per-field: a wrong-typed section or list inside an
  otherwise valid JSON object reads as missing and is backfilled/clamped
  like every other wrong-typed field; unparseable JSON and non-object roots
  keep today's repair-to-backup path.
- The blacklist id grammar requires the lowercase resource-id charset
  (existing wildcard forms unchanged). Bad entries are rejected by the
  command with its existing invalid-id failure, and dropped with a warning
  by the config clamp on load. Matching stays case-sensitive.
- Modern saved-roll decoding becomes per-entry lenient, mirroring the
  1.21.1 loader: unparseable entries are skipped, all other entries decode
  exactly as today. The change is applied identically to each modern copy
  (ADR-0007), with the new parity guard pinning the copies equal.
- Death dispatch bounds reentrancy: a nested death dispatch (a domino) is
  queued and drained iteratively once the outermost dispatch completes, and
  every death's cleanup runs in a `finally`, so a throwing effect neither
  leaks tracking nor strands queued deaths. Per-mob DEATH order, the
  fire-time Gamerule Gate, and the fact that dominoes still fire are
  unchanged.
- Shim parity and wiring guards extend the existing file-reading drift test:
  equality groups for the identical copies (hover compared modulo its two
  descriptor lines), settings projectDir lines, CI matrix JDK per project,
  root properties equal to the Reference Shim folder's properties, and
  mixins `compatibilityLevel` matching the Java release and manifest claim.
- The 1.21.1 poller holds the previous server through a `WeakReference`
  (the same pattern the hover cache already uses); turn-on detection
  semantics are unchanged.
- The Mob Blacklist command rejects non-MONSTER entity types with a failure
  reply, reusing the existing natural-monster predicate.
- The hover pick cache keys on tick count and level only, so the pick runs
  at most once per tick regardless of camera movement.
- Guide updates: the configuration validation section states the salvage
  scope and the id charset; anything else the fixes make untrue is corrected
  in the same pass.

## User Stories

1. As a server owner, I want one mistyped config section to fall back to its
   own default, so that my tier tuning and blacklists survive a hand-edit.
2. As a server owner, I want truly unparseable config JSON to keep taking
   the backup-and-defaults repair path, so that corruption is still obvious
   and recoverable.
3. As a server owner, I want `/infusedmobs world add Minecraft:Overworld`
   to be refused as an invalid id instead of saved, so that I never believe
   a dimension is gated when it is not.
4. As a server owner, I want config blacklist entries with impossible ids
   dropped with a log warning on load, so that typos are visible instead of
   silent.
5. As a server owner, I want valid wildcard entries (`namespace:*`, `*`) to
   keep working exactly as today, so that existing blacklists are unaffected.
6. As a player, I want one corrupt entry in a dimension's saved rolls to
   lose only that mob's roll, so that every other Infused Mob in the
   dimension keeps its Tier, Abilities, and Split Copy status across
   restarts.
7. As a player, I want unknown kinds, unknown Tiers, and missing fields in
   saved rolls to keep degrading leniently as today, so that old saves never
   break world loads.
8. As a player, I want a Combust domino chain in a packed horde to still
   fire every victim's DEATH Abilities, so that the documented domino
   behaviour is unchanged.
9. As a server owner, I want death-dispatch nesting to be bounded, so that
   one kill in a mob farm cannot stall or crash the server thread.
10. As a server owner, I want a mob whose death effect throws to still have
    its tracking cleaned up, so that live and persisted rolls never leak
    from one broken modded entity type.
11. As a maintainer, I want a shim fix applied to one Versioned Source Set
    copy to fail the build until the identical copies match, so that fixes
    cannot silently land in only some versions.
12. As a maintainer, I want the hover mixin's per-version descriptor pinned
    by a test, so that a copy-paste across versions cannot crash one
    version's client while CI stays green.
13. As a maintainer, I want swapped settings projectDir mappings, a wrong
    JDK in a CI matrix job, root properties drifting from the Reference Shim
    folder, and a mismatched mixins compatibility level to fail the drift
    test, so that adding the next version folder is safe to copy.
14. As a singleplayer user on 1.21.1, I want the exited world freed after
    quitting to the menu, so that large worlds do not pressure memory.
15. As a server owner, I want turning `infusedmobs:enabled` on to still
    refresh nametags exactly once on 1.21.1 (and never spuriously at server
    start), so that ungating behaves as today on every version.
16. As a server owner, I want `/infusedmobs mob add minecraft:villager` to
    be refused with a clear reply, so that the Mob Blacklist never fills
    with entries that can never take effect.
17. As a player on a low-end client, I want hover nametags to stay smooth
    while I pan the camera across many Infused Mobs, so that looking around
    does not stutter.
18. As a player, I want hover tags to update at tick rate as today, so that
    dropping the per-frame pick changes nothing I can perceive.
19. As a modpack author, I want all documented rules preserved — First
    Evaluation permanence, Plain Verdicts, fire-time gating, DEATH order,
    Split Copies never splitting, Bequest exclusions — so that upgrading the
    mod changes nothing about my pack's behaviour.
20. As a maintainer, I want every fix verified through the existing seams
    (parse, codec, clamp, dispatch, drift tests) plus the normal
    `:common:test`, full build, docs lint, and per-version CI smokes, so
    that the change set needs no new test infrastructure.

## Implementation Decisions

- Config salvage lives at the parse seam: wrong-typed sections and lists
  inside a valid JSON object read as missing and flow through the existing
  backfill-and-clamp pipeline; unparseable JSON and non-object roots are
  unchanged (backup rotation plus defaults). The guide's validation section
  is updated to state exactly this scope.
- The id grammar tightens in the one shared validator: namespace and path
  must use the lowercase resource-id charset, with the existing `*` and
  `namespace:*` forms kept. Command handlers already surface the validator's
  verdict; the config clamp already drops-and-warns. No matching rule
  changes (CONTEXT.md keeps case-sensitive matching), and no migration of
  existing config entries beyond the clamp's existing drop-with-warning.
- Saved-roll leniency mirrors the 1.21.1 loader's per-entry skip in each
  modern Shim copy: decode the map loosely, convert entry by entry, skip
  unparseable UUID keys and wrongly-typed fields. Unknown-kind/tier/missing
  behaviour stays in the shared roll decode, untouched. Per ADR-0007 the
  copies stay copies; the parity guard below, not extraction into `common`,
  is what keeps them identical. ADR-0003 twin-store lifetimes are unchanged.
- Death dispatch becomes a bounded drain: when a death occurs while a
  dispatch is already running, its fire-plus-cleanup unit is queued and run
  iteratively after the outermost dispatch completes; each unit's cleanup
  runs in a `finally`, and the queue drains even if an effect throws (the
  exception still propagates after cleanup). Per-mob DEATH order
  (Combust → Rupture → Bequest) and the fire-time Gamerule Gate decision are
  captured per death exactly as today. Accepted observable change: a nested
  victim's blast lands after the outer mob's full DEATH sequence instead of
  inside its Combust loop; dominoes still fire, in the same per-mob order.
- Drift enforcement extends the existing file-reading test module (no new
  framework, no production code): byte-equality groups for the identical
  copies — VersionPlatform 26.2≡26.3, TierSavedData 26.2≡26.3≡26.4,
  ModGameRules 26.2≡26.3, HoverNameTagMixin across the four identical
  versions plus normalized equality against 1.21.1 modulo its descriptor
  lines, and build files per generation — plus checks for settings
  projectDir lines, CI matrix JDK per project, root properties equal to the
  Reference Shim folder's properties, and mixins `compatibilityLevel`
  matching the Java release and the manifest java claim. Deliberate
  divergence means editing this test, which is the intended friction. The
  behavioural parity suite keeps its no-source-reads rule.
- The 1.21.1 turn-on poller holds the previous server weakly; the
  no-spurious-fire-on-first-tick semantics are preserved by construction.
- The Mob Blacklist command validates category with the existing
  natural-monster predicate and refuses non-monsters with the standard
  failure reply. Config-file entries for non-monsters are out of scope for
  migration: they stay inert, and the config layer cannot know categories.
- The hover pick cache keys on (level, player tick) only. The pure
  ray/hitbox pick helper is unchanged and remains the tested geometry seam.
- Docs: configuration validation (salvage scope, id charset), and the
  commands guide's Mob Blacklist wording if the refusal reply needs it.
  No CONTEXT.md glossary changes; no ADR changes.

## Testing Decisions

- Good test = external behaviour through the highest existing seam, no
  Minecraft bootstrap: parse the JSON, decode the codec, run the clamp,
  drive the dispatch with recording fakes, read the repo files. Implementation
  details (private helpers, exact log wording beyond existing pinned
  warnings) are not asserted.
- Config salvage (seam: parse-without-disk, prior art `ModConfigParseTest`):
  wrong-typed section and wrong-typed list salvage the rest of the file with
  that field null; malformed JSON and non-object roots still parse to null
  (repair path). Load-level behaviour stays covered by the existing IO suite.
- Id grammar (seams: validator + clamp/normalizer suites, prior art
  `ModConfigClampTest`, `BlacklistNormalizerTest`): uppercase and
  bad-character entries are invalid and dropped with warnings; lowercase,
  `namespace:*`, and `*` entries still pass everywhere, including chance
  multiplier keys.
- Saved-roll leniency (seam: codec decode via JSON ops, prior art
  `TierSavedDataTest`): one bad UUID key, one numeric ability id, and one
  non-string kind each lose only their own entry; unknown kind/tier and
  missing fields keep today's pinned outcomes. The codec tests run against
  the Reference Shim copy; equality of the other modern copies is held by
  the parity guard, since only one Shim is on the shared test classpath.
- Death dispatch (seam: the dispatch unit with runnable fakes, prior art
  `MobDeathTriggerTest`): a death raised inside a running dispatch is queued
  and fires after the outer unit, in order; cleanup runs when the fire step
  throws; gated deaths still skip firing but clean up. Effect bodies stay
  covered by their existing pure-plan suites.
- Mob Blacklist refusal (seam: the existing natural-monster predicate tests
  in `InfusedMobsCommandTest`): the handler change is thin glue over that
  predicate and gets no new harness; suggestion behaviour is unchanged.
- Hover cache key and the 1.21.1 weak poller have no bootstrap-free seam;
  they are held by CI compilation across all Versioned Source Sets, the
  server smokes, the unchanged pure pick-geometry tests, copy equality, and
  the maintainer's manual client pass (deploy flow in AGENTS.md). No new
  seam is introduced for them — that is a deliberate, stated limit.
- Drift guards (seam: the file-reading manifest suite itself): each new
  check fails when its wiring fact is broken; verified by the suite staying
  green at HEAD values.
- Release gate unchanged: `gradle :common:test`, `gradle build` (all
  Versioned Source Sets), `bash scripts/check-docs.sh`, and the existing CI
  matrix with per-version server smokes.

## Out of Scope

- The audit's polish items, deferred as a possible follow-up spec: memoizing
  the per-level gate in the TICK pass, following projectile owners for the
  (currently unread) death killer, the CI smoke step's fixed 180s wait and
  missing failure logs, dead build-config blocks, and the one-method XP
  wrapper.
- `SafePlacement` candidate materialization and any placement-policy change.
- Hardening the config swap entry point against hypothetical future callers;
  no live caller can inject invalid values today.
- Letting the Mob Blacklist command address non-summonable monster types:
  the summonable-argument limitation is a documented decision (guide and
  spec 025), separate from this spec's category refusal.
- Cross-version roll-store migration between saved-data file layouts, and
  torn-save atomicity between chunk data and saved rolls — both documented,
  accepted tradeoffs (compatibility guide, ADR-0003).
- Any change to tiers, ability numbers, gates, or config defaults.

## Further Notes

- Origin: 2026-12-22 repository audit of the whole tree; this spec is
  self-contained and does not depend on that conversation.
- ADR-0007's copy-nearest-folder policy is why the codec fix lands in each
  modern copy plus a parity guard instead of an extraction into `common`;
  if a fifth modern copy ever makes that untenable, extraction is the
  revisit trigger, not a silent drift.
- Config files containing now-invalid blacklist ids will have those entries
  dropped with warnings on next load (the clamp already warns per fix);
  worth one CHANGELOG line at release time, following the repo's habit.
- The queue-based death drain changes only interleaving between different
  dying mobs, never within one mob; if playtesting shows the domino feel
  changed noticeably, the depth-capped variant (cleanup-only beyond a depth
  bound) is the fallback, at the cost of suppressed dominoes in extreme
  packs.

## Comments

- 2026-12-22: Implemented. Config parse salvages wrong-typed sections/lists
  per-field (only unparseable JSON and non-object roots take the backup
  repair path); blacklist/chance-multiplier ids now require the lowercase
  resource-id charset; modern TierSavedData decodes per-entry leniently in
  all three 26.x copies; death dispatch queues nested deaths and always
  runs cleanup; drift guards pin identical Shim/build copies, the hover
  descriptors, settings projectDir mappings, CI JDKs, root-properties
  coupling and mixins compatibilityLevel; the 1.21.1 turn-on poller holds
  the previous server weakly; `mob add` refuses non-MONSTER types (`mob
  remove` still accepts any type so stale inert entries can be cleared);
  the hover pick cache keys on level+tick only. Verified with
  `gradle :common:test` (442 tests), `gradle build` (all Versioned Source
  Sets) and `bash scripts/check-docs.sh`.
