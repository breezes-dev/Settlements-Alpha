# Inference contracts

What every inference capability shares between the Settlements mod and the Settlements Inference Service (SIS), or any
other service that implements the same wire. Each capability has a folder holding its own README, its JSON Schemas, and
its fixtures; this document owns the rest. The mod's copy of each folder is the authority. SIS keeps a byte-identical
copy, generated from the mod's, and each side's tests parse every fixture with that side's own types.

| Capability | Folder |
|---|---|
| `PERSONA` | [`persona/`](persona/README.md) |
| `PLAN` | [`plan/`](plan/README.md) |

| Shared schema | Describes |
|---|---|
| [`envelope.schema.json`](envelope.schema.json) | The [envelope](#envelope) |
| [`failure-line.schema.json`](failure-line.schema.json) | The [failure line](#failure-line) |
| [`definitions.schema.json`](definitions.schema.json) | Value shapes the other schemas reference: a 32-bit integer, a UUID string, a registry id, and a block position |

A schema's `$id` identifies it and is not a location to fetch. Every `$ref` between schemas is relative to the
referring file.

## Exchange

- The mod sends `POST /v1/<capability>`, with the capability's name in lowercase, and the [envelope](#envelope) as the
  body.
- A successful response has a 2xx status and is a stream of newline-delimited JSON: one UTF-8 line per requested
  villager, holding either the capability's result line or a [failure line](#failure-line). A line is written as soon
  as that villager's outcome is known, so lines arrive in completion order.
- A response with a status outside 2xx carries no lines, and the mod treats it as a miss. SIS's
  [refusals](#refusals) are such responses.
- A 2xx response whose `X-Settlements-Inference-Protocol` header is missing or names a version other than the
  request's is also a miss: the mod discards its lines.
- One villager's line never changes another villager's outcome.

## Envelope

The envelope wraps every capability's payload. [`envelope.schema.json`](envelope.schema.json) describes it, and every
field is required.

| Field | Type | Meaning |
|---|---|---|
| `protocolVersion` | integer | The protocol the mod speaks, currently 4. SIS refuses a version it does not support |
| `requestId` | UUID string | Names the request in logs on both sides and in the response's `X-Settlements-Request-Id` header |
| `capability` | `MONOLOGUE`, `PERSONA`, or `PLAN` | The capability the payload is for; it must be the route's |
| `deadlineMillis` | integer, 1 to 1,200,000 | How long SIS may take to answer, in milliseconds. When it passes, every villager still waiting gets a `DEADLINE_EXCEEDED` failure line |
| `locale` | string, 1 to 16 lowercase ASCII letters, digits, or underscores, starting with a letter | The server's Minecraft language code, such as `en_us`. It names the language of the text SIS writes in every response |
| `payload` | object | The capability's request payload |

### Headers

| Header | Direction | Value |
|---|---|---|
| `Content-Type` | request | `application/json` |
| `X-Settlements-Inference-Protocol` | request | The envelope's `protocolVersion` |
| `Authorization` | request | `Bearer <key>`, sent only when the mod holds an API key |
| `X-Settlements-Inference-Protocol` | response | On an accepted response, the request's protocol version; on a refusal, the highest version SIS supports |
| `X-Settlements-Request-Id` | response | The envelope's `requestId`, on a refusal whenever the body held a readable `requestId` |
| `X-Settlements-Inference-Build` | response | The build of the service that answered, on every response; for logs and records, never for behavior |

## Refusals

A request that fails a check gets no lines. The response status is outside 2xx, and its JSON body is
`{"reasonCode": …}`, using a code from the table below, which is not the failure line's vocabulary. The mod treats
every refusal as a miss, so the code serves whoever reads the logs. SIS runs the checks in the table's order.

| Check | Status | `reasonCode` |
|---|---|---|
| The bearer token is missing or wrong | 401 | `UNAUTHORIZED` |
| SIS is shutting down | 503 | `SHUTTING_DOWN` |
| SIS has no free capacity for the request | 503 | `OVERLOADED` |
| The body is over SIS's size limit | 413 | `BODY_TOO_LARGE` |
| The body is not fully received within SIS's time limit | 408 | `BODY_READ_TIMEOUT` |
| The body is not an envelope, `protocolVersion` is missing or not an integer, `deadlineMillis` is outside 1 to 1,200,000, or `locale` is not a language code | 400 | `ENVELOPE_INVALID` |
| `protocolVersion` is outside the range SIS supports | 400 | `PROTOCOL_VERSION_UNSUPPORTED` |
| `capability` is not the route's | 400 | `CAPABILITY_MISMATCH` |
| The payload is not an object holding a `villagers` array, holds an unknown or repeated top-level key, or lacks a batch-level field the capability defines or holds one that is invalid | 422 | `PAYLOAD_INVALID` |
| The batch holds more villagers than SIS accepts | 422 | `BATCH_TOO_LARGE` |
| The batch is empty, or holds an item whose `villagerId` is missing, malformed, or repeated, so the item cannot be attributed to a villager | 422 | `PAYLOAD_INVALID` |
| SIS has too little free capacity for the batch's villagers | 503 | `OVERLOADED` |

An item with a valid, unique `villagerId` that otherwise fails SIS's input checks is not a refusal: that villager gets
an `INPUT_INVALID` failure line and the rest of the batch proceeds.

## Failure line

A villager SIS has no result for gets a failure line in every capability, whatever the cause, so the mod falls back at
once instead of waiting out the deadline. [`failure-line.schema.json`](failure-line.schema.json) describes it.

| Field | Type | Presence | Meaning |
|---|---|---|---|
| `villagerId` | UUID string | required | The villager this line answers |
| `failure` | object | required | `reasonCode`, required: why SIS has no result for this villager |

The line is closed and defines no result member, so a line that has a `failure` and also the capability's result key
breaks the contract, even when that key is null. Null means omitted only for the fields a line defines: a result line
defines `failure`, so it may carry it as null.

| `reasonCode` | Meaning |
|---|---|
| `DEADLINE_EXCEEDED` | The deadline passed before the result was ready, including time spent waiting to call the model |
| `INPUT_INVALID` | This villager's own request item failed SIS's input checks while the rest of the batch proceeded |
| `UPSTREAM_FAILED` | The model server was unreachable, returned an error, or returned a response SIS could not read |
| `OUTPUT_INVALID` | The model's output did not decode into a conforming result, for example because it was cut off |
| `INTERNAL_ERROR` | SIS failed for a reason no other code covers |

The mod reacts to every code alike. Codes support diagnosis; SIS's logs, correlated by the envelope's `requestId`,
carry the detail.

## Conventions

- JSON follows RFC 8259, encoded as UTF-8. Field names are camelCase.
- Object member order carries no meaning. Array order carries meaning unless the field is a set.
- A set is an array of distinct strings, or of objects with distinct ids. The mod writes every set in ascending order
  of its strings or ids, so a request and the prompt built from it do not change between server starts. In a
  response, the order and repetition of set members carry no meaning.
- An integer is a JSON number whose value is whole, as JSON Schema's `integer` reads it, within the signed 32-bit
  range: `30`, `30.0`, and `3e1` are the integer 30, `-0` is 0, and `30.5` is not an integer.
- A string's length counts Unicode code points.
- A UUID string is the canonical 36-character hyphenated form. The mod writes it in lowercase.
- A request never carries null or a key its contract does not define: the mod omits an optional field that has no
  value. SIS rejects a request with an unknown key.
- In a response:
    - null on an optional field means the field is omitted, and a required field that is null counts as missing;
    - an unknown key invalidates the object that holds it, and the capability's contract gives the effect;
    - keys within an object are unique.
- A closed vocabulary is either listed in a contract in full or named as a mod enum, whose constant names are its
  values. A capability's fixtures cover its vocabularies.

## Schemas and fixtures

A capability's schemas are JSON Schema draft 2020-12. They carry the rules a schema can state about a single document:
types, integers included, required members, unknown keys, closed vocabularies, formats, and nulls. The capability's
README lists the rules its schemas leave out, which are the ones that depend on the request or on another field. One
rule of the [conventions](#conventions) is also outside any schema, because a validator merges a repeated key: unique
keys stay in prose and in fixtures.

Each capability's fixtures are the canonical examples of its wire, and its README links the ones it describes. The
corpus holds nothing but fixtures, each one `.json` file holding one JSON value.

## Changing the wire

Any change to a field, an enum value, or a line shape is a protocol change on both sides. It lands as one change in the
mod: the contract, the schemas, the fixtures, and the registered cases of the conformance test.
