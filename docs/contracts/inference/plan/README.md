# PLAN wire contract

This document, the schemas beside it, and the fixtures in [`fixtures/`](fixtures) are the contract for the PLAN
capability between the Settlements mod and the Settlements Inference Service (SIS). What every capability shares, from
the exchange and the envelope to the failure line and the conventions, is in the
[inference contracts](../README.md). Fixture paths below are relative to `fixtures/`.

The contract covers the PLAN request payload and the response stream. The mod posts the payload in the envelope, with
`capability` `"PLAN"`, to `/v1/plan`.

- A villager with a failure line, a rejected line, or no line when the stream ends keeps the plan it already holds or
  receives the mod's heuristic plan.
- In a response, `args` and every value inside it never take null, because reading a null there as an omission could
  widen a restriction, so a null there invalidates the invocation.

## Schemas

[`request.schema.json`](request.schema.json) describes the payload, and
[`response-line.schema.json`](response-line.schema.json) describes a response line: a result line, or the shared
failure line. The schemas leave out these rules, which the mod checks when it decodes a line against its captured copy
of the villager's request:

- everything that depends on the request: the `menu` and its `uses` per location, the `parameters` and their target
  type vocabularies, the bounds in `constraints` including the lower bounds of 1 on counts and weights, and the
  `nominalWake`;
- the rules relating one field to another: anchor order, and `bedtime` after the nominal wake;
- which `id` a location allows, such as `ambient` never being a block's `action`;
- the order and distinctness of set members that are not plain strings, and the contents of `geneSignals`.

## Time on the wire

The **planned day** is the calendar day a request asks a plan for. A calendar day runs from one midnight to the next,
and the civil clock is the daylight clock read from midnight.

| Form | Shape | Used for |
|---|---|---|
| Half-hour time | `"HH:MM"` on the 24-hour civil clock, with `MM` either `00` or `30`: `"00:00"` through `"23:30"` | The nominal wake, anchors, sleep times, and the sleep caps |
| Planned-day moment | `{"dayOffset": integer, "time": "HH:MM"}` | When an outcome started and ended, and the observation cutoff |
| Duration | An integer number of minutes, on the clock its field names | Lateness, ambient pauses, estimates, breaks, and the sleep offset range |

- A planned-day moment's `dayOffset` is its calendar day minus the planned day: 0 on the planned day, -1 on the day
  before. Its `time` is any minute of the civil clock, truncated so a moment never reads later than it happened.
- Civil minutes follow the daylight clock. Game minutes follow the simulation clock at the daylight clock's normal
  rate. The two agree in normal play and differ while daylight is frozen or runs at another rate.
- No field carries the planned day's number or an absolute world time. The villager's exact wake and bedtime never
  cross the wire either: a plan chooses nominal sleep times, and the mod adds the villager's personal offset, within
  `sleepOffsetRangeMinutes`, to get the times the villager keeps. Anchors are never shifted.

## Request

The fixtures under `request/` show complete payloads.

### Batch

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `constraints` | [constraints](#constraints) | required | The bounds every villager's plan must respect |
| `villagers` | array of [villager requests](#villager-request) | required, nonempty | The villagers to plan, each `villagerId` at most once |

### Constraints

Each value is the bound the mod applies when it decodes a response, and SIS builds each villager's output schema and
prompt from them. Every field is required.

| Field | Type | Meaning |
|---|---|---|
| `maxAgendaBlocks` | integer | Most blocks an agenda may hold |
| `maxRepeatSequenceLength` | integer | Most entries a `REPEAT_SEQUENCE` filling may hold |
| `maxWeightedChoices` | integer | Most choices a `WEIGHTED_RANDOM` filling may hold |
| `maxChoiceWeight` | integer | Largest weight a choice may carry |
| `maxSituationalIntentions` | integer | Most entries `situational` may hold |
| `maxReasonCodePoints` | integer | Longest reason an invocation may carry |
| `longestLatenessMinutes` | integer, civil minutes | Largest `maxLatenessMinutes` a block may carry |
| `shortestAmbientMinutes` | integer, game minutes | Smallest `minutes` an ambient invocation may carry |
| `longestAmbientMinutes` | integer, game minutes | Largest `minutes` an ambient invocation may carry, at least `shortestAmbientMinutes` |
| `latestBedtime` | half-hour time | Latest `bedtime` a plan may choose |
| `latestWakeTomorrow` | half-hour time | Latest `wakeTomorrow` a plan may choose |
| `sleepOffsetRangeMinutes` | integer, civil minutes | Most a villager's actual wake or bedtime differs from the nominal time, either way |
| `breakMinutes` | integer, game minutes | The usual pause between one action ending and the next starting, rounded up |

### Villager request

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagerId` | UUID string | required | The villager; its response line names the same id |
| `persona` | [persona](#persona) | required | Who the villager is |
| `snapshot` | [snapshot](#snapshot) | required | Sites the villager has sensed |
| `dayType` | `PlanDayType` constant name | required | Whether the planned day is a work day or a rest day |
| `nominalWake` | half-hour time | required | The nominal wake the planned day starts from; no anchor may precede it |
| `observationCutoff` | planned-day moment | required | When the mod read `recentOutcomes` |
| `menu` | set of [menu options](#menu-option), by `id` | required, possibly empty | The behaviors a plan may use, and where |
| `recentOutcomes` | array of [outcomes](#outcome), in the order the villager recorded them | required, possibly empty | How recent actions ended |
| `demands` | array of [demands](#demand) | required, possibly empty | What the villager's stock lacks |
| `surplus` | set of [surplus entries](#surplus), by `token` | required, possibly empty | What the villager's stock can spare |

- Outcomes read before the planned day have a negative cutoff `dayOffset`. Outcomes read during the planned day have
  a cutoff `dayOffset` of 0, and the cutoff's `time` shows how much of the day had passed when they were read. Anchors
  that have already passed when the plan arrives are valid, and the mod skips those blocks.
- `recentOutcomes` holds the outcomes that ended at or before the cutoff, as far back as the mod retains them. They
  report how each action ended, not what it achieved: no quantities, arguments, or effects.

### Persona

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `name` | string | required | The villager's stable name |
| `profession` | string | required | The profession's registry path without its namespace, such as `farmer` |
| `geneSignals` | array of gene signals, in `GeneType` declaration order | required | One per gene dimension: `dimension`, a `GeneType` constant name, and `value`, a number from 0 to 1 |
| `characterSketch` | string, at most 1000 long | optional | A summary of the villager's character, which is the PERSONA contract's [`characterSketch`](../persona/README.md#persona) and never longer |
| `facets` | array of distinct `DialogueFacet` constant names, in a fixed order that carries no meaning | required, possibly empty | Durable facts about the villager's history |
| `anchors` | object | required | `body`, the villager's position, required; `jobSite` and `home`, the positions of its job site and bed, optional |

A position is an array of three integers: the block's x, y, and z.

### Snapshot

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `sites` | object from site token to array of positions | required, possibly empty | Sites the villager remembers sensing, by type; position order carries no meaning |

Site tokens are uppercase identifiers, such as `RIPE_MELON`, from an open vocabulary.

### Menu option

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `id` | string | required | A catalog behavior id; never `ambient` |
| `description` | string | required | What the behavior does |
| `category` | `BehaviorCategory` constant name | required | The behavior's kind of activity |
| `intensity` | `WorkIntensity` constant name | required | How strenuous the behavior is |
| `estimatedMinutes` | integer, game minutes | required | Expected duration of one run |
| `uses` | nonempty set of `AGENDA` and `SITUATIONAL` | required | Allowed locations: `AGENDA` is a block's `action` or a gap filling entry; `SITUATIONAL` is an entry of `situational` |
| `parameters` | object | required | The arguments it accepts; `{}` accepts none |

`parameters` has one optional field, `targetTypes`, present when the behavior accepts a target type filter.
It holds `vocabulary`, a nonempty set of registry ids (`namespace:path`) of the behavior's target type, such as entity
type, block, or item ids, that a filter may name.

The menu lists only behaviors a plan may author. It says nothing about what the mod starts on its own: standing rules
such as trade initiation and required responses such as combat run whatever the plan says, so a behavior that runs
only under them never appears, and a behavior on the menu, such as golem repair, may also run under one.

Ambient time is not a menu entry: a plan may use `ambient` in gap filling, never in a block's `action` or in
`situational`, and its `minutes` range is in `constraints`.

### Outcome

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `id` | string | required | The intended catalog behavior |
| `origin` | `ExecutionOrigin` constant name | required | Where the intended action came from |
| `situationalTier` | `SituationalTier` constant name | exactly when `origin` is `SITUATIONAL` | The admitting rule's tier |
| `startedAt` | planned-day moment | exactly when the action started | When it started |
| `endedAt` | planned-day moment | required | When it ended or was given up; after the world clock is set back it can precede `startedAt` |
| `result` | `PlanningOutcomeResult` constant name | required | What the outcome says about the plan, as described below |

| `result` | Meaning | What the plan should do |
|---|---|---|
| `COMPLETED` | The action ran to its end | Nothing |
| `NOT_FEASIBLE` | The action's preconditions did not hold when it was due | Plan it elsewhere or later, or drop it |
| `CUT_SHORT` | The action was stopped at a block boundary before it finished | Give it a longer block |
| `CROWDED_OUT` | The action never started because earlier planned work occupied its block | Leave more room |
| `SCHEDULED_OUTSIDE_WAKING_HOURS` | The action never started because its block did not overlap the villager's waking hours | Move it inside waking hours |
| `OVERRIDDEN` | Danger, a raid, a duty, or another admitted action took priority over the action | Keep the plan |
| `UNRELATED_TO_PLAN` | The action ended for a reason that says nothing about scheduling, such as a failure, a safety limit, a player sleeping or changing the time, or a behavior the mod no longer offers | Do not adapt |

### Demand

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `token` | string | required | An item id or an item tag id, written as `namespace:path` without `#` |
| `shortfall` | integer | required | How many more the villager wants |
| `priority` | integer | required | Higher is more urgent |

`demands` is ordered by descending `priority`, then by ascending `token`.

### Surplus

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `token` | string | required | An item id or an item tag id, written as `namespace:path` without `#` |
| `sellable` | integer | required | How many the villager could trade away |
| `dumpable` | integer | required | How many the villager could discard |

An entry has a positive `sellable` or `dumpable`.

## Response lines

The fixtures under `response/` show complete lines. A line holds `plan` or `failure`, never both. A result line may
carry `failure` as null, which counts as omitted.

### Result line

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagerId` | UUID string | required | The villager this line answers |
| `plan` | [plan](#plan) | required | The villager's plan for the planned day |

### Failure line

A failure line is the shared [failure line](../README.md#failure-line). Every code in its vocabulary is valid in a PLAN
response.

### Plan

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `sleep` | object | required | `bedtime` and `wakeTomorrow`, both required half-hour times |
| `agenda` | array of [blocks](#block), anchors strictly increasing | required, possibly empty | The planned day's blocks |
| `situational` | array of [invocations](#invocation), ranked highest first | required, possibly empty | Behaviors to perform when an opportunity appears; the same behavior may appear more than once |

- `bedtime` is the nominal bedtime on the planned day: after `nominalWake`, and at or before `latestBedtime`. The last
  block ends at bedtime.
- `wakeTomorrow` is the nominal wake on the day after the planned day, at or before `latestWakeTomorrow`.
- An empty `agenda` or `situational` is a valid choice. Neither may be omitted.

### Block

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `at` | half-hour time | required | The anchor: at or after `nominalWake`, and before `bedtime` |
| `action` | [invocation](#invocation) | optional | The behavior to perform from the anchor; omitted means the block has none |
| `gapFilling` | [gap filling](#gap-filling) | optional | Policy for the remaining block time after the action, or all block time when no action is specified; omitted means `AMBIENT` |
| `maxLatenessMinutes` | integer, civil minutes | optional | How long the action already running at the anchor may continue past it, from 0 to `longestLatenessMinutes`; omitted means 30, and 0 stops it at the anchor |
| `intention` | `WORK`, `MEET`, `IDLE`, or `REST` | optional | Background activity while no action runs; omitted means the villager's usual rhythm |

A block ends at the next anchor or at bedtime, whichever comes first.

### Gap filling

| `mode` | Behavior | Other fields |
|---|---|---|
| `AMBIENT` | Leaves the time to the villager's ordinary activity and to situational opportunities | none |
| `REPEAT_SEQUENCE` | Repeats `sequence` in order | `sequence`: array of 1 to `maxRepeatSequenceLength` invocations, required |
| `WEIGHTED_RANDOM` | Picks each next action from `choices` | `choices`: array of 1 to `maxWeightedChoices` choices, required |

A choice holds `weight`, a required integer from 1 to `maxChoiceWeight` that sets its relative chance of being picked,
and `action`, a required invocation. Weights are selection probabilities, not shares of elapsed time. Gap filling
selects only from its own entries; it does not automatically repeat the block's `action`.

### Invocation

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `id` | string | required | A menu option's `id`, or `ambient` for a pause |
| `reason` | string | optional | Why the villager intends it, at most `maxReasonCodePoints` long; omitted means empty. It explains the choice and never conditions execution |
| `args` | object | optional, never null | Arguments; omitted means none |

An `ambient` invocation requires `args.minutes`: an integer from `shortestAmbientMinutes` to `longestAmbientMinutes`,
in game minutes, giving the least time before planned selection resumes. Situational actions may still start during
the pause.

A behavior invocation may carry `args.targetTypes` when its menu option advertises
`parameters.targetTypes`. The filter only narrows the targets the behavior already supports:

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `include` | set of target type ids | optional | A target must be of at least one of them. Omitted keeps the behavior's default targets; `[]` admits none |
| `exclude` | set of target type ids | optional | A target of any of them is refused, even when also included. Omitted excludes none |

Every target type id must be in the option's `vocabulary`.

| Location | Allowed `id` |
|---|---|
| A block's `action` | A menu option whose `uses` include `AGENDA`; never `ambient` |
| A gap filling's `sequence`, or a choice's `action` | `ambient`, or a menu option whose `uses` include `AGENDA` |
| `situational` | A menu option whose `uses` include `SITUATIONAL`; never `ambient` |

## Validation and recovery

The mod decodes each line against its captured copy of that villager's request: the `menu` and `nominalWake` it sent,
and the batch's `constraints`. It recovers locally only where the recovery cannot grant broader permission than the
plan asked for; otherwise it rejects the villager's plan.

An invocation is **invalid** when any of these hold:

- it is not an object, or it holds a key other than `id`, `reason`, and `args`;
- `reason` is not a string, or is longer than `maxReasonCodePoints`;
- `args` is null or not an object, holds an unknown key, or holds a null at any depth;
- for `ambient`: `args.minutes` is missing, not an integer, or outside its range, or `args` holds `targetTypes`;
- for a behavior: `id` is not on the menu, the option's `uses` exclude the location, `args` holds `minutes`, or
  `args.targetTypes` is not advertised by the option, is not an object, holds an unknown key, or has an `include` or
  `exclude` that is not an array of strings or that names a target type id outside the vocabulary.

An entry whose `id` is missing or not a string cannot be classified as ambient or as a behavior, so it takes the
stricter of the two rules for its location.

| Location | Defect | Effect |
|---|---|---|
| Line | Not a single JSON object with unique keys; `villagerId` missing, not a UUID string, or not in the batch; or a line for the villager already arrived | Ignored |
| Line | An unknown key; `failure` beside `plan`, even when `plan` is null, or neither of them; or `failure` with an unknown key or a `reasonCode` outside the codes (`rejected-plan-null-beside-failure.json` pins the null case) | Rejected |
| Line | A valid failure line | Failed with its `reasonCode` |
| `plan` | An unknown key, or `sleep`, `agenda`, or `situational` missing or of the wrong type | Rejected |
| `sleep` | An unknown key; `bedtime` or `wakeTomorrow` missing or not a half-hour time; `bedtime` not after `nominalWake` or after `latestBedtime`; or `wakeTomorrow` after `latestWakeTomorrow` | Rejected |
| `agenda` | More than `maxAgendaBlocks` entries | Rejected |
| Block | Not an object; `at` missing or not a half-hour time; an anchor not after the previous anchor; an anchor before `nominalWake` or not before `bedtime`; a `maxLatenessMinutes` that is not an integer from 0 to `longestLatenessMinutes`; or an `intention` outside its values | Rejected |
| Block | An unknown key, or `action` present but not an object | The block keeps `at`, `maxLatenessMinutes`, and `intention`, with no action and `AMBIENT` filling |
| `action` | An invalid behavior invocation | The action is dropped; the block keeps its gap filling |
| `action` | `ambient`, valid or not, or an object that cannot be classified | The block keeps `at`, `maxLatenessMinutes`, and `intention`, with no action and `AMBIENT` filling |
| `gapFilling` | Not an object; an unknown key for its mode; `mode` missing or unknown; its list missing, not an array, or with a length outside its bounds; a choice that is not an object, holds an unknown key, or lacks `action`; a `weight` that is not an integer from 1 to `maxChoiceWeight`; or an entry that is an invalid ambient invocation or cannot be classified | The filling becomes `AMBIENT` |
| Gap filling entry | An invalid behavior invocation | The entry, or its choice, is dropped; a filling left with no entries becomes `AMBIENT` |
| `situational` | More than `maxSituationalIntentions` entries | Rejected |
| `situational` entry | An invalid behavior invocation, `ambient`, or an entry that cannot be classified | The entry is dropped |

- An ignored line affects no villager. Its villager, if any, waits for its own line or for the stream to end.
- A rejected villager keeps the plan it already holds or receives the heuristic plan.
- Lengths and counts are checked as received, before any entry is dropped, so a drop never brings an over-long list
  within bounds.
- A restrictive argument is never removed on its own: an invalid argument drops the whole invocation.
- A recovery preserves block timing and prevents filler from replacing an intended wait. Removing a block would let
  the previous block's filler continue into its time. An `ambient` or unclassifiable action may represent a wait, so
  recovery gives that block no action and `AMBIENT` filling.
- A number outside its domain is rejected or recovered from as the table says, never clamped.

## Fixture corpus

| Directory | Holds |
|---|---|
| `request/` | Request payloads the mod sends |
| `response/conforming/` | Response lines that satisfy every line-local rule |
| `response/nonconforming/` | Response lines that break at least one line-local rule |

The fixtures are the canonical examples: [`request/day-end-work-day.json`](fixtures/request/day-end-work-day.json) is a
full work-day request, [`request/during-rest-day.json`](fixtures/request/during-rest-day.json) a minimal one,
[`response/conforming/accepted-plan.json`](fixtures/response/conforming/accepted-plan.json) a plan, and
[`response/conforming/failure-input-invalid.json`](fixtures/response/conforming/failure-input-invalid.json) a failure
line. Formatting carries no meaning, so line fixtures are pretty-printed even though a line on the wire holds no
newline.

**Line-local rules** are the rules a line can be checked against without its request: JSON types, required fields,
unknown keys, the closed vocabularies, integers, formats, nulls under `args`, the choice between `plan` and
`failure`, `minutes` only for `ambient`, and `targetTypes` only for behaviors. The rules that need the request, which
are the menu, the parameters, `constraints`, and `nominalWake`, are not line-local, and neither are the rules relating
one field to another, such as anchor order. A line that breaks only those is conforming: SIS can produce it, and only
the mod can judge it.

| Directory | SIS asserts | The mod asserts |
|---|---|---|
| `request/` | The file decodes into its PLAN input type | The file validates against `request.schema.json` and equals, as parsed JSON, what the mod serializes from the case's domain values |
| `response/conforming/` | The file decodes into its response line type | The file validates against `response-line.schema.json`, and decoding it gives the case's expected outcome |
| `response/nonconforming/` | The file fails to decode | The file fails `response-line.schema.json` unless its case says no schema can reject it, and decoding it gives the case's expected outcome, which is never a plan accepted without a recovery |

- A response fixture answers the villager in `request/` whose `villagerId` it names, and is decoded against that
  villager's `menu` and `nominalWake`. Fixture villager ids are fixed UUIDs. A response fixture that names no fixture
  villager is a case of an ignored line.
- Each fixture's expected outcome is registered in the mod's conformance test, `PlanningWireContractTest`, keyed by
  the fixture's path within the corpus. The test discovers every file and fails on a file with no registered case and
  on a case with no file. Expectations stay in the test, so SIS's copy carries only the wire.
- Across `request/` and `response/conforming/`, every value of every closed vocabulary appears at least once, apart
  from the half-hour times, which follow from their format. The conformance test fails when a mod enum this document
  names gains a constant that no fixture uses, because a new value changes the protocol.
- `constraints` values in fixtures are examples, not the mod's tuning. Response fixtures stay well clear of every
  bound, so their meaning holds under the example values and under the mod's own.
- A schema cannot see a repeated key, so a nonconforming fixture whose only defect is one passes its schema; the
  registered case of `ignored-repeated-key.json` says so, and the conformance test fails when a case marked that way is
  rejected by its schema.
- Once a contract change lands, SIS regenerates its copy of the schemas and fixtures with its sync script, whose check
  mode fails while the two copies differ.
