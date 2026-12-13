# SpiderFriends roadmap

## Before calling v1 complete

The [juvenile lifecycle](README.md#juvenile-settings) is implemented. Paper
and a headless Java client cover both species, feeding, scale changes, safe
growth and persistence. Geyser's attribute calculator returned 0.60 and
1.00 for the juvenile and adult modifiers. Live Bedrock play remains open.

### Cross-edition playtest

Use a disposable Paper world with Geyser, a Java observer and a Bedrock
owner. Record the Paper, Geyser and client versions and input device.
Use a short growth duration for iteration, then repeat at default settings.

- Breed both species. Compare offspring with their parents by day and at
  night. Check nameplates, pink aura placement and climbing animations.
- On touch and controller, target a cave spider juvenile beside its parents.
  Feed it, heal it and toggle stay. Confirm the intended pet responds and
  the owner spends exactly one item per accepted feeding.
- Let an ordinary juvenile reach maturity in a one-block-wide passage.
  Check that further growth food is refused. Open the passage and verify
  both clients see the same pet grow without a reconnect or damage.
- Leave tracking range, return and reconnect. Check size, interaction range
  and ownership before and after growth. Repeat with a server restart.

If small cave spiders are hard to select, trial a larger cave birth scale
before choosing a new default. Keep existing juveniles at their saved size.

## Reliability and testing

- Extend collision fixtures to stairs, trapdoors, overhangs, wall climbing,
  vehicles and chunk boundaries. Include scale modifiers from another plugin.
- Measure tick cost with many juveniles waiting for space and several nearby
  players. Use PaperTrail to compare blocked growth and particle delivery
  counts with timing percentiles as aggregation support becomes available.
- Explore a Bedrock client in PaperHomunculus to check translated scale updates
  and interaction results. Keep visual and touch checks in the playtest.

## Deferred gameplay ideas

These are candidates for later releases. Each needs a separate playtest.

- Evaluate intermediate growth sizes with a clearance check at every step.
- Try optional parent-following and juvenile-specific behavior. Preserve
  explicit stay orders, owner commands and behavior after a parent unloads.
- Explore juvenile sounds and inherited size variation. Check readability,
  hitboxes and cross-edition interaction before changing adult sizes.
- Revisit adult riding and mounted climbing after testing safe dismounts,
  overhead clearance, falls and Bedrock controls. Keep juveniles ineligible.
