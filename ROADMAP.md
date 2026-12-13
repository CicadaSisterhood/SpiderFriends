# SpiderFriends roadmap

## Reliability and testing

- Extend collision fixtures to stairs, trapdoors, overhangs, wall climbing,
  vehicles and chunk boundaries. Include scale modifiers from another plugin.
- Measure tick cost with many juveniles waiting for space and several nearby
  players. Use PaperTrail to compare blocked growth and particle delivery
  counts with timing percentiles as aggregation support becomes available.
- Explore a Bedrock client in PaperHomunculus to check translated scale updates
  and interaction results. Keep visual and touch checks in the playtest.

## Riding support

Riding and mounted climbing are disabled in v0.1.0.

- Let owners mount and steer adult ordinary spiders using the configured
  mount item (a saddle by default). Keep juveniles and cave spiders ineligible.
- Test steering and safe dismounts on Java and Bedrock through Geyser,
  including low ceilings, ledges and falls.
- Test optional mounted wall climbing separately. Check rider clearance
  under overhangs and dismount behavior when there is no safe landing.

## Deferred gameplay ideas

These are candidates for later releases. Each needs a separate playtest.

- Evaluate intermediate growth sizes with a clearance check at every step.
- Try optional parent-following and juvenile-specific behavior. Preserve
  explicit stay orders, owner commands and behavior after a parent unloads.
- Explore juvenile sounds and inherited size variation. Check readability,
  hitboxes and cross-edition interaction before changing adult sizes.
