# PERSONA wire contract

This document, the schemas beside it, and the fixtures in [`fixtures/`](fixtures) are the contract for the PERSONA
capability between the Settlements mod and the Settlements Inference Service (SIS). What every capability shares, from
the exchange and the envelope to the failure line and the conventions, is in the
[inference contracts](../README.md). Fixture paths below are relative to `fixtures/`.

The contract covers the PERSONA request payload and the response stream. The mod posts the payload in the envelope,
with `capability` `"PERSONA"`, to `/v1/persona`.

- A villager with a failure line, a rejected line, or no line when the stream ends keeps no persona and is requested
  again later. One villager's line never changes another villager's outcome.
- A persona is written once per villager and kept for the villager's life. SIS holds no state between requests, so two
  requests for one villager give two unrelated personas, and the mod decides which one a villager keeps.
- The request carries no name, profession, or position. A persona describes who the villager is from birth, and those
  facts either change later or are not settled when the request is sent.

## Normalized strings

A string is **normalized** when it holds no removed character, when its only white space is single ASCII spaces
between other characters, and when it has none at either end. White space is every Unicode White_Space character: the
no-break space, the ideographic space, the line and paragraph separators, and the line breaks among them. A character
that is not white space is a **removed character** when any of these holds:

1. It is a control (category Cc).
2. It is a format character (Cf): the zero-width space and joiner, the byte order mark, the soft hyphen, the
   bidirectional controls, and the tag characters U+E0001 and U+E0020 to U+E007F.
3. It is default-ignorable and not a format character. These are the code points with the Unicode property
   Default_Ignorable_Code_Point that are not Cf, as of Unicode 18.0, listed so that an implementation without the
   property applies the same set: U+034F, U+115F to U+1160, U+17B4 to U+17B5, U+180B to U+180D, U+180F, U+2065,
   U+3164, U+FE00 to U+FE0F, U+FFA0, U+FFF0 to U+FFF8, U+E0000, U+E0002 to U+E001F, and U+E0080 to U+E0FFF. They
   include the variation selectors, the combining grapheme joiner, the Hangul fillers, and the reserved
   default-ignorable ranges.
4. It is private use (Co): U+E000 to U+F8FF and planes 15 and 16.
5. It is a noncharacter: U+FDD0 to U+FDEF, and the last two code points of every plane (U+xFFFE and U+xFFFF).

White space is judged first, so the tab and the line break, which are controls too, count as white space and are not
removed characters. To normalize a string is to remove its removed characters, replace each run of white space with one
ASCII space, and trim both ends. Letters and marks of every script are kept.

A persona's text is read into every later prompt about its villager, so an invisible payload would persist and spread;
tag characters and variation selectors are documented channels for smuggling text invisibly. Minecraft draws
private-use characters as arbitrary icons through resource-pack fonts, which servers map to icons and ranks.

Other unassigned code points are kept: they draw as a visible missing-glyph box, so they hide nothing, and a later
Unicode version may assign them. Every rule only grows as Unicode adds characters, so SIS's Unicode data must be at
least as new as the mod's runtime. An older SIS could keep a character that a newer mod removes.

## Schemas

[`request.schema.json`](request.schema.json) describes the payload, and
[`response-line.schema.json`](response-line.schema.json) describes a response line: a result line, or the shared
failure line. The schemas leave out these rules:

- that a string is [normalized](#normalized-strings);
- the uniqueness of `villagerId` across the batch, which SIS checks when it reads the payload, and the mod's
  [validation](#validation) of a line against the batch it sent.

## Request

The fixtures under `request/` show complete payloads.

### Batch

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagers` | array of [villager requests](#villager-request) | required, nonempty | The villagers to write personas for, each `villagerId` at most once; at most 200 |

The mod keeps each batch within SIS's limit of 200 villagers.

### Villager request

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagerId` | UUID string | required | The villager; its response line names the same id |
| `spawnType` | `OriginType` constant name | required | How the villager came to exist |
| `isNitwit` | boolean | required | Whether the villager is a nitwit |
| `geneSignals` | array of [gene signals](#gene-signal) | required | Exactly one per gene dimension. Order carries no meaning; the mod writes them in `GeneType` declaration order so a request does not change between server starts |
| `lineage` | [lineage](#lineage) | optional | The parents' personas; present only when at least one parent had a persona when the villager was born |

### Gene signal

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `dimension` | `GeneType` constant name | required | The gene dimension |
| `value` | number from 0 to 1 | required | Where the villager sits on that dimension |

A value is a position on a fixed scale, not a rank among living villagers.

### Lineage

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `parentA` | lineage side | required | One parent's persona |
| `parentB` | lineage side | required | The other parent's persona |

A lineage side:

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `characterSketch` | string, at most 1000 long | required, possibly empty | The parent's character sketch, whole |

- A parent that had no persona has an empty `characterSketch`. At least one side of a lineage is not empty.
- A lineage is checked for length only, as sent: the bound in the table above. Its text may hold any characters,
  because a parent's persona can predate the rules on a persona's text. Before SIS quotes a parent to the model, it
  normalizes the parent's sketch. A sketch that normalizes to nothing is quoted as no description, like an empty one.

### Request validation

The envelope's `deadlineMillis` is the shared range, which the mod keeps within.

| Defect | Effect |
|---|---|
| The payload is not an object holding a `villagers` array, or holds an unknown or repeated top-level key | The whole request is refused with 422 `PAYLOAD_INVALID` |
| The batch holds more than 200 villagers | The whole request is refused with 422 `BATCH_TOO_LARGE`, before any item is decoded |
| The array is empty | The whole request is refused with 422 `PAYLOAD_INVALID` |
| An item has a `villagerId` that is missing, malformed, or the same as another item's, or cannot be read as an object, or has a key or `villagerId` text that cannot be decoded at all, such as a lone surrogate escape | The whole request is refused with 422 `PAYLOAD_INVALID`, since the item cannot be attributed to a villager |
| An item with a valid, unique `villagerId` fails to decode or breaks a bound: a gene set that is not one signal per dimension, a value outside its range, a lineage outside the bounds above, an unknown key inside the item, or an unknown enum constant | That villager gets a failure line with `INPUT_INVALID`, and the rest of the batch proceeds |
| Text in any other field cannot be decoded | That villager gets a failure line with `INPUT_INVALID` |

## Response lines

The fixtures under `response/` show complete lines. A line holds `persona` or `failure`, never both. A result line may
carry `failure` as null, which counts as omitted.

### Result line

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagerId` | UUID string | required | The villager this line answers |
| `persona` | [persona](#persona) | required | The villager's persona |

### Failure line

A failure line is the shared [failure line](../README.md#failure-line). Every code in its vocabulary is valid in a
PERSONA response, and `INPUT_INVALID` is the answer to a [villager defect](#request-validation).

### Persona

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `characterSketch` | string, 1 to 1000 long | required | Who the villager is, in the third person |
| `phrasing` | string, 1 to 300 long | required | How the villager puts a thought into words, in conversation and in thought alike |
| `delivery` | string, 1 to 300 long | required | How the villager sounds when they speak: pace, pauses, emphasis, or tone |

- Every string is [normalized](#normalized-strings), so none holds a line break.
- SIS normalizes the model's strings before it checks a bound, and never shortens a string to fit a bound. A persona
  it cannot write within the bounds becomes a failure line, so a kept string is always one the model finished.

## Validation

The mod decodes each line against the batch it sent. It recovers nothing: a persona is kept for the villager's life,
so a defective one is never repaired into a kept one.

| Location | Defect | Effect |
|---|---|---|
| Line | Not a single JSON object with unique keys; `villagerId` missing, not a UUID string, or not in the batch; or a line for the villager already arrived | Ignored |
| Line | An unknown key; `failure` beside `persona`, even when `persona` is null, or neither of them; or `failure` with an unknown key or a `reasonCode` outside the codes (`persona-null-beside-failure.json` pins the null case) | Rejected |
| Line | A valid failure line | Failed with its `reasonCode` |
| `persona` | Not an object, an unknown key, a field missing or of the wrong type, a field outside the bounds in [Persona](#persona), or a string that is not normalized | Rejected |

- An ignored line affects no villager. Its villager, if any, waits for its own line or for the stream to end.
- A rejected or failed villager keeps no persona and is requested again later, and so is a villager that gets no
  line.
- A value outside its bounds, or a string that is not normalized, is rejected, never trimmed, normalized, or clamped.

## Fixture corpus

| Directory | Holds |
|---|---|
| `request/conforming/` | Request payloads that satisfy every rule above, so SIS accepts every villager |
| `request/villager-nonconforming/` | Request payloads holding exactly one villager, which breaks a villager rule, so SIS fails it with `INPUT_INVALID` |
| `request/nonconforming/` | Request payloads SIS refuses whole |
| `response/conforming/` | Response lines that satisfy every rule above |
| `response/nonconforming/` | Response lines that break at least one rule |

The fixtures are the canonical examples: [`request/conforming/every-origin.json`](fixtures/request/conforming/every-origin.json)
is a batch of villagers with every origin, [`request/conforming/lineage-shapes.json`](fixtures/request/conforming/lineage-shapes.json)
shows each shape of lineage, [`response/conforming/result-with-plain-text.json`](fixtures/response/conforming/result-with-plain-text.json)
is a persona, and [`response/conforming/failure-input-invalid.json`](fixtures/response/conforming/failure-input-invalid.json)
a failure line. Formatting carries no meaning, so line fixtures are pretty-printed even though a line on the wire
holds no newline.

| Directory | SIS asserts | The mod asserts |
|---|---|---|
| `request/conforming/` | The file is accepted: every villager decodes into its PERSONA input type | The file validates against `request.schema.json` and equals, as parsed JSON, what the mod serializes from the case's domain values |
| `request/villager-nonconforming/` | The payload is accepted and its one villager is failed with `INPUT_INVALID` | The file fails `request.schema.json` unless its case says no schema can reject it; the mod's own serialization never produces these |
| `request/nonconforming/` | The whole payload is refused | The file fails `request.schema.json` unless its case says no schema can reject it; the mod's own serialization never produces these |
| `response/conforming/` | The file decodes into its response line type | The file validates against `response-line.schema.json`, and decoding it gives the case's expected outcome |
| `response/nonconforming/` | The file fails to decode | The file fails `response-line.schema.json` unless its case says no schema can reject it, and decoding it gives the case's expected outcome, which is never a persona accepted |

- A response fixture answers the villager `aaaaaaaa-aaaa-4aaa-8aaa-000000000001`, the one villager of the batch the
  mod decodes it against, and a response fixture that names no such villager is a case of an ignored line. Fixture
  villager ids are fixed UUIDs.
- Each fixture's expected outcome is registered in the mod's conformance test, `PersonaWireContractTest`, keyed by the
  fixture's path within the corpus. The test discovers every file and fails on a file with no registered case and on a
  case with no file. Expectations stay in the test, so SIS's copy carries only the wire.
- Across `request/conforming/` and `response/conforming/`, every constant of `OriginType` and `GeneType` and every
  `reasonCode`, `INPUT_INVALID` included, appears at least once. The conformance test fails when a mod enum this
  document names gains a constant that no fixture uses, because a new value changes the protocol.
- Conforming request fixtures cover a villager with no lineage, a lineage with both parents described, a lineage with
  one empty side, and a lineage with a side whose sketch normalizes to nothing.
- Villager-nonconforming request fixtures cover each villager defect: a gene set that is incomplete, duplicated, or
  holds a value out of range, a lineage out of bounds, an unknown key inside the item, and an unknown enum constant.
  Nonconforming request fixtures cover each whole-payload defect: not an object, no `villagers` array, an unknown
  top-level key, an empty batch, and a `villagerId` that is missing, malformed, or duplicated. A batch over the
  villager limit is checked by a test that builds one, not by a fixture.
- A schema cannot see a repeated key, an id repeated across items, or a string that is not normalized, so a
  nonconforming fixture whose only defect is one of those passes its schema; its registered case says so, and the
  conformance test fails when a case marked that way is rejected by its schema.
- Once a contract change lands, SIS regenerates its copy of the schemas and fixtures with its sync script, whose check
  mode fails while the two copies differ.
