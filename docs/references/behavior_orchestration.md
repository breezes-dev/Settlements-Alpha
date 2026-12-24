# Behavior Orchestration Framework

This document describes how Settlements villagers are orchestrated across activity contexts — how the
foreground, the scripted social-cue lane, and the vanilla ambient background coexist within
the same server tick without conflicting over movement, interaction, or navigation targets.

For the plan-generation internals (behavior catalog, pool resolution, agenda layout), see
[`behavior_system.md`](behavior_system.md). For how a villager decides to fight or flee, and how a fight is carried
out, see [`threat_response.md`](threat_response.md).

---

## Overview

Villager intelligence in Settlements runs as several concurrent lanes on the vanilla brain plus a few pre- and
post-brain ticks driven directly from `BaseVillager.customServerAiStep()`:

1. **Foreground** — at most one installed run per villager, started, ticked, and stopped by `ForegroundActionExecutor`
   inside `ForegroundActionHostBehavior`. Two sources propose what it runs. `PlannedBehaviorSource` offers the next
   action of the villager's installed agenda. `SituationalBehaviorSource` offers an action a `SituationalRule` warrants
   when a stimulus arrives — a threat the villager has chosen to fight, a trade or courtship invite to accept, a
   demanded item spotted nearby, a seller of a wanted item in view, a raid duty. `ForegroundActionArbiter` decides which
   proposal starts and whether the installed run yields. See
   [Foreground Sources, Arbitration, and Execution](#foreground-sources-arbitration-and-execution).
2. **Background (activity-ambient)** — contextual vanilla behaviors registered under the active activity fill the
   villager's time when the foreground is not occupying a resource channel. They own what the villager *feels like*
   during that time (strolling near the job site during work hours, gathering at the bell during social hours, wandering
   idly otherwise).
3. **Ambient social presentation (SocialCue)** — ticked *after* the brain each server tick. Scripted gaze, gesture, and
   speech-bubble beats, arbitrated per body channel so a villager can present socially while working.
   See [Ambient Social Cue Lane](#ambient-social-cue-lane) below.

`ForegroundActionHostBehavior` lives in `Activity.CORE` at priority 20 and ticks every server tick regardless of which
activity is
asserted. Which activity that is belongs to `ActivityArbiter`, which derives it from the villager's threat verdict, any
raid or bell, and its plan (see [Activity Arbitration](#activity-arbitration)). The active activity's behaviors provide
the background layer.

`BaseVillager.customServerAiStep()` runs these in order each server tick:

1. `settlementsBrain.preVanillaAiStep()` — decisions every vanilla behavior must read fresh this tick: the threat
   assessment, then the activity arbiter, which answers that assessment's verdict. Moved after the vanilla brain, a
   decision would reach those behaviors a tick late.
2. `super.customServerAiStep()` — vanilla sensors and the vanilla `Brain` tick, which is where
   `ForegroundActionHostBehavior` runs (expanded below).
3. `settlementsBrain.postVanillaAiStep()` — the mod-native sensor pass (see
   [`behavior_system.md`](behavior_system.md#sensors-the-read-side)).
4. `tickSocialCue()` — `SocialCueArbiter`; see [Ambient Social Cue Lane](#ambient-social-cue-lane).
5. `tickPerception()` — `PerceptionPipeline`, throttled, and skipped entirely while the MONOLOGUE capability is off.

Name synchronization is independent of the AI pass, so disabled AI does not prevent name assignment after an empty
datapack pool recovers.

**SocialCue must tick after the brain.** Cue admission compares a cue's channels against the channels the running
behavior holds, and that descriptor is written during the brain tick.

The perception pass is dormant: `WorldEventBus` has no producers, so nothing reaches a villager through it. The bus and
pipeline are kept whole because the append-and-cursor contract is the seam a redesigned emission path plugs back into;
their own Javadoc and TODOs own that state. A one-time cursor seed (`seedEventCursorOnFirstTick`) runs between steps 1
and 2 on the villager's first step, under the same capability as step 5.

The activity the arbiter selects in step 1 decides what the vanilla brain tick in step 2 does:

```mermaid
flowchart TD
    ARB["ActivityArbiter<br/>preVanillaAiStep, after the threat assessment"]
    ARB -->|" setActiveActivityIfPossible "| ACT
    CORE["Activity.CORE — always runs"]
    CORE --> VAN["vanilla @ 0<br/>Swim, InteractWithBarriers, LookAtTargetSink, WakeUp, ..."]
    CORE --> FAH["ForegroundActionHostBehavior @ 20<br/>foreground arbitration and execution"]
    ACT{"Active non-core activity"}
    ACT --> MANAGED["WORK · MEET · IDLE<br/>gated vanilla ambient life; planned work admitted"]
    ACT --> REST["REST<br/>ungated vanilla ambient life; planned work admitted only within an agenda's waking window"]
    ACT --> REACTIVE["Reactive activities<br/>vanilla packages; planned work not admitted;<br/>situational tiers below DUTY refused"]
```

Ambient behavior membership per activity lives in `VanillaAmbientBehaviorPackages`; the reactive activities' packages
live in `VanillaBehaviorPackages`, except COMBAT's, which is empty because `CombatForegroundAction` owns a fighting
villager (see [`threat_response.md`](threat_response.md#combat)).

A reactive activity is outside `ForegroundActionHostBehavior.DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK`, so it admits
no planned work: a planned run in progress is stopped, and the occurrence it ran is finished rather than retried. A
situational run the new activity still admits keeps running or starts, as the host's arbitration below decides.

A situational rule is *not* a vanilla brain override and *not* a new activity. It runs inside the host's tick, so it can
start under any activity its rule and tier admit. See
[Foreground Sources, Arbitration, and Execution](#foreground-sources-arbitration-and-execution) below.

---

## Key Concepts

### ForegroundActionHostBehavior

**File:** `infrastructure/minecraft/behavior/foreground/ForegroundActionHostBehavior.java`

A `Behavior<Villager>` registered in `Activity.CORE` at priority 20. It drives `ForegroundActionArbiter` on every
server tick. It is only registered for **adult** villagers (`if (!this.isBaby())` in
`BaseVillager.registerBrainGoals()`); babies stay on the vanilla baby packages.

| Property | Behavior |
|----------|----------|
| `timedOut()` | Always `false` — the behavior never expires by timeout. |
| `canStillUse()` | Always `true` — the behavior never yields to vanilla's lifecycle management, which would retire the installed run. |
| `checkExtraStartConditions()` | Guards on: entity is `BaseVillager`. |
| `tick()` | See below. |
| `stop()` | Stops the installed run with `RUNTIME_RETIRED`, then recomputes `FOREGROUND_ACTION_ACTIVE`. |

The host does not plan. `DailyPlanningLifecycle` runs from `VillagerBrain.preVanillaAiStep` before the activity is
derived and before the host ticks, so the activity, the waking window, and arbitration read one bundle in a tick, in
every activity. Agenda maintenance and planned admission have separate owners; see [Planned work](#planned-work).

The host passes the same game time and day time through maintenance, arbitration, and execution so those components
agree on the current moment. It derives `FOREGROUND_ACTION_ACTIVE` after arbitration so the latch reflects the resulting
installed run. See [Arbitration](#arbitration) for the execution rules.

There is no safety check of its own. Danger reaches the foreground only as a reactive activity: that activity does not
admit planned work, and it admits a situational run only when the run's tier and rule allow it (see
[Tiers and precedence](#tiers-and-precedence)). A separate hurt-or-hostile check would be a second opinion on danger
that disagrees with the threat assessment, for example about damage the assessment deliberately ignores.

`Brain.stopAll` reaches the host's `stop()` at death (`BaseVillager.die`), on removal (`BaseVillager.remove`), and on a
brain refresh (`BaseVillager.refreshBrain`), so the installed run is retired with cleanup before the brain is rebuilt. A
chunk unload or dimension change removes the entity without `remove`, so the run never stops. What it left in the world
is undone without it; see [Cleaning up after a run](behavior_system.md#cleaning-up-after-a-run).

`ForegroundActionHostBehavior` is retrieved from an **unscoped** `Provider<ForegroundActionHostBehavior>` inside
`BaseVillager.registerBrainGoals()`. Unscoped is load-bearing: a vanilla `Behavior` holds per-entity status, so every
villager must get its own instance — a `@ServerScope` binding here would share one across the whole server.
`ForegroundActionArbiter` and `ForegroundActionExecutor` are themselves `@ServerScope` singletons
injected into that per-entity instance; per-villager state lives on the villager's brain (`foregroundExecution()`,
`cadenceFacts()`, and `situationalProbeClocks()`), not on them.

### Activity Arbitration

**File:** `application/ai/brain/ActivityArbiter.java`

The single source of a villager's non-core activity, adults and babies alike. `VillagerBrain` constructs one per
villager (plain `new`, not Dagger: it holds that villager's evaluation state) and ticks it from `preVanillaAiStep()`
right after
the threat assessment, so the activity answers the verdict made that tick.

It is **level-triggered**: each evaluation derives the desired activity from current state alone and asserts it. No
activity has an exit behavior, so a reactive activity ends at the first evaluation after its cause is gone. Edge-
triggered entry with per-activity exits was rejected because one missed exit strands a villager in that activity.

**Precedence (first match wins):**

1. A COMBAT verdict → `COMBAT`, ahead of every raid row, so a villager that fights is never sent to shelter by a live
   wave.
2. A PANIC verdict during a live raid wave → `RAID_HIDE`: a villager that will not fight shelters instead of fleeing
   among the raiders.
3. A PANIC verdict → `PANIC`.
4. A raid at the villager's position, read from `Raid` directly: won → `RAID_CELEBRATE`; a wave live → `RAID_HIDE`;
   before the first wave or between waves → `PRE_RAID`. A stopped or lost raid counts as no raid.
5. A bell heard recently, with no raid → `HIDE`.
6. Otherwise the daily context, below.

How the verdict itself is reached is in [`threat_response.md`](threat_response.md#the-assessment).

The raid outranks the bell because `HIDE` ends on its own timer, which must not end shelter partway through a wave.
The bell row is bounded by vanilla's own hiding timeout, because vanilla only ends hiding for a villager that found a
hiding place. The arbiter never changes the brain's default activity.

The reactive activities — those that answer danger, a raid or a bell — are whatever `ActivityArbiter.isReactive`
accepts, the authority that situational admission reads. The Settlements-owned ones are registered in
`ActivityRegistry`;
the rest are vanilla.

**Throttling.** An evaluation runs on a staggered cadence, on a verdict change, when the installed foreground run has
changed, or when another writer has changed the activity since the last evaluation; any other tick costs a few
comparisons. The run is compared by reference, so a planned run's activity is set before the run first advances and
the background returns as soon as a run ends. The activity is set only when it differs from the active one. A few
vanilla behaviors that remain in the packages still update the activity from the schedule (hiding ending, a
celebration stopping); the arbiter sees the change and re-derives on the next tick, so those cost at most a one-tick
blip.

Switching activity does not stop running vanilla behaviors; they run until their own stop conditions. Any code that
switches a villager into an activity which must take over its movement has to clear the previous activity's targets
itself, as the arbiter does on entering PANIC or COMBAT.

**Daily context — babies** is their vanilla schedule's activity at the current day time, the same lookup the brain
makes when it updates from its schedule. Baby packages therefore carry no `UpdateActivityFromSchedule`.

**Daily context — adults (evaluated in order):**

| Condition | Target activity |
|-----------|----------------|
| Now is outside the installed agenda's exact waking window (before the wake or at or past the bedtime) | `Activity.REST` |
| A planned run is installed | the activity of its `BehaviorCategory`: `WORK` to `WORK`, `SOCIAL` to `MEET`, `LEISURE` to `IDLE`; `COMBAT` holds none |
| A situational run is installed | the daily activity that was active when it was installed, held until the installed run changes; none when it was installed during a reactive activity |
| Otherwise | the installed agenda's background activity at now, below |

Every adult has an installed agenda here, because the planning lifecycle adopts a bundle before the activity is derived;
an adult without one is a state error. The first row comes before the installed run, so bedtime owns the boundary and a
stale run cannot keep a villager out of REST overnight. A situational run holds the activity it was admitted in rather
than one derived from its category: its admission rule already decided that activity, and a category-derived activity
could switch the run into one its rule does not admit.

All comparisons happen in **civil time** (`domain/time/CivilTime.java`) — tick 0 is midnight and the axis never wraps —
so an authored day is a plain forward interval and no comparison here needs modular arithmetic. The pre-wake arm of the
REST check exists for exactly that reason: a freshly regenerated plan ticked in the sliver before its own wake tick
reaches REST directly instead of being folded past bedtime by a wraparound.

**Derived rhythm.** `BackgroundActivityRhythm` (`domain/ai/schedule/`) is the one rule that divides a waking window into
IDLE, then WORK, then MEET. It takes a `ScheduleProfile`, the day type, the WILL gene value, and a wake and bedtime,
and answers the activity at a civil time. A rest day or a nitwit's day has no WORK stretch. The heuristic planner
derives one from the nominal wake and bedtime to lay out its agenda, and an installed agenda holds the one derived from
its bundle's exact wake and bedtime.

**Agenda background.** An agenda block may name a background intention. The background activity at a moment is the
intention of the block containing it (the last block anchored at or before the moment) when that block names one,
otherwise the rhythm's activity. It depends only on the moment, so it agrees with anchors whatever the observation
timing. A block anchored before the exact wake contains the moments after the wake until the next anchor.

### FOREGROUND_ACTION_ACTIVE Memory

**Registry:** `domain/ai/memory/MemoryTypeRegistry.java`

Defined as a `MemoryType<Boolean>` backed by `MemoryModuleTypeRegistry.FOREGROUND_ACTION_ACTIVE`
(the `DeferredRegister<MemoryModuleType<?>>` entry lives in
`bootstrap/registry/memory/MemoryModuleTypeRegistry.java`). It has no codec, so it is never saved.

**Ownership: `ForegroundActionHostBehavior` alone, as a derived value.** It recomputes the memory after every tick and
after `stop()` from whether the villager's `ForegroundActionExecutionState` has an installed run: present while any run
is installed, planned or situational, absent otherwise. `ForegroundActionArbiter` and the executor never
write it.

Deriving it from current state, rather than setting and clearing it where work starts and ends, leaves no exit path — a
displacement, a failed start, an abort — that can strand it set and shut ambient life off.

Ambient behaviors wrapped by `AmbientBehaviors.gated(...)` require `FOREGROUND_ACTION_ACTIVE:
VALUE_ABSENT` as a precondition. This means they only activate while no run is installed, at any point in a block,
and they never compete with a run for walk targets, look targets, or interaction locks.

**Explicit design decision:** the flag is binary (occupied / not occupied) rather than per-channel. Per-channel gating —
where, for example, an ambient movement behavior could run alongside a run that claims only
`BehaviorChannel.COGNITION` — is the intended future upgrade path. The
`BehaviorChannel` declarations already exist on `BehaviorPlanningMetadata` and the
[SocialCue lane](#ambient-social-cue-lane) already arbitrates on them, but the foreground/ambient boundary is still
governed by the binary flag.

### AmbientBehaviors

**File:** `infrastructure/minecraft/behavior/ambient/AmbientBehaviors.java`

A utility class with a single static factory method that wraps any vanilla `BehaviorControl` with the
`FOREGROUND_ACTION_ACTIVE: VALUE_ABSENT` precondition gate:

```java
// Wraps a vanilla BehaviorControl so it only activates when no foreground run is installed
public static <T extends LivingEntity> BehaviorControl<T> gated(@Nonnull BehaviorControl<? super T> behavior)
```

Ambient behaviors under `Activity.WORK`, `Activity.MEET`, and `Activity.IDLE` go through this wrapper, with a small
deliberate exception set. `Activity.REST` behaviors are registered directly without gating: a planned run installed
during a daytime REST moves the villager out of REST on the next tick, and no situational rule may admit REST (see
[Tiers and precedence](#tiers-and-precedence)). The movement behaviors of `PRE_RAID` and `RAID_HIDE` go through it too,
although planned work is not admitted there either: a `DUTY` run can occur in those activities, and the gate keeps
vanilla from re-targeting it (see [Reactive and Baby Activities](#reactive-and-baby-activities)).

Three kinds of entry are registered without the wrapper under WORK / MEET / IDLE. `ShowTradesBetweenActions`, which
holds up a villager's trades to a player it is looking at, checks the latch itself. The wrapper checks it only when a
behavior starts, and a trade display that is already running would empty the villager's hand of the item a new action
just took out. This has no effect on trading, since a player opens the trade screen by interacting with the villager,
whatever the villager is doing. The look behaviors and `ValidateNearbyPoi` are also bare, with no comment recording
whether that is deliberate — treat them as unreviewed rather than as a documented exemption before copying the pattern.

For the ambient behaviors registered under each activity, see `VanillaAmbientBehaviorPackages`
(`application/ai/brain/VanillaAmbientBehaviorPackages.java`).

### Day-Plan Activity Set

`ForegroundActionHostBehavior.DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK` — `{Activity.WORK, Activity.MEET,
Activity.IDLE}` — defines the ordinary activities that admit planned work. These are stock vanilla `Activity` values.
This set governs planned work only; a situational run is not gated by it. It is admitted by its rule together with its
tier's rule (see
[Tiers and precedence](#tiers-and-precedence)).

Adults are still given a `Schedule` — `ScheduleRegistry.SETTLEMENTS_SCHEDULE`, a stub that asserts
`Activity.IDLE` at noon and nothing else — only because the vanilla brain requires a non-null one. It drives no
transition; `ActivityArbiter` does. A vanilla behavior that updates from the schedule lands on the stub until the
arbiter re-derives on the next tick.

`Activity.REST` is deliberately excluded from this set, but the host also admits planned work in REST while the villager
is within its installed agenda's exact waking window. REST there is usually a nap from a REST background intention. It
can also be the night's REST lasting until the arbiter's next evaluation after the exact wake, or a foreign write the
arbiter overrides on its next tick. A due planned action may start from any of them, so a villager still asleep at the
exact wake gets up for its first block. The host combines these admission rules in `activityAdmitsPlanned`; agenda
maintenance is independent of that value (see [Planned work](#planned-work)). REST outside the waking window, danger,
raids, the bell, and duties stay excluded. `ActivityArbiter` transitions to REST outside the authored day, and vanilla's
`WakeUp` (already in CORE) wakes the villager whenever any other activity is selected, so a planned run installed during
a nap moves the villager to the run's activity and REST returns when the run ends. An agenda has no sleep
block: sleep timing is a biological schedule concern, so the bundle's `DaySleepSchedule`, which the heuristic planner or
SIS authors with each day, owns it instead of a task in the agenda.

---

## Foreground Sources, Arbitration, and Execution

A villager has at most one foreground run installed. Two sources propose what it runs, arbitration decides which
proposal starts and whether the installed run yields, and one executor starts, ticks, and stops the run and records how
it ended. A situational rule is not a vanilla brain override and not a new activity. Everything rides inside
`ForegroundActionHostBehavior`, so a run can start under any activity that its rule and tier admit, and every run
bounds its own work in time so a wedged one never freezes the villager.

### Where it runs

`ForegroundActionHostBehavior.tick()` calls `ForegroundActionArbiter.tick()`, which advances the situational probe
clocks and then the agenda, then acts on the installed run and on any proposals in the same tick. Advancing never
executes a behavior; execution is the executor's alone.

**Files:** `application/ai/execution/` holds the proposals, `ForegroundActionArbiter`, `ForegroundActionExecutor`, and
the per-villager `ForegroundActionExecutionState` that owns the installed run (held on the villager's brain).
`application/ai/situational/` holds the rules and `SituationalBehaviorSource`; `application/ai/agenda/` holds
`PlannedBehaviorSource` and the per-villager agenda execution state it drives. The tier, mode, and ordering rules live
in `domain/ai/situational/`.

### Proposals and runs

A source only proposes; it never starts, ticks, or stops a behavior.

- **Planned.** The current block's authored action, followed by actions selected from its gap filling. A block with no
  action begins gap filling when it becomes current. The proposal carries an occurrence that reports how the attempt
  ended to the agenda that created it.
- **Situational.** A rule's request for a catalog behavior, or for an action the rule built itself when the work is not
  one catalog behavior, as a fight is not. A situational proposal carries the rule that admitted it, and its tier is
  that rule's, so a rule cannot hand arbitration another tier.

The executor installs a proposal as the villager's run. Every run advances one step per server tick in simulation time,
so frozen daylight does not pause it and a forward clock jump does not feed it one large step. Every run has a ceiling
in simulation time, and every ending, whether completion, a ceiling, an exception, a displacement, or a retirement, maps
to one ending reason and produces at most one outcome. The outcome is published after the run is cleared, as an
`EndedAction` on `VillagerActionEndedEvent`, beside the facts only the proposal knows: the villager's reason, whom the
action was for, and a planned action's agenda installation. A planned occurrence is told how its attempt ended, and
nothing requeues it, so a finished attempt is not
repeated. The execution state also records when and how every installed run ended, which the agenda uses to space the
next planned action. A run that never started installs nothing and is not recorded.

### Tiers and precedence

`SituationalRule` owns the shared tier, admission, and cadence contract. `CodeOwnedSituationalRule` provides rules that
are always considered, while `IntentionSituationalRule` binds a catalog `BehaviorKey` to a rule selected by the
villager's adopted situational-intention list. The tier set is closed; adding one is a design change.

| Tier | Meaning |
|------|---------|
| `EMERGENCY` | Execution that must win over everything, protected planned work included. |
| `DUTY` | A role the villager performs during a reactive activity, such as a raid. |
| `REACTIVE` | Answering another party's request, such as an invite. |
| `OPPORTUNISTIC` | Self-care and discretionary opportunities. |

Within each tier, the source considers the code-owned rules in module order, followed by the villager's adopted
invocations in list order. At server startup, the catalog's situational descriptors and registered intention rules
must match one to one by behavior key.

A tier below `DUTY` is never admitted during a reactive activity (`ActivityArbiter.isReactive`). The rule lives in
`ForegroundActionArbitrationRules`, and `SituationalBehaviorSource` applies it together with the rule's own
`isAdmissibleDuring`, for starting and for staying installed alike, so no rule restates it. That rule, not a safety
check, keeps ordinary situational runs from running through danger, a raid or a bell. A rule's `isAdmissibleDuring` can
only narrow admission further. A `DUTY` rule must narrow it to the reactive activities it serves, because its tier is
admitted during all of them, `COMBAT` and `PANIC` included.

**No rule may admit REST, answering an invite included.** REST's behaviors walk the villager home and put it to bed
whether or not a run is installed, so a run that also moves the villager can keep steering it after it lies down, which
can cost it its bed (see [Vanilla brain integration][brain-integration]). A villager therefore neither accepts nor
receives trade and courtship invites while it rests, daytime naps included. An initiator calls off a trade that is not
settled, or a courtship that has not begun, when its partner goes to rest.

### Admission modes

Each rule also declares an admission mode, separate from its tier. A `WHEN_FREE` rule is considered only while the
villager has no run installed, so a busy villager never evaluates its trigger. A `MAY_INTERRUPT` rule may also compete
with the run in progress, subject to the rules below. The mode belongs to the rule, not to the behavior it requests, so
two rules can request one behavior with different permissions.

Adopted intentions pass through the same gates as code-owned rules.

A `WHEN_FREE` rule below `DUTY` yields to a due block action while the activity admits planned work, so opportunistic
work cannot starve the authored action. After the rule requests a catalog behavior, the request is passed over unless
the behavior's estimated duration fits before the next agenda anchor or the exact bedtime. A behavior the catalog
does not describe, and an action the rule built itself, is
not fit-checked. Neither gate applies to `DUTY` and `EMERGENCY` rules, to `MAY_INTERRUPT` rules, or to a villager with
no
agenda installed.

### Arbitration

Each tick `ForegroundActionArbiter` applies these rules, in this order:

- **Deadlines, every tick.** An installed run that has reached its civil cap or its ceiling ends with that reason before
  its activity is checked. At the bedtime the cap and the switch to night REST fall due together, and the cap is why
  the run ends. The villager is free from the next tick.
- **Activity admission, every tick.** An installed run its activity no longer admits is stopped with
  `ACTIVITY_NO_LONGER_ADMITS`. A planned run is admitted in WORK, MEET, and IDLE, and in REST within the installed
  agenda's exact waking window. A situational run needs both its tier's admission and its rule's. The villager is then
  free for the rest of the tick.
- **Nothing installed.** Due rules of either mode are considered in rank order. The first request that passes the
  gates goes to the executor. If the executor refuses it, arbitration proceeds to the agenda where planned work is
  admitted.
- **Planned run installed.** Only due `MAY_INTERRUPT` rules may displace it, and only those whose tier passes the
  planned behavior's protection: a non-interruptible behavior admits `EMERGENCY` alone.
- **Situational run installed.** Only due `MAY_INTERRUPT` rules of a strictly higher tier may displace it. A rule of the
  same tier never does, whatever its place in the list.
- **Planned proposals never displace anything.**
- **Displacement is atomic.** The candidate's preconditions are checked first, and the installed run keeps running if
  they fail. Only then does the installed run end with `DISPLACED_BY_ANOTHER_ACTION`, naming the candidate's behavior,
  and the candidate start. A candidate whose start then throws leaves the displaced run gone.
- **A run is not ticked on the tick it starts or is displaced.**

A rule's trigger is evaluated only when its **probe clock** is due. Each villager has one clock per rule, staggered so a
village does not probe on one tick, and counted in simulation time. Intention entries using the same rule share its
clock. Its first evaluation restarts that clock and later entries can still be considered on that tick. A clock
that comes due while its rule cannot be considered - a `WHEN_FREE` rule while the villager is busy, a tier that cannot
displace, an activity that does not admit
the rule — stays due and is consumed only when the trigger is evaluated. A villager that becomes free therefore
reconsiders its due rules at once, and an evaluation that finds nothing still waits a full interval. Each rule's
interval
is its own, so a slow probe never delays another rule's discovery.

### Cadence

Three separate things space a situational rule's actions, and none stands in for another:

- The **probe clock** limits how often the trigger is evaluated. It says nothing about what the behavior has done.
- A **repetition spacing** keeps the behavior from repeating after it has had its effect, or after a run of it ended.
- An **attempt throttle** keeps the rule from retrying soon after a failed attempt.

A rule declares the last two in `cadence()`: the behavior whose facts it reads, an optional spacing anchored at the
effect or at the run ending, and an optional throttle, each a length or a range. A rule that declares none returns
`SituationalCadence.NONE`. `SituationalBehaviorSource` checks the declaration after the rule is admissible and its clock
is due, and before the trigger runs. A waiting rule keeps its due clock, like any rule that cannot be considered, so its
trigger runs on the first tick its wait has ended. The trigger itself never checks a wait.

The facts live on the villager's brain, in `BehaviorCadenceFacts`, per behavior key. For each key it keeps the latest
mark of three kinds: an effect committed, a started run ended for any reason, and an attempt failed. A mark is the game
time it was recorded at, plus a random variation drawn once at that moment. A wait over a range takes one length per
mark, so repeated checks agree, and a later fact of another kind neither shortens nor re-rolls an earlier wait. Planned
and situational runs of one behavior share its facts. The records are transient.

`ForegroundActionExecutionState` is the only writer. It records a failed attempt for every admitted attempt that does
not start, a run ending for every started run, and whatever the action reports. A catalog behavior reports through
`BehaviorContext`: an effect committed when the effect a spacing should count from takes hold, and a failed attempt when
it cannot do its work. A run that a step fails reports a failed attempt on its own, so an unreachable target or a
timed-out approach needs no report. A behavior reports a failed attempt explicitly only when it stops without failing a
step, such as a failed pre-tick guard or a clean end after an empty cast. The state collects the reports after each
start, advance, and stop and stamps them with that call's game time, so presentation that continues after an effect
never delays a wait anchored at the effect. A behavior reports nothing when the situation it acts in has ended, such as
a raid wave that ended before the cast, and ends cleanly, which adds no wait. An action with no catalog key, such as
combat, produces no facts.

### Planned work

`DailyPlanningLifecycle` runs once per tick for each adult, from `VillagerBrain.preVanillaAiStep` after the threat
assessment and before the activity is derived. It drains the villager's mailbox, promotes tomorrow's staged result when
the clock reaches its day, covers a day that has no bundle, and requests tomorrow's plan on the tick after the agenda
has advanced to the exact bedtime, so the blocks resolved at the bedtime reach that request. Each request it issues is
answered at once with the heuristic day: the requested wake, a valid later bedtime, the profile's next wake, and an
agenda and situational intention list. A higher-ranked result for the same generation replaces it, including a result
staged for tomorrow before the day is promoted.

Every adopted bundle goes through one method. It installs the agenda, swaps the compiled intention list in the
villager's brain, and shortens the installed run's civil cap where applicable. An installed run keeps the proposal
it started with. Rule clocks and cadence facts survive adoption. A tick that replaces the held bundle posts one
`VillagerPlanAdoptedEvent` once adoption has completed, carrying the bundle it replaced, which is null when the
villager held none. The lifecycle's
per-villager state is `IVillagerBrain.dailyPlanning()`, and a brain refresh resets it. The state lives and dies with the
entity object. A villager whose chunk leaves tracking and returns before it unloads is the same object and keeps its
state. A result for a villager that was removed, unloaded, or moved to another dimension reaches only the old object,
which never ticks again.

A clock jump is a day-time observation that moves backward, or forward by more than the level's day-time rate can
explain in one tick. Each villager compares its own consecutive observations against the level's rate, so a frozen
day cycle is ordinary and neither the daylight rule nor game time is read. A villager that stops ticking while the
clock runs, as when its chunk leaves tracking and returns, sees a forward jump on its next tick. On a jump the lifecycle
first stops the
installed run with `CLOCK_JUMP_DETECTED`, before adoption and before any deadline is checked, so the run's outcome
ends at the post-jump clock and the villager is free in the same tick. Planning follows calendar days alone: a jump
inside the adopted day keeps its bundle and generation, a jump into the staged day promotes the staged result, and
any other landing day regenerates. A request for a skipped or rewound day is discarded or expires, and a late result
for its generation is stale.

The agenda execution state owns what planned work runs. `PlannedBehaviorSource` keeps it current on every tick in every
activity, publishes the outcomes of authored behaviors whose start windows ended, and proposes the next planned action
only while the activity admits planned work. Breaks and ambient pauses use simulation time, so frozen daylight does
not prevent them from ending or filler from advancing.

Within an installed agenda, blocks become current in order, at most once each. Backward civil-clock movement preserves
that agenda's progress: finished work stays finished, and resolved blocks do not become current again. Before the
current block's window, planned selection is suspended and the block's action does not delay free-time work. Selection
resumes with the same progress when the clock returns to the window. Every unresolved block expires by the exact
bedtime, including blocks that never became current. An authored action that expires unstarted carries the blocker seen
on that tick. The activity counts as that blocker only when it is reactive: at the bedtime, night REST is the day
ending, not displaced work, and it can replace the daytime activity on that tick or a moment later.

Every run except a `DUTY` or `EMERGENCY` situational run gets a civil cap when it is installed: the cap of the first
unresolved block whose window begins after the run's start, or the exact bedtime when there is none. A block's window
begins at its anchor or the exact wake, whichever is later, and its cap is its anchor plus its lateness, no later than
its end and never before the window begins. A block wholly outside the waking window does not cap. A start at or after
the exact bedtime gets no cap. Adopting a replacement bundle recomputes the cap for the run's own start and keeps
whichever is earlier. The cap ends the run through the ordinary deadline path, which runs the action's cleanup even when
the behavior is protected from ordinary overrides.

### Situational rules

`SituationalRule` declares the shared tier, admission mode, activity restriction, probe interval, and cadence.
`CodeOwnedSituationalRule` evaluates the villager's current state, and `IntentionSituationalRule` also receives the
adopted invocation. Both return null when their trigger finds no opportunity. The executor passes a catalog
proposal's invocation and any selected entity target to its factory as a `BehaviorCreationRequest`.

An intention rule that acts on an entity discovers it from `NEARBY_SENSED_ENTITIES` rather than scanning the world,
applies the invocation's target type filter, which only narrows, and passes the entity it chose as the selected target.
The behavior it requests acts on that entity and re-checks it, and never searches for a replacement.

A behavior checks and spends the supplies an effect uses at the moment the effect happens, never on the strength of
what it found at selection or start. A run whose supply is gone by then fails rather than producing the effect.

A rule must never read `FOREGROUND_ACTION_ACTIVE` to decide whether to fire. The memory reports installed runs, so it
is this lane's output, not an input. A rule that must yield to a run in progress declares `WHEN_FREE` rather than
checking for one.

### Target claims

A rule whose runs approach a target that several villagers could choose together declares an `InteractionCategory`
through `claimCategory()`. The executor takes the proposal's selected target in that category as soon as the run
installs, and `InteractionTargetClaims` holds it under the target's UUID until the run ends for any reason. The rule
skips targets the service reports held, and a conflicting acquire is a contract violation that throws. Claims in
different categories do not conflict, and a rule that declares no category, such as golem repair, lets several villagers
approach one target.

A claim holds its owning run's id and a copy of the run's effective deadline as of acquire, never the run, so it reaches
no villager or level. A civil cap shortened after the claim was taken does not shorten the claim; the live run ends at
the cap and releases its claim by id. A claim is expired once its copied deadline reaches either limit. Frozen daylight
never reaches a civil cap, so only the simulation ceiling ends such a claim. This bounds a run that a chunk unload or
a dimension change dropped without stopping it. Expired claims are removed when another claim is taken, so the service
needs no tick. Claims are transient and never saved.

### Where the stimuli come from

Rules poll live villager or world state, sensor memories, and session registries. A registry owns first-accept-wins
offers so that two readers of the same invitation cannot both claim it.

A sensor that feeds a rule remembers its targets, such as the seller or the dropped items, rather than a flag that some
exist. The behavior the rule requests re-checks the remembered target and gives up when it no longer holds, rather
than searching again. That keeps the sensor the one place a target is chosen: a second search could settle on a
different target, and it would repeat the sensor's most expensive work, such as path searches, on the tick the run
starts. A remembered target can be up to one scan old, so the re-check is required.

Once arbitration selects a catalog request, the executor creates a fresh behavior and checks its preconditions.
The behavior revalidates any supplied target and checks reach at start. The rule evaluates whether there is work to do
before it requests the behavior. Waits between attempts belong to the requesting rule's [cadence](#cadence).

TODO: add player-requested actions through debug commands and dialogue so a player can direct a villager to perform a
specific behavior immediately, such as asking a farmer to harvest pumpkins.

### Combat

A fight is the one `EMERGENCY` rule: `CombatSituationalRule` hands a villager whose verdict is COMBAT a prepared
`CombatForegroundAction`, which holds the villager across successive combat actions for as long as the verdict lasts.
The run's ceiling ends a long fight, and the rule's next probe admits it again if combat is still warranted. The action,
its combat actions and the combat options are in [`threat_response.md`](threat_response.md#combat).

### Raid duties

A raid duty is a `DUTY` rule narrowed to the raid activity it serves, with one rule per duty.
`isAdmissibleDuring` sees the activity but not the villager, so a single rule dispatching every profession's duty
could not keep a pre-raid duty out of the wave. Charting and vex binding serve a live wave, while next-wave marking
and golem repair serve the pre-wave window.

A duty checks its raid phase through `ActivityArbiter.isRaidWaveLive` or `ActivityArbiter.isRaidAwaitingWave`, the
predicates behind the matching raid activities, when it evaluates. The arbiter re-derives the activity on its own
cadence, so around a wave's start and end the activity and the raid can disagree for a moment. A duty whose act is
wrong outside its phase therefore re-checks the raid when it acts rather than trusting that its admitting activity
still holds. A duty whose act remains right across phase changes does not need that second check: the next admission
check ends it, and what it already did stays.

A duty that repeats declares its spacing from the effect, and its shorter wait after an attempt that found nothing to
do, in its rule's [cadence](#cadence). The duty's behavior reports which of the two happened.

Next-wave marking also reads `RaidWaveMarkRegistry`, the authority for the window's first-claim lease and committed
mark. Evaluation never takes a claim, because requesting execution does not guarantee a start. A sighting that ends
before commitment releases its claim; once committed, the mark belongs to the raid window and survives its
cartographer's interruption or removal. This separates the duty's short presentation from the result's lifetime.

Vex binding keeps no state of its own. The `settlements:bound` effect on a target is the only record of a bind: a
target that holds it is not a candidate, and two librarians that pick the same target each re-check it when they
commit, so the second binds only what is still unbound. Vanilla sends an entity's effects only to that entity when it
is a player, so `BoundEffectSyncServerEvents` sends Bound to every player tracking the bound entity through vanilla's
own effect packets. A client therefore holds the real effect with its remaining duration, and `BindRingRenderer` draws
the bind's rings from that copy, with no payload or mirrored state to keep equal. Targets come from the hostiles the
librarian senses, so an entity in the `settlements:bindable` tag is bound only if it is also in
`settlements:villager_enemies`.

Golem repair is situational only, never planned or pooled. The pre-raid duty (`RepairIronGolemPreRaidSituationalRule`,
`DUTY`) and peacetime repair (`RepairIronGolemPeacetimeSituationalRule`,
`OPPORTUNISTIC`) both go through `RepairIronGolemOpportunity`. It selects the closest sensed golem that needs repair
for a villager whose profession can repair golems and who holds iron or has item requirements bypassed. Both rules
are `WHEN_FREE` and read one failed-attempt throttle for `REPAIR_IRON_GOLEM`. Several villagers can approach the same
golem. Each rechecks the golem's health before spending iron.

Discovery posts the villager's iron-ingot demand signal when a golem needs repair and the villager lacks iron. It posts
only when no signal for that item is stored, so later probes leave the attachment alone. The signal lasts until the
villager's stock reaches the requested total or the store expires it. The behavior itself checks only that its target
needs repair.

Naming a pet is situational only too, since a plan can't forecast meeting a nameless pet. `NamePetSituationalRule`
(`OPPORTUNISTIC`, `WHEN_FREE`) runs only off work, and looks for a nameless pet of the villager's own that the villager
has decided to name. [`behavior_system.md`](behavior_system.md) covers that decision. The rule posts the demand signal
for a name tag instead of leaving it to a `requireItem` precondition on the behavior, because a `requireItem` signal
can't name a price and would offer far less than a tag sells for.

A duty that stands still depends on the raid packages' gated movement as much as one that moves (see
[Reactive and Baby Activities](#reactive-and-baby-activities)).

---

## Ambient Social Cue Lane

Scripted presentation — gaze, gesture, and speech-bubble beats that give a villager an ambient social presence. It runs
beside the foreground rather than inside it: a cue holds no run, never sets `FOREGROUND_ACTION_ACTIVE`, and cannot
preempt anything.

**File:** `application/ai/socialcue/SocialCueArbiter.java` (`@ServerScope`)

Cues are registered as Dagger multibindings in `di/modules/server/SocialCueCatalogModule.java`; the arbiter iterates the
collected set and never learns how it was assembled. Each tick it dispatches the active cue's due script steps, or —
when idle and off the scan throttle — walks the catalog for the first admissible cue. The admission scan is throttled
because it is a poll that costs work whether or not anything happened; active-cue dispatch is never throttled, since a
gaze or gesture step that lands a tick late is visible.

### Channel-granular admission

A cue's `BehaviorChannel` set must be disjoint from the channels the villager's running work occupies
(`ForegroundActionExecutionState.occupiedChannels`): the channels of the installed foreground run. With
nothing running, every channel is free. This is the distinction the foreground's binary [
`FOREGROUND_ACTION_ACTIVE`](#foreground_action_active-memory) flag deliberately does not draw, and it is the whole point
of the
lane: ambient social presentation runs *alongside* work that does not claim those channels.

A cue claims what its script does to the body, and `SocialCueCatalogModule` is the authority on which cue claims what.
Every cue claims `SOCIAL` and `COGNITION`, so focused work, which claims `COGNITION`, keeps the villager quiet. A cue
that only speaks claims nothing more, so it runs beside routine work and combat. A cue that turns the villager's head
or gestures also claims `INTERACTION`: its gaze outranks the running behavior's look target, and its gesture takes the
arms. Do not add `INTERACTION` to a cue that only speaks. Nearly every behavior and `CombatForegroundAction` claim it,
so the cue would only ever run while the villager is idle.

### Cadence

Four independent terms shape when a villager acts, each solving a different problem:

- **Per-key cooldown** — the same cue does not fire back-to-back. Charisma scales it (sociable villagers act more
  often), the villager's current occasion scales it further, and per-cue jitter keeps identical-charisma villagers from
  re-arming in lockstep.
- **Lane refractory** — a floor between any two spontaneous bubbles, so a villager cannot chain unrelated cues. Cues
  marked `bypassLaneRefractory` opt out because they answer something external and would otherwise go unanswered.
- **Per-target cooldown** — a lingering player is not waved at every cycle.
- **Fire chance** — thins out cues that would otherwise be eligible on every qualifying scan.

A freshly loaded crowd is spread by a one-time random phase offset on each villager's first admission scan, so a
settlement does not act in unison on the tick it loads.
`SocialCueCadencePolicy` holds the arithmetic for all of this as pure functions.

The lane is suppressed entirely while the villager is socially unavailable, and an in-flight cue is cancelled rather
than left to finish — otherwise a villager falling asleep mid-cue freezes holding a stale gaze or gesture until the
cue's natural finish tick.

### Cues that own shared state

A cue that mutates state outside itself does so from `SocialCueCatalogEntry`'s `onAdmit` callback, never from the
trigger — the arbiter evaluates a trigger before its last bail-out checks, so a trigger that mutates leaks state on
every rejected candidate. A cue that opens state something else must later see closed unwinds it from `onComplete`.
Cancellation is the gap in that pairing: a cue cut short never reaches `onComplete`, so such a cue needs a reaper behind
it as well.

### Gossip

Gossip is **presentation only**. The two cues pair two nearby villagers, turn them to face each other, and play a bubble
each; **no information moves between them** — not a knowledge entry, not a reputation delta, not a hint. Whether gossip
should carry anything is an open design question, and the answer today is that it carries nothing.

`GossipSessionRegistry` is the state of record for the pairing handshake: the initiator's cue sends an invite from its
`onAdmit`, the receiver's cue consumes it from its own `onAdmit`, and the receiver's `onComplete` closes the session.
`GossipSessionReaperServerEvents` reclaims invites nobody accepted and sessions whose cue never completed (a chunk
unload, a death mid-cue). It is registered unconditionally, for the reason below.

### SIS capabilities and the cue catalog

`SocialCueCatalogModule` splits the catalog into a `@BaseLane` set and a `@CognitionScoped` set and merges the second in
only while the MONOLOGUE capability is on (see [SIS capabilities](architecture_overview.md#runtime-boundaries)). Every
cue registered today is `@BaseLane`; the cognition set is legally empty and its multibinding machinery is kept for a
future cognition-dependent cue.

So the whole scripted social layer fires with SIS off — and anything that keeps those cues from wedging has to be
registered just as unconditionally. Gate the gossip session reaper behind a capability and an unaccepted invite is
never reclaimed, leaving both villagers permanently marked as participating and locked out of gossip.

### Tuning

Cadence and range knobs, gossip included, live on the annotations in `application/ai/socialcue/SocialCueConfig.java`
(`general.toml`), which is also where the operator-facing descriptions, defaults, and ranges belong. They are not in
`inference.toml` because the cues run with SIS off.

---

## Context-Aware Planning (foreground shaping)

The plan the foreground lane runs is built without reading the world: the heuristic day does not forecast whether a
behavior's site exists. A behavior whose preconditions fail when its turn comes simply fails to start, and filler moves
on after the selection break. The planning rules live in [`behavior_system.md`](behavior_system.md).

A result reaches a villager through its `DailyPlanningState` mailbox, tagged with the generation it answers, and the
state accepts, ranks, and stages it. The heuristic planner (`HeuristicDayPlanner`) delivers nothing into the mailbox,
so every day starts on the lifecycle's heuristic day, which carries blocks, meals, filler, and the situational list.

#### PLAN requests

When the inference gate has the PLAN capability on, `DailyPlanningLifecycle` also
decides when a day is requested from SIS. Each day request in `DailyPlanningState` tracks whether its SIS request is
in flight and the earliest time it may be requested again.

- **Current day.** Queued before the civil-time cutoff when no SIS result is held, no request is in flight, and the
  retry and settle delays have passed. This covers first spawns, reloads, and the day a clock jump lands on. Batching
  can send a request after the cutoff if it was queued before it.
- **Tomorrow.** Requested once, when its generation is issued at the day's end, or when the settle delay ends if that
  comes later and is before midnight. A delay that ends after midnight leaves the promoted day to the current-day rule.
  A failure does not retry before midnight; after midnight the current-day rule applies and still honors the retry
  wait.
- **Settle delay.** Every brain refresh, load-in included, holds the villager's SIS requests for a fixed wall-clock
  delay, so a burst of refreshes, such as a librarian's profession reroll, can queue one request after the last refresh.
  The heuristic plan is adopted without delay.
- **Answers.** Any non-stale arrival authored by SIS ends the request, and an accepted failure starts the retry wait. A
  request replaced by a newer generation drops both, so the replacement may go out at once.

The lifecycle queues each request for the server-tick pump in `PlanRequestService`. Assembly and sending have separate
per-tick budgets so a burst of due requests, such as a chunk load, does not land on one tick. The pump drops requests
before assembly or sending if the villager has died or left the world, or if the planning generation is obsolete.
Assembly captures the villager's state at that moment, so the menu offered to SIS is the menu its response is checked
against.

Each batch names a villager at most once. `PlanBatchExchange` turns a result, rejection, or failure into an arrival for
the villager it names. Only the first answer counts. Ignored lines leave the request pending. When the stream ends,
including on refusal or timeout, every unanswered villager gets a failed arrival and waits the retry interval. Server
stop cancels the batches still open.

---

## Explicit Design Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| `ForegroundActionHostBehavior` location | `Activity.CORE` | Must survive activity transitions without stop/start; CORE always ticks regardless of active activity. Placing it in each activity would restart it on every transition, interrupting the installed run. |
| One foreground run per villager, whichever source proposed it | Planned and situational proposals share `ForegroundActionExecutor` and one installed run | Start, ticking, ceilings, termination, channel occupancy, and outcome reporting are one lifecycle, so a planned action and a situational one cannot disagree about who holds the villager. Sources only propose, so a new source adds no execution code. |
| Situational rules ride inside `ForegroundActionHostBehavior` | Not a new activity, not a vanilla brain override | Arbitration needs to know whether a run is installed and interruptible, and must hand the body over cleanly (stop, then start) under any day-plan activity. A brain-priority behavior could not coordinate that. |
| Arbitration is a separate component from execution | `ForegroundActionArbiter` vs. `ForegroundActionExecutor` | Tier, order, admission, and displacement decisions and the lifecycle of one run (ticking, its ceiling, exception containment) change for different reasons; combined, every new kind of execution would have to edit arbitration. |
| Rule precedence is tier, then order within the tier | Code-owned rules follow module order, and adopted invocations follow plan order | Tier also governs displacement, protected work, and reactive-activity admission. |
| Permission to interrupt is separate from priority | A `WHEN_FREE` or `MAY_INTERRUPT` mode on each rule, independent of its tier | The tier determines precedence among eligible rules. Checking admission before evaluating the trigger skips rules that cannot start. |
| Every run is bounded in time | Per-behavior ceiling for catalog behaviors; a rule-chosen ceiling for a prepared action | A wedged run (e.g. mirroring a session that never closes) must not freeze the villager. A fight that outlasts its ceiling is admitted again by its rule's next probe, so the bound ends one run, not the fight. |
| Probe clocks are shared by entries for one rule | One clock per rule per villager | Repeated invocations share an evaluation interval and keep their individual priorities. |
| Trade initiation is a situational rule, not a planned block | `OPPORTUNISTIC`, `WHEN_FREE` rule on a seller the sensor remembers, outside every behavior pool | Its precondition is an encounter: a perceived villager selling what this one wants. A plan is generated before that encounter can be forecast, so a planned trade block mostly fails its precondition while the villager walks past real chances the rest of the day. A fall-through leaves seller and want unchanged, so the rule's cadence spaces attempts from the end of each run. |
| Golem repair is a situational opportunity, not a planned block | A `DUTY` rule for the pre-wave window and an `OPPORTUNISTIC`, `WHEN_FREE` rule for peacetime, outside every behavior pool | Its precondition is an encounter with a hurt golem, which a plan generated ahead of the day cannot forecast. The rules discover the golem and the missing iron together, so one place decides when demand is posted. |
| Waits are the rule's, read from facts the executor records | A rule declares spacing and throttle; one writer records effect, run-ending, and failed-attempt marks per behavior in villager brain state | A behavior-owned timer would be written from several places and could differ between planned and situational runs of one behavior. One writer keeps every anchor on the moment the lifecycle observed. |
| Probe clocks are throttled and staggered | A per-rule interval and a random per-villager phase | Evaluating every rule every tick for every villager is pure overhead on the peaceful path; the installed run still advances every tick so it never feels laggy. |
| Activity selection | One level-triggered `ActivityArbiter` | Per-villager schedules vary by profession and authored plan blocks, which a static `Schedule` cannot represent. Deriving every activity, reactive ones included, from current state in one place leaves no exit behavior to miss and one list of which activities are reactive. |
| Danger is gated by activity | No hurt-or-hostile check in planned or situational work | The threat verdict picks the activity and the activity gates both sources, so one judgment of danger decides everything. A second check would disagree with the assessment, for example about damage it deliberately ignores. |
| Raid phases are separate activities | `RAID_HIDE` and `RAID_CELEBRATE` in place of vanilla `RAID` | Vanilla's `RAID` bundles shelter and celebration; one activity per phase lets the activity name what the villager is doing. |
| Agenda covers waking hours only | No sleep block | Sleep timing is biological (`DaySleepSchedule`), not a task. An agenda holds the day's tasks; the day's sleep schedule travels beside it in the bundle. |
| `FOREGROUND_ACTION_ACTIVE` is binary and derived | Yes/No flag, recomputed rather than set/cleared | Simpler than a per-channel bitmask for the foreground/ambient boundary. `BehaviorChannel` metadata drives finer-grained arbitration in the SocialCue lane instead. Deriving it from current state after every tick branch leaves no exit path that can strand it set. |
| SocialCue arbitrates per channel | `BehaviorChannel` disjointness | A binary "a behavior is running" flag cannot express that a cue and a behavior want different parts of the body. Channel disjointness is what lets ambient presentation coexist with work. |
| Cue registry mutations live in `onAdmit` | Not in the trigger | The arbiter evaluates a trigger before its last bail-out checks, so a trigger that mutates leaks state on every rejected candidate. |
| Gossip carries no information | Presentation only | Presentation and information transfer are separable, and pairing villagers to mime an exchange is worth having on its own. Coupling them again would decide the harder question by accident. |
| `Activity.REST` excluded from `DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK` | Planned work is admitted in REST only within an installed agenda's waking window | Night sleep is fully ambient and owned by bedtime. A daytime nap is a background intention, and the next planned action must be able to start from it. |
| Ambient behaviors wrap vanilla | `AmbientBehaviors.gated(inner)` | Reuses vanilla behavior logic unchanged; only the precondition gate is added. |
| The trade display checks the latch itself | `ShowTradesBetweenActions`, registered without the wrapper in WORK, MEET, IDLE | The wrapper checks only when a behavior starts, so a display already running would take an action's item out of the villager's hand. |
| `ActivityArbiter` evaluates on a cadence and on change | Staggered cadence, plus a verdict change, an installed-run change, or another writer's change | Daily context only changes at rhythm or block boundaries and when a run starts or ends, so re-deriving every tick for every villager is pure overhead; the change triggers mean a new verdict, a new run, or a foreign write is still answered on the next tick. |
| Gene offsets applied when the rhythm is derived | In `BackgroundActivityRhythm` and `HeuristicDayPlanner` | `ScheduleProfile` is a plain per-profession record of defaults. The WILL offset to work end belongs to the rhythm rule, which every consumer of the daily rhythm shares; chronotype offsets to wake, sleep, and meals stay in the heuristic planner. |
| Immediate heuristic day | The lifecycle answers every request it issues with the heuristic day, through the same acceptance path as any producer | A villager must always hold a valid day, and the heuristic is deterministic and fast, so nothing asynchronous races it and it needs no lower rank. A higher-ranked result for the same generation still replaces it. |

---

## Extending the Framework

### Adding an ambient behavior to an existing activity

1. Wrap the vanilla `BehaviorControl` with `AmbientBehaviors.gated(...)`. A behavior that keeps running and changes what
   the villager holds must also end when an action starts, as `ShowTradesBetweenActions` does.
2. Register it in `VanillaAmbientBehaviorPackages` under the relevant activity's list at an appropriate priority.
3. Update this document.

### Adding a situational rule

1. Implement `CodeOwnedSituationalRule` or `IntentionSituationalRule`, whose parent `SituationalRule` owns in its
   Javadoc what evaluation may change. Declare the tier, admission mode, probe interval, cadence, and activity
   restriction. Keep evaluation cheap. Register code-owned rules in tier order in `SituationalRuleModule`. Register
   intention rules there too, with `@Binds @IntoSet`, and declare `InvocationUse.SITUATIONAL` on the matching catalog
   descriptor.
2. For a catalog request, ensure the target behavior exists in the catalog. A concrete `LivingEntity` target can be
   passed with the invocation through `BehaviorCreationRequest`. If the rule is `MAY_INTERRUPT`, check that
   the behaviors it may interrupt declare `isInterruptible()` appropriately (checked for every tier below
   `EMERGENCY`, `DUTY` included — only `EMERGENCY` ignores it).
3. If the trigger depends on a new stimulus, give it a source the rule can poll cheaply — a sensor memory or a session
   registry. There is no live stimulus broadcast to hook into:
   `WorldEventBus` has no producers.

### Adding a combat option

See [`threat_response.md`](threat_response.md#adding-a-combat-option).

### Adding a new day-plan activity

Example: a future festival or ceremony activity.

1. Register the activity in `ActivityRegistry` if it is Settlements-owned, or reuse a vanilla
   `Activity` value if appropriate. A Settlements activity is created eagerly there, as `RAID_CELEBRATE` is, so it can
   be read as a constant.
2. Register its behaviors in `BaseVillager.registerBrainGoals()`; ambient ones go in `VanillaAmbientBehaviorPackages`,
   gated or ungated per the intent described above. An activity the brain does not know is never selected: the brain
   falls back to its default activity instead.
3. Add the activity to `ForegroundActionHostBehavior.DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK` if planned work should
   run during it.
   Omitting it stops planned work during the activity for free.
4. Give `ActivityArbiter` a case for it: a daily-context case if it follows the time or plan phase, or a precedence row
   if it answers a condition. A reactive activity must also be one `ActivityArbiter.isReactive` accepts, so the
   situational tiers' reactive-activity rule applies during it ([Tiers and precedence](#tiers-and-precedence)).
5. Update this document.

### Adding a plan-driven (foreground) behavior

Plan-driven behaviors are offered as agenda block actions and gap filling, and run as the foreground run; they are not
registered here. They belong to the behavior catalog and pool system — see [`behavior_system.md`](behavior_system.md).
Ambient background behaviors and agenda behaviors are entirely separate concerns — one fills idle time, the other is the
scheduled task.

---

## Reactive and Baby Activities

The reactive activities run vanilla behavior packages from `VanillaBehaviorPackages` — Settlements' in-repo copy of
vanilla's `VillagerGoalPackages` — with vanilla's own entry and exit behaviors removed, since `ActivityArbiter` both
enters and leaves them. `RAID_HIDE` holds only the search for shelter; the celebration behaviors live in
`RAID_CELEBRATE`, which needs no raid-won gate because the arbiter selects it only for a won raid. `COMBAT` runs no
vanilla behavior at all; `CombatForegroundAction` in the foreground does the fighting. What feeds `PANIC`'s flee is in
[`threat_response.md`](threat_response.md#panic).

The raid packages' movement behaviors — `RAID_HIDE`'s shelter search, and `PRE_RAID`'s walk to the meeting point and
stroll — are wrapped in `AmbientBehaviors.gated(...)`, so they yield to a `DUTY` run installed during a raid. The
shelter search re-targets the villager whenever it has no walk target, so ungated it would overrule a duty. When the
duty ends, `FOREGROUND_ACTION_ACTIVE` clears and shelter-seeking resumes; every run is bounded in time, so the gate
cannot strand a villager. The look behaviors and `RingBell` move nothing and stay ungated. Babies share these packages
but run no foreground, so the gate never holds them back.

`ForegroundActionHostBehavior` is not registered for baby villagers. Babies are set to `Schedule.VILLAGER_BABY` and
given IDLE,
PLAY, MEET, and REST packages from `VanillaBehaviorPackages`; `ActivityArbiter` serves them like adults and derives
their daily context from that schedule. The behavior catalog contains adult profession routines and is not appropriate
for baby villagers.

[brain-integration]: behavior_system.md#vanilla-brain-integration-that-remains
