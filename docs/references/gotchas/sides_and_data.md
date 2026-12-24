# Gotchas: Sides, Data, and Networking

What exists on which side, when data packs and tags arrive, and what keeps two builds compatible.
The [index](README.md) has the one-line version of each.

---

## P1 — Entity constructors run on both logical sides

Never resolve server components or touch server-owned state in an entity constructor. It runs during client-side
construction too, and the server graph may not exist yet even on the server. The result is a crash on dedicated servers
and replay clients.

Defer that work to a lifecycle point where the server graph is available. A logical-side check does **not** substitute
for deferral — it does not solve early construction. Where the deferred hook can itself run client-side, guard it by
side as well.

## P2 — Datapack-backed registries do not exist on the client

Never resolve a datapack reload-listener registry from client code. It is server-only and reads empty in multiplayer, so
the bug appears only on a real server. Denormalize the resolved value into synced block-entity NBT instead, and let the
client read that.

## P16 — World game time cannot time client state that survives a world change

`Level#getGameTime()` belongs to the loaded world. Joining another save or server can produce a lower value, so a
client deadline retained from the previous world can suppress work until the new world's clock catches up.

Use `ClientMonotonicClock` for client throttles and timeouts measured in real elapsed time, including those whose state
survives disconnects. Gameplay delays measured in simulation ticks should keep using game time, with their timestamps
scoped to that world.

## P18 — Payload negotiation compares a version string, never the codecs

When a client connects, NeoForge compares the version string each shared payload channel was registered under, and
refuses the join on a mismatch. It never inspects the codecs. **Two builds whose codecs differ under one version string
therefore connect cleanly** and fail at the first packet one side encodes differently from how the other decodes. The
result is a decode error that disconnects the player mid-game, or, where the bytes still parse, values that land in the
wrong fields with no error at all. Two swapped fields of the same type are enough. A payload only one side has fails
another way: an optional channel is dropped silently at negotiation, and the side that still sends it throws when it
does.

The version is therefore a hand-kept promise that the wire format has not changed. Bump it with any change to what a
payload's codec writes or reads, and whenever a payload is added or removed. Ours is `PacketRegistry`'s
`NETWORK_VERSION`. Synced attachments count too. Their sync handlers write into NeoForge's own payload, whose version
NeoForge keeps, so ours is the only guard on their format: bump it when what an attachment's sync handler writes or
reads changes.

Synced entity data counts too: vanilla assigns accessor ids in definition order, so differing definitions can assign
values to the wrong fields, throw on a serializer mismatch, or index beyond the client's data array. NeoForge never
negotiates those definitions; bump the version when they change.

`RegisterPayloadHandlersEvent#registrar(String)` takes that version, not a namespace. Passing the mod id, which reads
naturally there, keeps the check wired up while making every pair of builds pass it.

## P19 — A new world's dimensions start without their tags

The Create World screen binds the data packs' tags while the world is still being configured, then builds the world's
dimension registry (`minecraft:dimension`, `LevelStem`) afresh from the chosen preset and starts the server with it. The
tags were bound to the registry it replaced, so **for the whole first session of a world created in single player,
every dimension tag reads empty**. `Holder#is` answers false rather than failing, so a dimension gate built on a tag
refuses every dimension. It does so without a word, and only in a brand-new world. Opening the world again, a `/reload`,
and a dedicated server's start all bind the tags properly, which makes the trap look like a regression, since an
existing test world never shows it. Other registries keep their tags; only the dimension layer is replaced.

Bind the dimension tags again at server start, before any level loads, against the server's own registry: load them with
vanilla's `TagLoader` from the server's resource manager, as a reload does. Ours is `DimensionTagBindingServerEvents`.
