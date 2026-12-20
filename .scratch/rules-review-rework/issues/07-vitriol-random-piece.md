# 07: Vitriol: one random armour piece

Part of spec 025: Rules review rework.

**What to build:** Vitriol's acid damages one randomly chosen worn armour piece per hit instead of all four pieces equally, with its default damage raised to match the concentrated total.

**Blocked by:** 01 Per-Ability config: every number knobbed (per-Ability armour-damage field).

**Status:** done

- [x] Each Vitriol proc damages exactly one randomly chosen worn armour piece (helmet/chestplate/leggings/boots actually worn) by the configured amount
- [x] Default damage is 16 (ticket 01 ships the field at today's 4; this ticket changes the default)
- [x] A victim wearing no armour takes no durability damage and nothing errors
- [x] Effect tests cover single-piece selection and the no-armour case
