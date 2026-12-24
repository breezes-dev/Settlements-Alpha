# Gotchas

Traps in Minecraft, NeoForge, and the build that have cost real debugging time here. These are not conventions we chose;
they are properties of the platform that punish the obvious approach.

**Read this index before touching Minecraft or NeoForge integration, or the build.** Then read the full entry for every
line that matches your task. An entry explains how the trap bites, how it shows itself, and where our own code handles
it. The line here is enough to avoid it.

## Sides, data, and networking

Entries are in [sides_and_data.md](sides_and_data.md).

| Id | When you are about to | Do this |
|---|---|---|
| P1 | write an entity constructor | Never resolve server components or touch server-owned state there, because it runs on both sides and possibly before the server graph exists. Defer it to a later lifecycle hook. A side check is not enough |
| P2 | read a datapack-backed registry from client code | Don't. It is empty in multiplayer. Sync the resolved value to the client instead |
| P16 | time client state that can outlive a world | Use `ClientMonotonicClock`. Game time can jump backward when the player joins another world |
| P18 | change what a payload, a synced attachment, or synced entity data reads or writes | Bump `PacketRegistry.NETWORK_VERSION`. NeoForge compares only that version, never the codecs |
| P19 | gate something on a dimension tag | Rely on `DimensionTagBindingServerEvents`, which binds those tags at server start. Vanilla leaves them empty for the whole first session of a new single-player world |

## World state and saving

Entries are in [world_and_saving.md](world_and_saving.md).

| Id | When you are about to | Do this |
|---|---|---|
| P11 | cache an answer worked out from block states | Give the cache a maximum age as well as a key. Nothing reports that a block changed or that a chunk arrived late |
| P14 | decode a saved or hand-edited list | Recover the good elements on the list codec itself. A lenient optional field throws away the whole list over one bad element |
| P17 | save entity state in an attachment | Keep the state in the attachment itself. A copy made in `addAdditionalSaveData` is always one save behind |
| P37 | save a record of a change made to the world | Save it with the thing it describes: on the chunk for a block, and on the entity for an entity. The two reach the disk at different times |
| P38 | treat a missing entity as gone | Check `ServerLevel.areEntitiesLoaded` first, and keep hold of an entity you spawned instead of looking it up by id. Entities arrive after their chunk's blocks |
| P39 | clean up when an entity goes away | Use `EntityLeaveLevelEvent`, and `die` for work that ends at death. An unload, a quit, and a change of dimension never call `remove` |
| P40 | restore something when its chunk loads | Handle entities leaving the level too, because a chunk can return with no second `ChunkEvent.Load`. Never touch the level inside that event |
| P41 | add an entity that must not be saved | Build its type with `noSave()`. Overriding `shouldBeSaved` leaves the entity in memory after its chunk unloads |
| P42 | store data on a chunk | Use the chunk's own `setData` for anything saved. The attachment holder's method doesn't mark the chunk for saving |

## Items, blocks, and mobs

Entries are in [gameplay.md](gameplay.md).

| Id | When you are about to | Do this |
|---|---|---|
| P3 | change the data of an item while a player is using it | Don't, because it cancels the use. Keep the state on a player attachment and clear it in `releaseUsing` |
| P9 | read `Minecraft.hitResult` | Test `getType()`, never the class, because a miss is also a `BlockHitResult`. Treat null as a miss |
| P10 | handle an empty-handed click in `useItemOn` | Require `hand == MAIN_HAND`. The off hand retries every click that nothing consumed |
| P44 | leash an animal from code | Skip an animal that is already leashed, or its lead is destroyed. Drop your own leash when the holder dies or leaves, and before it stretches to 10 blocks. Otherwise the animal drops a free lead |
| P45 | change whether a furnace looks lit | Set it back to whether the furnace is really burning. Vanilla updates it only when a fire starts or stops |

## GUI, HUD, and text

Entries are in [gui.md](gui.md).

| Id | When you are about to | Do this |
|---|---|---|
| P12 | fade text out | Keep the alpha byte at 4 or above, and stop drawing separately. The font renderer draws anything lower fully opaque |
| P13 | put an inline icon's private-use character in a file | Write it as a `\uXXXX` escape. The raw character is invisible to editors and tools, and edits silently drop it |
| P20 | clip a drawing with `GuiGraphics` | Compute your own scissor for any other render target or a transformed pose. `enableScissor` uses the window's pixels and ignores the pose |
| P24 | register a GUI layer | Check `options.hideGui` yourself if the layer belongs to the HUD. Mod layers draw even while F1 hides the GUI |
| P25 | center on, or pick against, the middle of the GUI | Use `getWidth() / getGuiScale()` and the raw cursor. Half the scaled size is off at some window sizes |
| P31 | blit inside `GuiGraphics.drawManaged` | Move the blit after the block. It draws beneath fills and text issued before it |
| P32 | tell a screen closing itself from one being replaced | Record the close in `onClose` and read it in `removed()`. Let `added()` run twice |
| P33 | free resources from a GUI layer | Free anything tied to the world from a lifecycle event as well. Layers don't run while no level is loaded |
| P34 | keep a GUI layer sharp behind a screen | Draw the backdrop in the layer and skip the screen's background, which darkens and can blur what is already drawn |
| P36 | draw in 3D from a GUI layer | Clear depth first. Layers inherit the depth that earlier layers wrote |

## Rendering

Entries are in [rendering.md](rendering.md).

| Id | When you are about to | Do this |
|---|---|---|
| P8 | advance state or draw decoration in an entity render callback | Advance once per entity tick and partial tick, and skip decoration in a marked supplementary pass. An entity can be drawn more than once a frame |
| P21 | allocate or resize a `RenderTarget` | Set its filters again after every allocation, and rebuild its mip levels after every draw |
| P22 | resize, clear, or free a `RenderTarget` mid-frame | Rebind the main target with its viewport and set the depth test again |
| P23 | change the projection matrix for a draw | Save and restore it yourself. `RenderSystem`'s backup has a single slot, so nested backups overwrite each other |
| P26 | upload a `VertexBuffer` | Call `bind()` before and `unbind()` after, or the upload rewires whichever vertex array is bound |
| P27 | draw by hand after a `RenderType` | Set the depth test before each draw. The render type's clear turns it off |
| P28 | set entity lights in the GUI | Call `Lighting.setupFor3DItems()` afterward. The previous lights can't be read back |
| P30 | fade a textured quad out | Fade through `setShaderColor`, not vertex alpha, which the shader cuts off at a tenth |
| P35 | draw a sprite into an empty render target | Composite the result with premultiplied blending, or translucent edges darken twice |
| P43 | add an entity type | Register a renderer for it in the same change, even when it reuses a vanilla entity class. Without one the client crashes |

## Blockbench models

Entries are in [models.md](models.md).

| Id | When you are about to | Do this |
|---|---|---|
| P15 | rotate an exported model from code | Rotate about the offset its baked root bone reports, not about the draw origin |
| P29 | turn Blockbench angles into `ModelPart` rotations | Negate yaw and pitch, but not roll |

## Build and mixins

Entries are in [build.md](build.md).

| Id | When you are about to | Do this |
|---|---|---|
| P4 | call a private vanilla method | Use an `@Invoker` mixin whose name differs from the vanilla method's, or it calls itself forever |
| P5 | touch Dagger's dependencies | Keep `javax.inject` on the runtime classpath, as a single artifact. Moving to `jakarta.inject` doesn't remove the need |
| P6 | bundle a new dependency with `jarJar` | Extend the `buildSrc` transform if the jar has no manifest, because the task fails on it |
| P7 | change the Gradle daemon's JDK | Don't, unless you are migrating the build. The Gradle version in use can't run on the newest JDKs |

## Adding a gotcha

A trap belongs here if it would still exist after a full rewrite of this mod on the same platform. A trap in *our*
subsystems belongs in that subsystem's reference doc or Javadoc instead, where whoever changes it is already working
(**F1**).

1. Confirm it against Minecraft's or NeoForge's own source, or in the game.
2. Add the entry to the file whose readers would hit it. Say what the platform does, what goes wrong and how it shows
   itself in bold, and what to do instead. Name our own code that does it, if there is any.
3. Add its line to this index in the same edit. The middle column is what the reader is about to do, not the trap's
   name, since a reader who knew the name wouldn't need the line.

Ids follow the [standards' rules for ids][standards-ids]: they are never renumbered or reused. The next one is one past
the highest here.

[standards-ids]: ../../standards/README.md#how-to-read-these
