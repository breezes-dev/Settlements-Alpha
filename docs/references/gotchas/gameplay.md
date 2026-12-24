# Gotchas: Items, Blocks, and Mobs

Vanilla rules of play that catch code acting on items, blocks, and mobs.
The [index](README.md) has the one-line version of each.

---

## P3 — Never mutate an in-use `ItemStack`'s data

Mutating the data of a stack the player is actively using cancels the use channel, ending the interaction mid-action.
Store channel state on a non-serialized player attachment and clear it in `releaseUsing`.

## P9 — A miss is still a `BlockHitResult`

`Minecraft.hitResult` reports a miss as `BlockHitResult.miss(...)` — the same class, not null and not another type — and
that result still answers `getBlockPos()` with the position where the ray stopped. **An `instanceof BlockHitResult`
check therefore passes while the player aims at open air.** Test `getType()`, never the class.

The field is also only assigned during a tick, so it is null on the frames between a level loading and its first tick.
Code that dereferences it must treat null as the miss it is.

Anything reading a look target should take it from whatever resolves it once for the frame rather than re-deriving it,
so one wrong check cannot disagree with another.

## P10 — The off-hand pass re-enters `useItemOn` with an empty stack

One right-click is up to two attempts. `Minecraft.startUseItem` loops `InteractionHand.values()` — main hand, then off
hand — and only a **consuming** result or `FAIL` leaves the loop. Anything non-consuming runs the whole per-hand
dispatch again with the off hand's stack, which for most players is `ItemStack.EMPTY`.

Inside `useItemOn` that second stack is indistinguishable from a player who deliberately clicked empty-handed. **A verb
keyed on "the hand is empty" therefore fires from an off hand the player never filled** — so it must also require
`hand == MAIN_HAND`. This is the same restriction vanilla applies to `useWithoutItem`, and a block that handles
empty-handed use inside `useItemOn` has to reproduce it rather than inherit it.

`FAIL` is the only non-consuming result that stops the loop, and it still permits `stack.useOn`, so it suppresses the
off-hand retry without costing vanilla placement.

## P44 — An animal drops a lead item once its leash holder is gone

A leashed animal checks its holder on its own tick. When the holder is dead or was removed, which includes an unload and
a change of dimension, the animal drops the leash and spawns a lead. **A mob that leashes an animal from code, with no
lead used up, gives a free one away each time it dies or leaves.**

The same happens when the two end up more than 10 blocks apart, such as when a wall holds the animal back while its
holder walks on.

Drop the leash yourself with `dropLeash(true, false)` the moment the holder dies or leaves (**P39**), before the animal
ticks again. A queue that waits for a later tick is too late. Drop it as well before it stretches to 10 blocks. Ours is
`BreedAnimalsBehavior`.

`setLeashedTo` on an animal that is already leashed replaces the leash and drops nothing, which destroys a player's
lead. Check `mayBeLeashed()` first.

A leash loaded from disk knows only its holder's id until the animal's first tick, so `getLeashHolder()` answers null
until then. To undo a leash that was saved, compare the id in `delayedLeashInfo` and clear the leash in
`EntityJoinLevelEvent`. If the holder never turns up, the animal drops a lead a few seconds later. Ours is
`UnfinishedTeardownServerEvents`.

## P45 — A furnace updates its lit look only when its fire starts or stops

The furnace compares whether it was burning at the start and at the end of its own tick, and sets the `LIT` block state
only when the two differ. **A `LIT` value set from code therefore stays until the next fire starts or stops**: a furnace
lit for show keeps glowing until someone uses it, and one put out while a player's fuel burns goes on cooking in the
dark.

When undoing such a change, set `LIT` to whether the furnace is really burning rather than simply to false. That answer,
`AbstractFurnaceBlockEntity.isLit`, is private and takes an invoker (**P4**). Ours is `ResetFurnaceLitObligation`.
