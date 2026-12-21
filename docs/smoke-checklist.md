# Infused Mobs — In-Game Smoke Checklist

Release gate: run once per supported version. Jars: `infusedmobs-2.12.0+1.21.1.jar`, `+1.21.11.jar`, `+26.2.jar`, `+26.3.jar` and `+26.4.jar`, each under its own `versions/<version>/build/libs/`.
Needs: fresh world, cheats on, op level 2. Report failures as: version + steps + what happened vs expected.

## Smoke test record

| Version | Date | Result |
|---------|------|--------|
| 1.21.1 | — | pending |
| 1.21.11 | — | pending |
| 26.2 | — | pending |
| 26.3 | 2026-11-29 | pass — 2.11.3, full checklist incl. placement and warden regression |
| 26.4 | — | pending — 2.12.0 jar builds; real-instance smoke pass not yet run |

## Setup

- [ ] Install the jar, fresh world, run `/gamerule infusedmobs:enabled` -> reads true, no console errors on startup.

## Core loop

- [ ] Wild hostile mobs spawn infused with no always-on tags (default `hover`); roughly 62.5% stay vanilla at defaults (single-roll 20%/10%/5%/2.5% shares).
- [ ] Hover (default): aiming the crosshair at an Infused Mob within 32 blocks shows its green/yellow/red/purple tag in vanilla nameplate style; looking away hides it; aiming through a wall shows nothing; aiming past a nearer mob at a farther Infused Mob shows no tag for the farther one. On an unmodded client no tag shows in hover mode.
- [ ] Bare `/infusedmobs nametag` reports the current mode; `/infusedmobs nametag hover` restores hover.
- [ ] `/infusedmobs nametag on` shows green (Cinder) / yellow (Shade) / red (Doom) / purple (Void) tags always, including on an unmodded client; `/infusedmobs summon void zombie` (no specific abilities — random draw) or any Void spawn shows purple.
- [ ] Migration: an old config with `showNametags: true` still shows tags always after upgrade (now `"on"`, config version 8); `false` starts `"off"`; a fresh config defaults to `hover`.
- [ ] Bare `/infusedmobs` shows the help text (same as `/infusedmobs help`).
- [ ] `/infusedmobs summon doom zombie bane thorns` spawns a red-tagged zombie at your crosshair (abilities require an entity argument).
- [ ] Summon with a typo (e.g. `banne`) prints an unknown-ID message with a "did you mean" hint and the valid ID list.
- [ ] Combat: an Infused Mob hitting you fires offensive HURT effects (poison, slowness, fire, weakness — melee or projectile, players only); hitting a Thorns mob reflects 15% back at you (reactive HURT, never passive); TICK effects refresh about every second (resistance, strength, speed shimmer, no particles).
- [ ] Kill a Rupture mob -> splits into 2 copies of the parent Tier at full health, with the parent Tier's nametag colour and XP multiplier, one random ability each (never Rupture or Bequest; Combust OK), and they never split again.
- [ ] Kill a Rupture mob in a 1-block-wide corridor, in a corner, on a staircase, and standing on a magma block -> both copies land in free space and survive (no suffocation or hot-floor damage), fanning to opposite sides; kill one next to lava -> copies avoid the lava; a safe spot 3-5 blocks away is preferred over the corpse spot.
- [ ] `/infusedmobs summon cinder zombie` aimed at a wall face or the top of a magma block -> the mob is nudged to a free spot within 5 blocks and the message notes the adjustment; aimed at open ground -> it lands exactly at the crosshair with no note; aimed into a space too small for the mob (e.g. a 1x1 shaft with a ravager) -> the command refuses and nothing spawns.
- [ ] `/infusedmobs summon warden` and a Rupture warden copy -> no immediate digging: both behave like a vanilla `/summon warden` and only dig after about 60 s without a target.
- [ ] Kill a Combust mob -> nearby damage + explosion sound, NO block damage, NO particles. Kill a mob with Combust plus Rupture and Bequest -> the blast resolves first, so freshly split copies and converts take no blast damage and survive; a vanilla mob killed by the blast with its own DEATH ability still fires it.
- [ ] Kill a Bequest mob with nearby vanilla hostile mobs -> the nearest ones become green-tagged Cinder converts with one of the dead mob's other abilities each, capped at the number of transferable abilities (already-infused allies, split copies, blacklisted types, and non-monsters are skipped; sole-Bequest death fizzles).
- [ ] Infused kills grant multiplied XP (1x Cinder / 2x Shade / 3x Doom / 4x Void); hit a powered mob with Vitriol -> exactly one random worn armour piece loses durability (default 16), and a victim wearing no armour takes no durability damage and logs no error.

## Config + gating

- [ ] `/infusedmobs nametag off` hides ALL tier tags and clears the mod tag (abilities still fire); a player-given Name Tag name stays visible; `/infusedmobs nametag on` restores tags always-visible; `/infusedmobs nametag hover` makes them crosshair-only again. Status is queryable with bare `/infusedmobs nametag`.
- [ ] `/infusedmobs world add minecraft:the_nether` -> nether mobs spawn vanilla and summon is refused there with a clear message.
- [ ] `/infusedmobs world list` shows the entry; `/infusedmobs world remove minecraft:the_nether` re-enables the mod there.
- [ ] `/infusedmobs world add minecraft:*` -> mobs spawn vanilla everywhere and summon is refused (wildcard match); `world remove minecraft:*` restores.
- [ ] `/infusedmobs world add not an id` -> clean invalid-id error, blacklist unchanged.
- [ ] `/infusedmobs mob add minecraft:spider` -> spiders spawn vanilla; `mob list` shows it; `mob remove minecraft:spider` re-enables natural infusion.
- [ ] `/gamerule infusedmobs:enabled false` disables the mod fully (vanilla spawns, summon refused); true re-enables. Blacklist + gamerule combine correctly.
- [ ] While gated (`infusedmobs:enabled false`, or a World Blacklisted dimension): killing an already-powered mob pays vanilla XP (no tier multiplier), no new nametags are written and `/infusedmobs nametag on` refreshes nothing there, and an already-written mod nametag is left in place (not stripped) and a player-given name is never touched; reloading the chunk in the gated dimension restores the mob with no tag write; ungating resumes multiplied XP and nametag refresh.
- [ ] `/infusedmobs ability disable combust` -> `ability list` shows it red, an unknown id is rejected with a hint, and `/infusedmobs summon doom zombie combust` still works (summon is explicit intent). `/infusedmobs ability enable combust` restores it.
- [ ] Hand-edit `disabledAbilities: ["combust"]`, `/infusedmobs reload` -> natural and summon-random draws never contain Combust; a mob that already has it keeps firing it.
- [ ] Hand-edit `worldChanceMultipliers: {"minecraft:overworld": 0.0}`, `/infusedmobs reload` -> wild overworld mobs spawn vanilla but `/infusedmobs summon` still works there; remove the entry and reload to restore. A malformed value is clamped with a console warning.
- [ ] Set a Tier's `spawnChance` to `0`, reload -> that Tier never rolls naturally; a newly spawned plain monster stays plain after raising the chance again and reloading (judged once, plain stamp).
- [ ] Hand-edit one per-Ability number (e.g. `abilities.bane.durationTicks`, `abilities.combust.radiusFactor`), reload -> only that Ability changes on the next fire; an old-format shared `hurtEffectDuration` field is ignored and defaults apply.
- [ ] `/infusedmobs list` shows monster-category types that cannot be summoned (matches natural spawning), while `/infusedmobs mob add` suggestions stay summonable types.

## Persistence

- [ ] Note a few infused mobs (screenshot/F3), save-quit-reload -> same tiers and abilities, split copies stay split copies.
- [ ] Note a boosted infused mob's max health (e.g. Shade zombie 40 HP), save-quit-reload -> same max health: not multiplied again (stacking) and not deflated to vanilla (#27).
- [ ] Fly far away and back (chunk unload/reload) -> mobs keep their tiers.
- [ ] Hand-edit `config/infusedmobs.json`, run `/infusedmobs reload` -> changes apply without restart; a valid, current-version file is left untouched. Out-of-range or older-version values are normalised and written back by design (not a bug).
- [ ] Add a typo to the config, run `/infusedmobs reload` -> command reports the file was invalid and defaults were restored; old file is at `config/infusedmobs.json.bak` (or `.bak.1` if that already existed).
- [ ] Carry a 2.10.1-era config (version 5, no `disabledAbilities` or `worldChanceMultipliers`) into 2.12.0 -> on first load both fields appear empty, no warnings are logged, and existing tier/effect edits are preserved.
- [ ] Upgrade a 1.21.x world into a 26.x version -> previously recorded mobs have no 26.x record and are judged fresh on first load; a mob previously boosted can show its health multiplier applied again to its already-boosted base (documented rough edge); plain-stamped mobs stay plain.

## Regression watch

- [ ] No console errors during startup, exploring new chunks (spawn bursts), mob death, or despawn.
- [ ] Animals/villagers/other non-monsters are NEVER infused.
- [ ] `/infusedmobs list` shows the hostile mob types; `/infusedmobs help` lists all subcommands.
