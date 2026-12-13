# SpiderFriends v0.1.0

Tame, heal and breed ordinary and cave spiders on a Paper 26.4 server running
Java 25. Your spiders can follow you, stay put or help in combat.

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/903edc6d-5abb-46db-ba29-cd551762a2c7" />


> **Pre-release — use at your own risk.** SpiderFriends is provided as is,
> without warranty. Bugs may affect your world or pet data, and future
> versions may change configuration or saved data formats. Test on a copy
> of your server and back up your worlds and plugin data before installing
> or upgrading.

## Installation

1. Stop the server and make a backup.
2. Copy `SpiderFriends.jar` into the server's `plugins/` directory, replacing
   any previous SpiderFriends JAR. PaperTrail is bundled. No separate plugin
   or client mod is required. Never install the test-only `Probe.jar`.
3. Start the server. Check the console for startup errors and run
   `version SpiderFriends` in the console to confirm version `0.1.0`.
   On first startup the plugin creates `plugins/SpiderFriends/config.yml`.

### Building from source

If you need to build the JAR, use Bash, JDK 25, an initialized Paper 26.4
server directory containing `libraries/`, and a PaperTrail source checkout
containing `core/` and `paper/`. From the SpiderFriends repository root, run
`./build.sh` to produce `build/SpiderFriends.jar`.

The script looks for the server in `../cicadas-minecraft/local/data` and
PaperTrail in `../PaperTrail`. To use other locations, substitute your paths
in this command.

```bash
PAPER_DATA=/path/to/paper-server PAPERTRAIL_DIR=/path/to/PaperTrail ./build.sh
```

## Playing

Use the main hand. Offer rotten flesh to an ordinary spider or a fermented
spider eye to a cave spider. Each offer costs one item and has a 33% chance
of success. Smoke means failure and hearts mean success. Riders and their
mounts must separate before taming. Name tags work as usual.

* Empty hand switches your spider between following and staying near its current block.
  Following spiders at least 12 blocks away by default try to teleport near
  their owner in the same world. Existing teleport-distance settings still
  apply. Failed searches retry after 10, 20, 40 and then 80 ticks. Landing or
  moving eight blocks from the last failed search resets the delay. After two
  failures, searches also try up to ten columns four to five blocks away.
  Landings require solid center support and safe footing within three blocks
  below each adjacent column, including diagonals. The first three steps
  toward the owner also need footing. Airborne owners require a 5×5 landing
  area with drops of at most one block.
  For 60 ticks after a successful follow teleport, the spider is protected
  from falls and landing on pointed dripstone. Other damage still applies.
* Feed raw beef or pork for four health points, or chicken, mutton or rabbit
  for two. Full spiders refuse healing.
* Offer the taming food to two healthy pets of the same species within four
  blocks and line of sight. Each owner feeds their own pet within 30 seconds.
  The parent with the lower UUID under Java UUID.compareTo passes on ownership.
  Both parents have a five-minute cooldown.
* Offspring start at 60% size. A juvenile grows up after 20 minutes of
  entity time at 20 TPS. Growth pauses while unloaded or offline. The
  owner's presence is optional. Directly tamed spiders and existing pets
  remain adults.
* Feed your juvenile rotten flesh (ordinary) or a fermented spider eye
  (cave) to remove 10% of the remaining time, rounded down to whole seconds
  with a one-second minimum. Green particles mark feeding and maturity.
  Raw meat still heals. Juveniles keep normal health, combat, follow, stay
  and aura behavior. They can breed as soon as they reach adulthood.
* A juvenile in a narrow gap or vehicle waits until it has room to grow.
  It refuses further growth food while waiting. Give it space or dismount
  it. A staying spider keeps its orders.
* Riding and mounted climbing are disabled in this build.

## Configuration

The [default configuration](resources/config.yml) works without edits.
To customize it, edit `plugins/SpiderFriends/config.yml` using spaces for
YAML indentation. Save the file, then run `/spiderfriends reload` as an
operator or a player with `spiderfriends.admin`. Check the console for YAML
errors. Reloading clears current combat targets. Restart the server for
JAR updates.

For example, to give ordinary spiders a 50% taming chance, change
`chance: 0.33` to `chance: 0.50` under `ordinary`. Leave `cave` unchanged.

| Settings | Effect |
| --- | --- |
| `taming`, `healing`, `breeding` | Set each to `true` or `false` independently. |
| `ordinary`, `cave` | Set `tame` and `breed` to Bukkit Material names and `chance` to a fraction from 0 to 1. |
| `food`, `cooldown-seconds` | Map Material names to health points restored. The breeding cooldown defaults to 300 seconds. |
| `companionship` | Enables following and combat. Owner protection remains active when disabled. |
| `follow-distance`, `teleport-distance` | Pets walk beyond 5 blocks and try teleporting at 12 blocks by default. Keep the teleport threshold higher. |
| `combat` | `defend` and `assist` are enabled by default. Targets are remembered for 12 seconds (`seconds`). `pvp` defaults to `false`. |

Riding and climbing are disabled in v0.1.0. The `riding`, `climbing`,
`mount-item`, `speed` and `climb-speed` settings have no effect.

### Administration

With `spiderfriends.admin` (operators by default), look at a pet within eight
blocks and run `/spiderfriends inspect` or `/spiderfriends owner <online-name-or-uuid>`.
Dismount before transfer. Ownership, stay coordinates and breeding times
live on the entity. Back up records.yml alongside world data. It tracks
living UUIDs across unloaded chunks and species ever tamed directly. External
world edits or mismatched backups can leave stale entries. Only naturally
loaded pets follow. Offline owners miss death messages.

Combat uses the most recent uncancelled damaging hit involving the owner.
Pets use native attacks and never retaliate against another owned companion.
PvP is off by default and requires world PvP and compatible team settings.
Protection plugins can cancel targeting or damage. Check region rules on
your server before enabling pet PvP.

### Juvenile settings

The defaults in [config.yml](resources/config.yml) apply to older installs.
Under `juveniles`, `enabled` controls new births. Existing juveniles keep
their saved maturity threshold and scale through reloads, restarts and
ownership changes. `growth-seconds` defaults to 1200 with a minimum of one.
Set `ordinary.scale` and `cave.scale` independently from 0.25 up to but
excluding 1. Invalid sizes fall back to 0.60.

`feeding.enabled` controls acceleration independently of breeding.
`feeding.acceleration` accepts a fraction greater than zero through one.
The growth item comes from the species' top-level `breed` setting. If the
same item can heal an injured spider, healing takes priority.

`/spiderfriends inspect` shows stage and remaining juvenile ticks. Zero
means the next safe growth check can finish maturation. Checks run every
ten ticks and after feeding. Enable `juveniles.debug` for PaperTrail
console snapshots of birth, restoration, acceleration, blocked growth and
maturity. Repeated blocks are logged at most once per 200 ticks per spider.

### Pet aura

Both spider species emit two pink dust particles just above their backs every
16 ticks, even with companionship disabled. Each burst goes only to players
tracking the spider within 24 blocks. Existing configs use these defaults.
Edit or add this section in `config.yml` and run `/spiderfriends reload` to customize it.

```yaml
aura:
  type: DUST
  color: '#FF85C2'
  count: 2
  interval: 16
  distance: 24
```

Use DUST with a quoted hex RGB color or END_ROD for a bright, fixed-color
spark. Unknown types use DUST. Invalid colors use the default pink. Count ranges from 0 to 8, distance from 0 to 32 blocks,
and interval starts at one tick. Zero count or distance disables the aura.
The existing `particles` switch controls feeding feedback separately.

Geyser maps dust to Bedrock falling dust with the same RGB. Lighting and
client particle settings affect visibility. For a visual check, compare a
wild spider and both pet types at midnight and in a sealed room on Java
and Bedrock. Check from inside and outside the configured distance with
particles enabled. Dust casts no light.

### Diagnosing follow teleports

Both PaperTrail outputs default to off. Set `teleport-jsonl: true` for structured
events in `plugins/SpiderFriends/teleports.jsonl`. Each line includes the session,
server tick, spider identity, event state and structured fields. Searches include
individual attempts and rejection counts. The file appends across restarts.
Archive it between captures and review UUIDs and positions before sharing.
The bounded file queue can drop events if the disk falls behind. Check the
server console for warnings.

For the independent console output set `teleport-debug: true` in the plugin config and run `/spiderfriends reload`.
Reproduce the issue, then capture the relevant lines from the server directory
with `grep -F '[teleport]' logs/latest.log > spider-teleports.log`. Set the
option back to false and reload when done. Logs include UUIDs and coordinates.

Each search samples up to ten distinct columns two to three blocks away.
It checks the owner’s block elevation first, then one below, one above and
two below. Attempts use `dx,dy,dz` relative to the owner's block. Coordinates
after `@` are absolute block positions. `fallback=true` indicates the wider
ring was searched. `searchDurationMicros` includes collecting attempts and
excludes teleporting and writing the log. `previousFailures` counts failures
before this search and `consecutiveFailures` counts them afterward.
Online owners include grounded, flying, game mode and velocity fields.
The spider's width and current pathfinding state are also recorded.
`support` and `obstruction`
identify the first unsuitable block under or inside the hitbox. `teleport_denied`
means Paper returned false for a valid candidate. Failed searches include the
next eligible server tick. On success, `start` and `initialDistance` describe
the spider before teleporting, while `spiderAt` and `distance` describe the result.
Unchanged skip reasons repeat at most once every 100 ticks per spider.
Debug logs also record damage (including cancelled events), death sources and
position samples every ten ticks for three seconds after a companion teleport.
A removed spider receives no follow checks until loaded again.

## Integration

Declare SpiderFriends in your plugin's depend list, compile against the
plugin JAR and query the synchronous Bukkit service on the main thread.

```java
SpiderAPI api = Bukkit.getServicesManager().load(SpiderAPI.class);
UUID id = api.owner(spider);
if (id != null) {
    SpiderAPI.Mode mode = api.mode(spider);
    boolean juvenile = api.isJuvenile(spider);
    long remainingTicks = api.remainingGrowthTicks(spider);
    int living = api.count(id);
    boolean cave = api.hasTamed(id, EntityType.CAVE_SPIDER);
}
```

Use the `friends` package. Both owner and mode return null for wild spiders.
Listen for `friends.SpiderEvent` and switch on `event.kind`. These synchronous
notifications expose `event.owner` and `event.spider` after the change.

| Kind | Meaning |
| --- | --- |
| TAMED | Direct tame. Check count and hasTamed for both species here. |
| BRED | The subject is the offspring and the UUID is its inherited owner. |
| GROWTH_ACCELERATED | Owner fed a juvenile. Remaining ticks have decreased. |
| MATURED | The same spider reached adulthood. Paper refreshes its physical dimensions on tick. |
| RENAMED | Read customName(). Changes are sampled every ten ticks. |
| MODE_CHANGED, HEALED | Read current mode or health. |
| MOUNTED, DISMOUNTED | Owner mounted or left the spider. |
| CLIMBED | At least one block of measured ascent in a wall climb. |
| TRANSFERRED, DIED | Living counts have been updated. |

The plugin stores species history. Integrations should persist their own
one-time awards and any additional history.

See the [roadmap](ROADMAP.md) for cross-edition checks and deferred features.

## Validation

Run `./test.sh` with Python 3, Java 25 and an initialized Paper 26.4 build 51 data
directory whose EULA has been accepted. It builds a test-only Probe.jar,
copies server binaries and the EULA to a temporary directory, starts Paper
on loopback, runs entity and motion tests, and restarts to verify persistence.
The printed directory contains logs and a disposable world. Never install
Probe.jar on a regular server. It creates test entities and stops the server.

For the optional Java network test, pass an absolute classpath containing
MCProtocolLib 26.4 and its dependencies. For example, with a local Gradle
cache and the Geyser standalone build providing transitive dependencies,

```bash
protocol=$(find ~/.gradle/caches/modules-2/files-2.1/org.geysermc.mcprotocollib/protocol -name 'protocol-26.4*.jar' | head -1)
PROTOCOL_JAR="$protocol:$PWD/../Geyser/bootstrap/standalone/build/libs/Geyser-Standalone.jar" ./test.sh
```

## AI use disclosure

OpenAI Codex helped implement and test SpiderFriends and write this README.
Local checks used Paper 26.4 and a headless Java Edition client. Bedrock
gameplay through Geyser remains unverified. The human maintainers of this
repository retain ultimate responsibility for its contents.
