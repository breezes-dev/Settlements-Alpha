# Behavior System

This reference explains how behavior registration, planning, execution, sensors, and memory fit together. For dependency
injection, see the [Dagger Guide](dagger_guide.md). For activity selection and runtime arbitration, see
[Behavior Orchestration](behavior_orchestration.md).

Extension checklists: [behavior](#adding-a-new-behavior), [block resource](#adding-a-block-resource),
[sensor](#adding-a-sensor), and [memory](#adding-a-memory).

## Overview

Adult villagers execute scheduled work through a per-villager day plan. The Settlements runtime drives those behaviors
directly; vanilla's weighted behavior selection does not choose them. The vanilla brain hosts the runtime and supplies
reflexes, reactive activities, and ambient life. Babies retain vanilla scheduling.

The scheduled-behavior pipeline separates capability registration, profession availability, plan construction, and
execution:

```mermaid
flowchart TD
    CAT["BehaviorCatalogModule<br/>capabilities and factories"] --> RES
    POOL["PoolModule<br/>profession availability"] --> RES
    RES[BehaviorPoolResolver] --> GEN
    MENU["PlanningMenuService<br/>what a villager may plan"] --> GEN
    RES --> MENU
    GEN["HeuristicDayPlanner<br/>plan construction"] --> RUN
    RUN["DailyPlanningLifecycle<br/>called by VillagerBrain"]
```

Sensors supply remembered world state to behavior preconditions.

## Stage 1 — Registration

The catalog describes capabilities independently of profession availability. Keeping those concerns separate lets
professions share a behavior without duplicating its implementation or planning metadata.

### The catalog — `BehaviorCatalogModule`

[BehaviorCatalogModule][catalog-module] owns catalog bindings. [BehaviorCatalogEntry][catalog-entry] joins a behavior's
planning metadata, display metadata, and factory. [IBehaviorCatalog][catalog-contract] owns the lookup and
fresh-instance
contracts; [BehaviorCatalogImpl][catalog-impl] owns construction validation.

Use the module's `harvestPumpkin` binding as a representative entry. Metadata contracts are declared in
[BehaviorPlanningMetadata][planning-metadata] and [BehaviorDisplayMetadata][display-metadata].

### The pools — `PoolModule`

[PoolModule][pool-module] owns profession-specific availability through [ProfessionBehaviorPool][profession-pool]. Its
`farmerPool` binding is a representative extension point. Universal availability belongs in
[BehaviorPoolResolver.UNIVERSAL_ENTRIES][pool-resolver], rather than being copied into each profession's pool.

### `BehaviorKey`

[BehaviorKey][behavior-key] supplies the identity shared by catalog entries, availability mappings, agenda blocks, and
display-name lookup. Adding a behavior requires wiring the same key across those boundaries.

## Stage 2 — Resolution

[BehaviorPoolResolver][pool-resolver] joins profession and universal availability against catalog metadata for planning.
Day-type policy belongs to plan construction, so a behavior's inclusion in the resolved pool is not permission to
schedule it in every context.

**The wiring trap:** Dagger validates dependency bindings, but does not establish that pool keys resolve to catalog
entries. An unresolved pool key is dropped during resolution without a warning; a catalog entry with no availability
mapping cannot be selected by ordinary pool-based planning. Reactive-only catalog behaviors intentionally omit that
mapping. Check the activation path when deciding whether an absent pool entry is a defect.

## Stage 3 — Planning

[HeuristicDayPlanner][heuristic-planner] builds the whole heuristic bundle for a day: sleep, the agenda, and the ordered
situational-intention list. [DailyPlanningLifecycle][planning-lifecycle] calls it synchronously wherever a day needs a
heuristic result, so
every planning generation has a valid bundle at once and inference never gates a day. The agenda's work and free blocks
follow the daily-rhythm rule (`BackgroundActivityRhythm`). [RestDayPolicy][rest-day-policy] weights options on rest days
and for professions without work hours. An employed villager who wakes after work on a work day uses ordinary free-time
weights for the rest of the day.

Behaviors hold no cooldowns. Each run receives a fresh behavior instance, so spacing between runs belongs to whatever
selects them: filler paces a failed start with the selection break, and a situational rule declares its own waits in its
[cadence](behavior_orchestration.md#cadence). Keep this boundary when changing either planning or execution.

Category and intensity shape heuristic option weights. They are not runtime permission checks. Consult
[RestDayPolicy][rest-day-policy] when choosing them; a pastime intended for nitwits should be categorized as leisure
rather than work.

### Plan data structures (`domain/ai/planning/`)

[PlanningBundle][planning-bundle] and [AgendaBlock][agenda-block] own plan identity and the agenda's block anchors.
Scheduling uses the midnight-based day defined by [CivilTime][civil-time], rather than Minecraft's dawn-based day
boundary. Preserve that distinction when relating a plan's calendar day to world time.

Agenda durations and elapsed runtime ceilings use different time domains. The conversion contracts belong to
[GameTicks][game-ticks], [ClockTicks][clock-ticks], and [BehaviorPlanningMetadata][planning-metadata].

### PLAN requests and storage

[PlanRequestService][plan-request-service] queues and batches PLAN requests to SIS. Requests proceed independently;
arrival order is not guaranteed. [DailyPlanningLifecycle][planning-lifecycle] owns adoption and the immediate heuristic
day, and `DailyPlanningState` owns arrival acceptance. The heuristic delivers nothing into a villager's mailbox, and the
request service's answers are described under PLAN requests in the orchestration reference. See
[Context-Aware Planning](behavior_orchestration.md#context-aware-planning-foreground-shaping) for the runtime handoff.

Planning state is reload-transient, held on the villager's brain. Reloading rebuilds the day from the heuristic day
rather than restoring a cursor or blocks. The exception is the adopted day's sleep schedule, which is saved with the
villager (`AttachmentRegistry.VILLAGER_SLEEP_SCHEDULE`). A villager loaded on that day is planned around it, and one
loaded on the following day keeps the wake it committed to. Without it, a bedtime SIS chose would revert to the
heuristic's on every load and get sleeping villagers out of bed. Only a load restores the schedule. Any other brain
refresh, such as a profession change, plans the day's sleep afresh.

## Stage 4 — Execution

[ForegroundActionHostBehavior][runner-host] hosts the adult runtime in vanilla CORE so activity transitions do not
destroy
its coordination point. [DailyPlanningLifecycle][planning-lifecycle] keeps each adult holding a bundle for the clock's
day and installs its agenda and compiled situational intentions, [PlannedBehaviorSource][planned-source] offers the
installed agenda's next action, and [SituationalBehaviorSource][situational-source] considers code-owned rules and the
adopted intention rules.
[ForegroundActionArbiter][foreground-arbiter] decides which proposal runs,
and [ForegroundActionExecutor][foreground-executor]
starts, ticks, and stops the one installed run. Admitted situational work runs even when planned work is not admitted.

Activity selection belongs to [ActivityArbiter][activity-arbiter]. Its decision precedes the vanilla brain tick so the
execution gate and vanilla packages use the current context. The precedence and displacement rules belong in
[Activity Arbitration](behavior_orchestration.md#activity-arbitration) and
[Foreground Sources, Arbitration, and Execution](behavior_orchestration.md#foreground-sources-arbitration-and-execution).

### The `FOREGROUND_ACTION_ACTIVE` latch

`FOREGROUND_ACTION_ACTIVE` is derived, never set by the code that starts work. `ForegroundActionHostBehavior` recomputes
it every tick (and on `stop()`) from whether the villager has an installed run — present while any planned or
situational
run is installed, absent otherwise. Its consumer is
`AmbientBehaviors.gated(...)`, which wraps a vanilla behavior in a `GateBehavior` requiring `FOREGROUND_ACTION_ACTIVE`
to
be **absent**. It wraps most of vanilla ambient life and the raid packages' movement behaviors ([
`behavior_orchestration.md`](behavior_orchestration.md#reactive-and-baby-activities)). So the memory is the
mutual-exclusion latch: while a Settlements behavior runs, the vanilla behaviors it gates are suppressed.

**Bound navigation work.** A stalled behavior occupies execution and delays the remaining plan until the runtime ceiling
ends it. Navigation steps need bounded completion and either target reselection or clean failure; use
[NavigateToTargetStep][navigation-step] and [HarvestPumpkinBehavior][pumpkin-behavior] as source references. A
displacement or
an activity change stops the current instance; a stopped instance is neither resumed nor retried.

### Cleaning up after a run

Some behaviors change the world only while they run: they fill a cauldron, light a smoker, leash an animal, or spawn a
prop. Each such change is a [TeardownObligation][teardown-obligation], tracked in the run's
[TeardownScope][teardown-scope] in the same tick as the change. When the run stops, for whatever reason, the scope
undoes every change still open.

**A run is never saved, so its cleanup cannot depend on the run ending.** A villager that unloads forgets its work, and
neither an unload nor a quit stops a run ([P39][p39]). One rule covers this: *a change is never saved, or its cleanup
record is saved in the same piece of data as the change*. A list kept on the villager cannot replace those records,
because the villager reaches the disk at a different time from what it changed ([P37][p37]). After a crash, the change
could be there without its entry.

| What the run changes | What a save holds |
|---|---|
| A prop it spawned | Nothing, because the prop's entity type is never saved ([P41][p41]) |
| A block | The block, and a record on the block's own chunk, through [BlockTeardownObligation][block-obligation] |
| A leash | The leash, and the villager's id on the leashed animal, through [DropLeashObligation][leash-obligation] |

[UnfinishedTeardownServerEvents][unfinished-teardown] does the cleanup that no run is left to do. It undoes saved
records when their chunk or animal loads, and it undoes a villager's open changes when the villager leaves the level
mid-run. Both are needed, because a chunk can return without a load event ([P40][p40]).

**Cleanup undoes only what is still the villager's.** A player may have replaced the block or taken the leash meanwhile,
so an obligation checks before it acts and leaves anything else alone. Where vanilla or a player may be using the same
block, put back what is true now, not what was there before: a furnace goes back to whether it is really burning
([P45][p45]). When a change should outlast the run, such as a bed handed to a newborn, cancel its obligation in the tick
it changes hands.

## Vanilla brain integration that remains

[BaseVillager][base-villager] owns brain registration and the AI-step integration. Adult ambient packages live in
[VanillaAmbientBehaviorPackages][ambient-packages]; reactive and baby packages live in
[VanillaBehaviorPackages][vanilla-packages]. These are mod-owned package definitions because activity selection and
execution ownership differ from vanilla's wiring. Package membership belongs in those source files.

Goal replacement must wait until the server graph is available. Vanilla constructs an initial brain before that graph
can be resolved; the server-side join hook covers freshly spawned villagers as well as loaded ones. Preserve this
lifecycle boundary when changing brain initialization; see `BaseVillager.onAddedToLevel` and [P1][p1].

**Bed ownership spans claim arbitration and validation.** A losing claimant must not release the reservation backing the
winner, and an occupied bed must not be treated as unclaimed. [BedCompetitorScan][bed-competitor] and
[ValidateNearbyHome][home-validator] own the respective contracts. Keep those contracts together when editing CORE and
REST wiring; replacing the HOME validator with vanilla's `ValidateNearbyPoi` can release a sleeper's reservation and
admit another claimant.

**A bed's occupied mark can outlive its sleeper.** Vanilla saves changed blocks far more often than entities, so a world
that stops without a clean save can reload with beds marked occupied and their villagers awake. Nothing in vanilla
clears such a mark, and no villager lies down in a marked bed, so the home validator frees it. Code that judges a mark
to be wrong must first check that the bed's chunk has its entities ([P38][p38]). Otherwise it frees beds whose sleepers
have yet to load.

**Nothing may send a sleeping villager walking.** Vanilla's walk home releases the bed once the villager's can't-reach
timer expires, even while the villager sleeps in it. Lying down clears the timer, but a walk target set after that can
start it again, and nothing stops it in bed. The bed is then released under its sleeper, and another villager or a birth
can claim it. Work that moves a villager must therefore end when the villager goes to rest, and must not start while
`BaseVillager.isResting` holds unless it takes the villager out of REST first.

## Sensors (the read side)

The two sensor frameworks have different construction boundaries:

- Mod-native [AbstractSensor][abstract-sensor] instances come from injected factories in
  [SensorCatalogModule][sensor-module] after server-side entity initialization. Use this framework for new senses that
  need injected configuration or services.
- Vanilla sensors are constructed with the brain. Their construction cannot resolve server-owned dependencies; see P1
  above.

[VillagerBrain][villager-brain] owns the custom-sensor lifecycle. Custom sensing follows the vanilla AI step, making the
result available to subsequent planning and behavior ticks.

Block-state resources share [WorldResourceIndex][resource-index] and [BlockResourceSensor][resource-sensor]. Live-world
snapshots are captured on the server thread; matching runs against copied state off-thread through
[ResourceIndexRefresher][index-refresher]. Adding a resource extends the shared pipeline instead of adding another scan.
A sense that needs block-entity data, such as cultivation-lily validity, needs its own sensor.

### Adding a block resource

1. Add a matcher in [BlockMatchers][block-matchers]. Use `HARVESTABLE_PUMPKIN` as a representative state-and-neighbor
   predicate; [BlockMatcher][block-matcher] owns the predicate contracts.
2. Declare a decaying site memory through [Adding a memory](#adding-a-memory).
3. Add a `BlockResource` multibinding in [SensorCatalogModule][sensor-module]; `ripePumpkin` is the representative
   binding.
4. Connect a behavior to that memory. [KnownBlockSitesPrecondition][site-precondition] and
   [BlockMemoryTargetResolver][site-resolver] are the entry points for remembered block targets.

### Adding a sensor

1. Implement a mod-native sensor and provide its `ConfigurationType.SENSOR` config through
   [Adding a config](dagger_guide.md#adding-a-config).
2. Bind its `VillagerSensorFactory` in [SensorCatalogModule][sensor-module] with `@BaseLane`, or `@CognitionScoped` when
   the sense is needed only with the MONOLOGUE capability on. An unqualified binding conflicts with the module's
   merged-set provider. Keep the qualifier so the capability gate controls the intended lane.
3. Register the memory it writes through [Adding a memory](#adding-a-memory).
4. Verify that observations appear and clear under the expected world conditions, including with SIS disabled for
   a base-lane sensor. Dependency validation alone cannot establish that sensing and memory wiring agree.

A vanilla sensor instead needs a type in [SensorTypeRegistry][sensor-registry] and inclusion in
`BaseVillager.sensorTypes`.

## Villager memory

Choose storage according to who can reconstruct the fact and who consumes it:

| Memory kind | Use when | Persistence |
|---|---|---|
| Vanilla-backed | Vanilla brain machinery needs the value, or the value does not need spatial decay | Requires a codec on its `MemoryModuleType` |
| Decaying spatial | Sensed sites should expire and remain bounded | Transient; sensing rebuilds it after reload |

[MemoryType][memory-type] owns the memory and write contracts. [MemoryTypeRegistry][memory-registry] owns declarations;
[MemoryModuleTypeRegistry][memory-module-registry] owns vanilla module registration and codecs;
[SettlementsMemoryStore][memory-store] owns decaying storage. Read those declarations for payload types, expiry, caps,
and supported writes.

Remembered ownership differs from a rediscoverable world site: nearby sensing cannot recover which pets a villager owns
while they are distant or unloaded, so a brain memory carrying such a fact needs a codec. Pet ownership itself lives
outside both entities, in [PetOwnershipSavedData][pet-ownership], because either side can end a bond while the other is
unloaded: a pet dies far from its owner, or an owner dies while its pets sit in unloaded chunks. The server keeps one
record across every dimension, so a pet in another dimension still counts against its owner's limit. A bond ends only
when its pet or its owner is removed for good or its pet is bonded to another villager, never on an unload or a
dimension change. Every pet a villager owns implements [VillagerPet][villager-pet], so an owner's death frees its pets
without naming their types, and a pet whose bond ended while it was unloaded forgets its owner when it next loads.

The record also keeps the last state of each bonded pet, such as its name, health, and place, because an unloaded pet
has no entity to ask. A pet saves it as it enters and as it leaves a level, since one teleported into an unloaded chunk
is never seen leaving it. A loaded pet's entity is always preferred over the saved state, and a state never outlives its
bond. A state can be older than the pet's chunk after a crash, and it corrects itself when the pet next loads.

A state carries the pet's display tag, a small tag of its appearance that only the pet's own class makes and reads, so a
new kind of pet adds one without changing the record or the book's packet. A reader keeps its defaults for whatever the
tag leaves out or names that no longer exists, because a coat can come from a datapack that has since been removed. A
display tag that is malformed or too large is dropped, and the rest of the state is kept.

The record also keeps each owner's decision on whether to name a pet. An owner decides once per pet, when they first
notice it has no name, and the decision goes with the bond, so a new owner decides again. It is kept outside the pet's
saved state because that state is replaced whenever the pet saves. No decision is made for a kind of pet that has no
names, so a pack that adds some later still gets its chance.

For persistent non-memory entity state, follow [P17][p17] instead of creating a second authoritative copy.

**Spatial-memory identifiers cross the SIS boundary.** [SensedSiteReader][sensed-site-reader] exposes the types in
`MemoryTypeRegistry.spatialSiteTypes` to planning and snapshots. [SnapshotAssembler][snapshot-assembler] derives wire
tokens from their identifiers; its `toWireToken` contract owns the mapping. Coordinate identifier additions and renames
with the SIS vocabulary that consumes those tokens. This applies to the exposed spatial types, rather than every memory
whose payload happens to be a list of positions.

### Adding a memory

For vanilla-backed memory:

1. Register its module in [MemoryModuleTypeRegistry][memory-module-registry], supplying a codec if it must survive
   reload.
2. Declare its wrapper in [MemoryTypeRegistry][memory-registry].
3. Include the module in `BaseVillager.memoryTypes` so the brain knows it. Genuinely unregistered memories silently lose
   writes and fail on reads; declaring a wrapper alone does not register the vanilla storage.

For decaying spatial memory:

1. Declare it in [MemoryTypeRegistry][memory-registry]. Choose retention from how long an observation stays actionable,
   and capacity from the candidate sites consumers need.
2. Include it in `MemoryTypeRegistry.decayingSpatialTypes` so [SensedSiteReader][sensed-site-reader] exposes it to
   planning
   and SIS snapshots. Follow the identifier contract above.

Decaying memory uses the mod's store and needs no vanilla memory-module registration.

## Behavior-status UI

The villager book's Day chapter receives a snapshot naming the villager's running behavior, rather than sharing live
behavior instances with the client. Start with [VillagerDaySnapshotBuilder][snapshot-ui] for the server projection and
[VillagerDaySnapshotPublisher][snapshot-publisher] for publication. Catalog display metadata and localization connect a
registered behavior to that projection.

## Adding a new behavior

Choose the activation path before wiring availability:

| Activation | Wiring |
|---|---|
| Scheduled agenda block | Catalog entry plus profession or universal availability |
| Reactive catalog behavior | Catalog entry plus a [situational rule](behavior_orchestration.md#adding-a-situational-rule); omit pool membership for reactive-only work |
| Combat action | A [combat option](threat_response.md#adding-a-combat-option) creates the action for `CombatForegroundAction` |

For a catalog behavior:

1. If the behavior has settings worth exposing, add its config and provide it through
   [Adding a config](dagger_guide.md#adding-a-config). [HarvestPumpkinConfig][pumpkin-config] shows the
   behavior-specific pattern, and [BehaviorConfigConstants][config-constants] owns the shared identifiers.
2. Implement the behavior with [VillagerStateMachineBehavior][villager-behavior]
   and [BehaviorSupport][behavior-support].
   [IBehavior][behavior-contract] owns the lifecycle contract; [HarvestPumpkinBehavior][pumpkin-behavior] is a
   representative
   implementation. Follow [Bound navigation work](#the-foreground_action_active-latch) when constructing its steps.
   Track everything it changes in the world for the length of the run, as
   [Cleaning up after a run](#cleaning-up-after-a-run) describes. A prop needs an entity type that is never saved, and a
   new kind of change needs an obligation of its own.
3. Add its identity in [BehaviorKey][behavior-key].
4. Add its entry in [BehaviorCatalogModule][catalog-module], including planning and display metadata. Use the
   [planning guidance](#stage-3--planning) when choosing category and intensity.
   For interruption semantics,
   consult [Foreground Sources, Arbitration, and Execution](behavior_orchestration.md#foreground-sources-arbitration-and-execution).
5. Add the display-name key to the [language resources][language-resources]. Confirm that the screen shows a translated
   name and the intended icon.
6. For scheduled work, add profession availability in [PoolModule][pool-module], or universal availability in
   [BehaviorPoolResolver][pool-resolver]. For reactive-only work, wire its situational rule instead.
7. Compile to validate dependency wiring, then exercise the activation path in-game. For scheduled work, confirm both
   plan inclusion and successful execution; for reactive work, trigger its stimulus. Check a missing work site or input,
   interruption, and unreachable targets so wiring success does not hide a behavior that cannot make progress. If the
   behavior tracks a change, also quit mid-run and reopen the world, and walk just out of range and back, and check that
   nothing is left behind.

[p1]: gotchas/sides_and_data.md#p1--entity-constructors-run-on-both-logical-sides
[p17]: gotchas/world_and_saving.md#p17--an-entitys-attachments-are-written-before-addadditionalsavedata
[p37]: gotchas/world_and_saving.md#p37--a-chunks-blocks-and-its-entities-are-saved-separately
[p38]: gotchas/world_and_saving.md#p38--a-chunks-blocks-load-before-its-entities
[p39]: gotchas/world_and_saving.md#p39--an-unload-a-quit-and-a-change-of-dimension-never-call-entityremove
[p40]: gotchas/world_and_saving.md#p40--a-chunk-can-come-back-into-range-without-a-second-chunkeventload
[p41]: gotchas/world_and_saving.md#p41--nosave-removes-an-entity-with-its-chunk-and-overriding-shouldbesaved-does-not
[p45]: gotchas/gameplay.md#p45--a-furnace-updates-its-lit-look-only-when-its-fire-starts-or-stops
[teardown-obligation]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/teardown/TeardownObligation.java
[teardown-scope]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/teardown/TeardownScope.java
[block-obligation]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/teardown/BlockTeardownObligation.java
[leash-obligation]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/teardown/DropLeashObligation.java
[unfinished-teardown]: ../../src/main/java/dev/breezes/settlements/bootstrap/event/UnfinishedTeardownServerEvents.java
[catalog-module]: ../../src/main/java/dev/breezes/settlements/di/modules/server/BehaviorCatalogModule.java
[catalog-entry]: ../../src/main/java/dev/breezes/settlements/di/catalog/BehaviorCatalogEntry.java
[catalog-contract]: ../../src/main/java/dev/breezes/settlements/domain/ai/catalog/IBehaviorCatalog.java
[catalog-impl]: ../../src/main/java/dev/breezes/settlements/application/ai/catalog/BehaviorCatalogImpl.java
[planning-metadata]: ../../src/main/java/dev/breezes/settlements/domain/ai/catalog/BehaviorPlanningMetadata.java
[display-metadata]: ../../src/main/java/dev/breezes/settlements/domain/ai/catalog/BehaviorDisplayMetadata.java
[pool-module]: ../../src/main/java/dev/breezes/settlements/di/modules/server/PoolModule.java
[profession-pool]: ../../src/main/java/dev/breezes/settlements/domain/ai/catalog/ProfessionBehaviorPool.java
[pool-resolver]: ../../src/main/java/dev/breezes/settlements/application/ai/catalog/BehaviorPoolResolver.java
[behavior-key]: ../../src/main/java/dev/breezes/settlements/domain/ai/catalog/BehaviorKey.java
[heuristic-planner]: ../../src/main/java/dev/breezes/settlements/application/ai/planning/HeuristicDayPlanner.java
[planning-lifecycle]: ../../src/main/java/dev/breezes/settlements/application/ai/planning/DailyPlanningLifecycle.java
[rest-day-policy]: ../../src/main/java/dev/breezes/settlements/domain/ai/schedule/RestDayPolicy.java
[planning-bundle]: ../../src/main/java/dev/breezes/settlements/domain/ai/planning/PlanningBundle.java
[agenda-block]: ../../src/main/java/dev/breezes/settlements/domain/ai/planning/AgendaBlock.java
[civil-time]: ../../src/main/java/dev/breezes/settlements/domain/time/CivilTime.java
[game-ticks]: ../../src/main/java/dev/breezes/settlements/domain/time/GameTicks.java
[clock-ticks]: ../../src/main/java/dev/breezes/settlements/domain/time/ClockTicks.java
[plan-request-service]: ../../src/main/java/dev/breezes/settlements/application/ai/planning/PlanRequestService.java
[base-villager]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/entities/villager/BaseVillager.java
[runner-host]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/behavior/foreground/ForegroundActionHostBehavior.java
[planned-source]: ../../src/main/java/dev/breezes/settlements/application/ai/agenda/PlannedBehaviorSource.java
[situational-source]: ../../src/main/java/dev/breezes/settlements/application/ai/situational/SituationalBehaviorSource.java
[foreground-arbiter]: ../../src/main/java/dev/breezes/settlements/application/ai/execution/ForegroundActionArbiter.java
[foreground-executor]: ../../src/main/java/dev/breezes/settlements/application/ai/execution/ForegroundActionExecutor.java
[activity-arbiter]: ../../src/main/java/dev/breezes/settlements/application/ai/brain/ActivityArbiter.java
[navigation-step]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/workflow/steps/concrete/NavigateToTargetStep.java
[pumpkin-behavior]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/usecases/villager/farming/HarvestPumpkinBehavior.java
[ambient-packages]: ../../src/main/java/dev/breezes/settlements/application/ai/brain/VanillaAmbientBehaviorPackages.java
[vanilla-packages]: ../../src/main/java/dev/breezes/settlements/application/ai/brain/VanillaBehaviorPackages.java
[bed-competitor]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/behavior/home/BedCompetitorScan.java
[home-validator]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/behavior/home/ValidateNearbyHome.java
[abstract-sensor]: ../../src/main/java/dev/breezes/settlements/application/ai/sensors/AbstractSensor.java
[sensor-module]: ../../src/main/java/dev/breezes/settlements/di/modules/server/SensorCatalogModule.java
[sensor-registry]: ../../src/main/java/dev/breezes/settlements/bootstrap/registry/sensors/SensorTypeRegistry.java
[villager-brain]: ../../src/main/java/dev/breezes/settlements/application/ai/brain/VillagerBrain.java
[resource-index]: ../../src/main/java/dev/breezes/settlements/application/ai/sensors/WorldResourceIndex.java
[resource-sensor]: ../../src/main/java/dev/breezes/settlements/application/ai/sensors/BlockResourceSensor.java
[index-refresher]: ../../src/main/java/dev/breezes/settlements/application/ai/sensors/ResourceIndexRefresher.java
[block-matchers]: ../../src/main/java/dev/breezes/settlements/domain/world/blocks/BlockMatchers.java
[block-matcher]: ../../src/main/java/dev/breezes/settlements/domain/world/blocks/BlockMatcher.java
[site-precondition]: ../../src/main/java/dev/breezes/settlements/domain/ai/conditions/KnownBlockSitesPrecondition.java
[site-resolver]: ../../src/main/java/dev/breezes/settlements/application/ai/targeting/BlockMemoryTargetResolver.java
[memory-type]: ../../src/main/java/dev/breezes/settlements/domain/ai/memory/MemoryType.java
[memory-registry]: ../../src/main/java/dev/breezes/settlements/domain/ai/memory/MemoryTypeRegistry.java
[memory-module-registry]: ../../src/main/java/dev/breezes/settlements/bootstrap/registry/memory/MemoryModuleTypeRegistry.java
[memory-store]: ../../src/main/java/dev/breezes/settlements/domain/ai/memory/SettlementsMemoryStore.java
[pet-ownership]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/persistence/PetOwnershipSavedData.java
[villager-pet]: ../../src/main/java/dev/breezes/settlements/infrastructure/minecraft/entities/pet/VillagerPet.java
[sensed-site-reader]: ../../src/main/java/dev/breezes/settlements/application/ai/memory/SensedSiteReader.java
[snapshot-assembler]: ../../src/main/java/dev/breezes/settlements/application/ai/inference/grounding/SnapshotAssembler.java
[snapshot-ui]: ../../src/main/java/dev/breezes/settlements/application/ui/book/day/VillagerDaySnapshotBuilder.java
[snapshot-publisher]: ../../src/main/java/dev/breezes/settlements/application/ui/book/day/VillagerDaySnapshotPublisher.java
[pumpkin-config]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/usecases/villager/farming/HarvestPumpkinConfig.java
[config-constants]: ../../src/main/java/dev/breezes/settlements/application/config/constants/BehaviorConfigConstants.java
[villager-behavior]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/runtime/VillagerStateMachineBehavior.java
[behavior-support]: ../../src/main/java/dev/breezes/settlements/application/ai/behavior/runtime/BehaviorSupport.java
[behavior-contract]: ../../src/main/java/dev/breezes/settlements/domain/ai/behavior/contracts/IBehavior.java
[language-resources]: ../../src/main/resources/assets/settlements/lang/
