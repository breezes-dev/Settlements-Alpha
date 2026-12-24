# Gotchas: World State and Saving

When chunks and entities load, unload, and reach the disk, and what a saved value survives.
The [index](README.md) has the one-line version of each.

---

## P11 — A cache keyed on reported inputs never sees the world change

Anything derived from block states — a cell count, a reachability answer, a footprint check — depends on inputs nothing
reports to the reader: a block paved over, flooded, or simply not yet streamed in while chunks are still arriving after
a join or a teleport. None of that moves a key built from synced entity fields, so **key equality alone pins the first
answer ever computed**, and a value taken mid-chunk-load stays wrong for as long as it is read.

Key equality covers the inputs that can be observed changing; a **max age** covers the ones that cannot. Both terms are
needed, and the age term is not redundant with the others.

## P14 — A lenient list field discards the whole list, not just the bad element

A list codec tracks per-element decode failures internally and can still surface the successfully-decoded elements as a
*partial* result, but wrapping that list in a lenient optional field never looks at the partial: lenient field decoding
treats "this field's decode carries any error" as "the field is absent" and substitutes the field's default whole. **One
hand-edited or corrupted element therefore silently erases every element the list held, not only the corrupted one** —
the opposite of the entry-scoped drop a lenient wrapper is reached for in the first place.

Recovering the list's own partial result — the elements that decoded cleanly — needs a combinator applied to the list
codec itself, before any optional-field wrapping, that promotes a partial result to a success while logging what was
dropped and why. A plain (non-lenient) optional field can then sit on top for the field's own presence, since the list
codec beneath it no longer surfaces per-element failures as field-level errors at all.

A codec-backed attachment compounds this: reading it discards the *whole attachment* on any decode error that isn't a
clean success, so the same swallow-everything failure mode reaches all the way up from one corrupted element to every
entry the attachment held.

## P17 — An entity's attachments are written before `addAdditionalSaveData`

NeoForge's entity save puts the attachments into the tag first and calls `addAdditionalSaveData` afterwards. A `setData`
made inside that hook, the obvious place to copy a field into an attachment, lands after the tag is built, so **every
save writes the copy the previous save made**. Nothing fails, and each save looks complete. State is lost only when a
save is the entity's last before a reload, a portal trip or a conversion, which presents as random rollback rather than
as an ordering problem.

Keep the state in the attachment itself. Hold either the live object, which `getData` returns and NeoForge serializes as
it stands at save time, or an immutable value replaced with `setData` on every change. Never keep the authoritative copy
in a field and mirror it into an attachment: that is two copies of one fact (**F2**), and the save order guarantees they
disagree. A load replaces an attachment's object with a freshly read one, so code must not hold that object across
ticks.

`getData` also creates the default on first access, on whichever side it runs. A read on the client's copy creates an
attachment there, and a debug save of that copy then writes it. Reads that must not create one use `getExistingData`.

Related in kind: a `MemoryModuleType` registered without a codec is never saved with the brain, although setting and
reading it work normally until the next load. A memory that must persist needs a codec, not an attachment carrying it.

## P37 — A chunk's blocks and its entities are saved separately

A chunk is written as two pieces of data, its blocks and its entities, at different times. The server keeps saving
changed chunks while it runs, so a changed block usually reaches the disk within seconds. Entities are written only when
the whole world is saved, as the autosave and pausing a single-player game do, or when their chunk unloads. **After a
crash or a kill, a world can hold a changed block beside entities from minutes earlier.** Two entities in different
chunks can disagree the same way, since each chunk's entities are written on their own.

Save a record in the same piece of data as the thing it describes: on the chunk for a block, and on the entity for an
entity. A record kept anywhere else, such as on the mob that made the change, goes missing in exactly the crash it was
meant for. Ours are the attachments `BLOCK_TEARDOWN_RECORDS` and `LEASH_TEARDOWN_RECORD`.

## P38 — A chunk's blocks load before its entities

Entities are read from the disk on their own and arrive after their chunk's blocks. In between, `isLoaded` answers true
while `getEntity` and every entity search find nothing. **Code that takes a missing entity to be gone acts on one that
is still loading**, and only when it happens to run right after a load, so the fault is rare and looks random.

Before treating an entity as gone, check `ServerLevel.areEntitiesLoaded` for the chunk it would be in. Ours is
`ValidateNearbyHome`.

An entity that code spawns into such a chunk is hidden the same way. It is in memory, but no lookup finds it until the
rest of the chunk's entities appear. Keep the entity itself rather than its id when you must act on it later. Ours is
`DiscardEntityObligation`.

## P39 — An unload, a quit, and a change of dimension never call `Entity.remove`

Vanilla marks an entity that leaves these ways with `setRemoved`, which is final and skips every override of `remove`.
**Cleanup that lives in `remove` therefore never runs on an ordinary quit.** `EntityLeaveLevelEvent` is the one hook
that covers them all:

| How a mob goes away | `die` | `remove` | `EntityLeaveLevelEvent` |
|---|---|---|---|
| Killed | at once | when its death animation ends | with `remove` |
| Discarded, or converted into another mob | never | at once | with `remove` |
| Its chunk goes out of range | never | never | yes, before `getRemovalReason()` is set |
| Another dimension | never | never | yes |
| The server stops | never | never | yes, but no level ticks afterward |

Undo what a leaving entity changed from that event. Work queued there for a later tick is lost when the server stops, so
anything a save can catch also needs a record that the next load undoes (**P37**). The event fires before the leaving
entities are saved, so a change it makes to one of them reaches the disk. End work that must not outlast the mob in
`die`: until its death animation ends, a dying mob is still in the level, but its brain no longer ticks.

## P40 — A chunk can come back into range without a second `ChunkEvent.Load`

A chunk that goes out of range loses its entities right away, but its blocks stay in memory until it is much farther
out. When a player turns back before then, the entities are read again as new objects, and **the chunk returns with no
`ChunkEvent.Unload` and no second `ChunkEvent.Load`**. Neighboring chunks can also part ways, with one chunk's entities
gone while the other's never left. Cleanup that runs only on chunk load misses every such short walk.

Handle what an entity leaves behind when the entity leaves (**P39**), as well as on chunk load. `ChunkEvent.Load` can
fire before the chunk is ready, and touching the level from it can deadlock chunk loading, so queue the work for a level
tick. Ours is `UnfinishedTeardownServerEvents`.

## P41 — `noSave()` removes an entity with its chunk, and overriding `shouldBeSaved` does not

Both keep an entity off the disk. When a chunk unloads, though, vanilla removes only the entities whose `shouldBeSaved`
answers true, and an entity type built with `noSave()` still answers true. **An entity that overrides `shouldBeSaved` to
return false stays in memory after its chunk unloads**, and it is there again when the chunk returns.

Build the entity type with `noSave()` for a prop that must not outlast a session, and with `noSummon()` if players
should not create it. Such a prop also vanishes when its own chunk unloads while its owner's stays loaded, so code that
uses it must tolerate finding it gone. Ours is `UNSAVED_BLOCK_DISPLAY`.

## P42 — Only a chunk's own `setData` marks the chunk for saving

`chunk.setData` marks the chunk as changed and then stores the value. `chunk.getAttachmentHolder().setData` stores the
value alone, and so does changing an object that `getData` returned. **Such a value reaches the disk only if something
else changes the chunk**, so it survives in a busy chunk and is lost in a quiet one.

Write saved data with the chunk's own `setData` and `removeData`, replacing the whole value on every change. The
holder's methods suit data that is synced and never saved, where marking the chunk would cause a pointless save. Ours is
`BlockTeardownObligation` for the first and `SettlementClaimSyncServerEvents` for the second.
