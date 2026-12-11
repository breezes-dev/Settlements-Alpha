# Platform Standard

Traps in Minecraft, NeoForge, and the build that have cost real debugging time here. These are not conventions we chose;
they are properties of the platform that punish the obvious approach.

A trap belongs here if it would still exist after a full rewrite of this mod on the same platform. A trap in *our*
subsystems belongs in that subsystem's reference doc or Javadoc instead, where whoever changes it is already working
(F1).

---

## Runtime

### P1 — Entity constructors run on both logical sides

Never resolve server components or touch server-owned state in an entity constructor. It runs during client-side
construction too, and the server graph may not exist yet even on the server. The result is a crash on dedicated servers
and replay clients.

Defer that work to a lifecycle point where the server graph is available. A logical-side check does **not** substitute
for deferral — it does not solve early construction. Where the deferred hook can itself run client-side, guard it by
side as well.

### P2 — Datapack-backed registries do not exist on the client

Never resolve a datapack reload-listener registry from client code. It is server-only and reads empty in multiplayer, so
the bug appears only on a real server. Denormalize the resolved value into synced block-entity NBT instead, and let the
client read that.

### P3 — Never mutate an in-use `ItemStack`'s data

Mutating the data of a stack the player is actively using cancels the use channel, ending the interaction mid-action.
Store channel state on a non-serialized player attachment and clear it in `releaseUsing`.

### P4 — Reach non-public Minecraft methods with an `@Invoker` mixin

An `@Invoker` is the supported route to a private or protected vanilla method.

**The wrapper must not share the vanilla method's signature.** A same-signature wrapper re-dispatches virtually and
recurses until the stack overflows. Give it a distinct name.

### P8 — A supplementary entity render re-enters every render callback

Drawing an entity again in a frame — to feed an effect buffer such as the outline pass — re-enters the entity render
events and every render layer on that entity. Nothing in the callback distinguishes the extra call from a new frame, so
a listener that advances state on every call, or draws decoration the effect has no use for, runs twice against one
frame: anything aged per call ages at double rate, timers expire early, and per-call work doubles for every entity in
the pass.

State advanced once per sample — keyed to the entity's own tick count and the render's partial tick, and changed only
when that key moves on — is immune: whichever call reaches a sample first advances it, and any other finds it already
there. The order is not fixed. A supplementary pass that picks its entities differently from vanilla's own pass, by
frustum alone for instance, can draw an entity vanilla skipped that frame, so its call may be the only one; and while
the game is paused or ticks are frozen, the next frame's vanilla pass samples the same key after it. Such a pass must
render with the partial tick vanilla's pass uses for that entity, or the two calls are two samples.

Everything else must identify the pass from inside the callback. Mark the `MultiBufferSource` the supplementary pass
hands to the dispatcher, and have every listener that does per-call work or draws decoration outside the effect return
on seeing that mark. **A listener that omits the check fails silently** — no exception, only something running at the
wrong rate — so adding one is a seam that has to be walked, not a change that announces itself.

### P9 — A miss is still a `BlockHitResult`

`Minecraft.hitResult` reports a miss as `BlockHitResult.miss(...)` — the same class, not null and not another type — and
that result still answers `getBlockPos()` with the position where the ray stopped. **An `instanceof BlockHitResult`
check therefore passes while the player aims at open air.** Test `getType()`, never the class.

The field is also only assigned during a tick, so it is null on the frames between a level loading and its first tick.
Code that dereferences it must treat null as the miss it is.

Anything reading a look target should take it from whatever resolves it once for the frame rather than re-deriving it,
so one wrong check cannot disagree with another.

### P10 — The off-hand pass re-enters `useItemOn` with an empty stack

One right-click is up to two attempts. `Minecraft.startUseItem` loops `InteractionHand.values()` — main hand, then off
hand — and only a **consuming** result or `FAIL` leaves the loop. Anything non-consuming runs the whole per-hand
dispatch again with the off hand's stack, which for most players is `ItemStack.EMPTY`.

Inside `useItemOn` that second stack is indistinguishable from a player who deliberately clicked empty-handed. **A verb
keyed on "the hand is empty" therefore fires from an off hand the player never filled** — so it must also require
`hand == MAIN_HAND`. This is the same restriction vanilla applies to `useWithoutItem`, and a block that handles
empty-handed use inside `useItemOn` has to reproduce it rather than inherit it.

`FAIL` is the only non-consuming result that stops the loop, and it still permits `stack.useOn`, so it suppresses the
off-hand retry without costing vanilla placement.

### P11 — A cache keyed on reported inputs never sees the world change

Anything derived from block states — a cell count, a reachability answer, a footprint check — depends on inputs nothing
reports to the reader: a block paved over, flooded, or simply not yet streamed in while chunks are still arriving after
a join or a teleport. None of that moves a key built from synced entity fields, so **key equality alone pins the first
answer ever computed**, and a value taken mid-chunk-load stays wrong for as long as it is read.

Key equality covers the inputs that can be observed changing; a **max age** covers the ones that cannot. Both terms are
needed, and the age term is not redundant with the others.

### P12 — The font renderer reads a near-zero alpha as no alpha at all

Text drawing treats a packed color whose alpha byte is below 4 as a color that never specified an alpha channel, and
substitutes fully opaque. **Text faded toward invisible therefore does not disappear — it flashes back to full
brightness** on whichever frame lands in that range. Whether any frame of a given fade lands there depends on where the
frame times happen to fall, so the flash is intermittent, and it presents as a blink at the end of an animation rather
than as anything to do with color.

Clamp the alpha *byte* up to the floor, never down through it, and let a separate visibility decision — not the color —
be what stops the draw. Four out of 255 is under two percent opacity, so the clamp costs nothing visible.

Clamping the *fraction* being scaled instead is the wrong repair for the same symptom: it brightens a translucent base
color across its entire fade rather than only at the tail, which is a defect that never announces itself.

### P13 — A private-use codepoint is stored correctly and shows up nowhere

Inline icons are drawn by mapping a texture to a codepoint in a private font, which puts a Private Use Area character
(`\uE000` and up) into source, resource JSON, and any tooling in between. Nothing renders a glyph for it outside the
game, so **the character survives the file while vanishing from every view of that file** — editors, diffs, terminal
output, and the reads a tool performs before editing. A read-then-write round trip silently drops it, and an edit
matched against text containing one silently fails to match.

That is worse than an encoding that fails outright, because every check short of running the game reports success.

Write these as `\uXXXX` escapes everywhere — Java, JSON, docs, commit messages. Both forms parse to the same codepoint,
and only the escape is legible to the tools that have to maintain it. Where one has to be produced programmatically,
build it from a char code rather than typing it, or the generating script is itself unreadable.

Related in kind: a raw control character makes git classify a file as binary, so its diff disappears from review
entirely. Any non-printing character in source is worth this suspicion.

### P14 — A lenient list field discards the whole list, not just the bad element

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

### P15 — A Blockbench group's origin exports as its bone's offset

Moving a group's origin re-pivots the rig in Blockbench and moves the **bone** in the export, leaving that group's
geometry standing off the origin it is drawn at by exactly the distance the pivot moved. The model still renders where
it did, so the export looks correct from every angle that does not rotate it.

**A rotation applied at the draw origin therefore swings the model around a point that far away** rather than turning it
about the pivot that was chosen. Nothing reports the discrepancy, and the severity scales with the correction: nudging a
pivot slightly still looks roughly right, while moving it the length of the model makes the rotation orbit a point out
in space — which presents as a socket or placement fault, since the pivot is the one thing that was just made correct.

Rotate about an offset the model reports from its own baked root bone instead of about the draw origin. Derive that
offset from the bone rather than restating it as a literal: a hand-copied copy is invalidated by the next export, and
invalidated specifically by whoever is re-pivoting the rig, who has no reason to look for it (**F1**).

### P16 — World game time cannot time client state that survives a world change

`Level#getGameTime()` belongs to the loaded world. Joining another save or server can produce a lower value, so a
client deadline retained from the previous world can suppress work until the new world's clock catches up.

Use `ClientMonotonicClock` for client throttles and timeouts measured in real elapsed time, including those whose state
survives disconnects. Gameplay delays measured in simulation ticks should keep using game time, with their timestamps
scoped to that world.

### P17 — An entity's attachments are written before `addAdditionalSaveData`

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

### P18 — Payload negotiation compares a version string, never the codecs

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

### P19 — A new world's dimensions start without their tags

The Create World screen binds the data packs' tags while the world is still being configured, then builds the world's
dimension registry (`minecraft:dimension`, `LevelStem`) afresh from the chosen preset and starts the server with it. The
tags were bound to the registry it replaced, so **for the whole first session of a world created in single player,
every dimension tag reads empty**. `Holder#is` answers false rather than failing, so a dimension gate built on a tag
refuses every dimension. It does so without a word, and only in a brand-new world. Opening the world again, a `/reload`,
and a dedicated server's start all bind the tags properly, which makes the trap look like a regression, since an
existing test world never shows it. Other registries keep their tags; only the dimension layer is replaced.

Bind the dimension tags again at server start, before any level loads, against the server's own registry: load them with
vanilla's `TagLoader` from the server's resource manager, as a reload does. Ours is `DimensionTagBindingServerEvents`.

## Rendering

### P20 — `GuiGraphics` clips in the window's pixels

`GuiGraphics.enableScissor` converts its rectangle to scissor pixels with the window's height and GUI scale, and it
ignores the pose. **Drawing into any other render target, a scissor set through it cuts the wrong rows and columns**,
and under a translated or scaled pose it clips where the untransformed rectangle would sit. Its `guiWidth` and
`guiHeight` read the window too. `containsPointInScissor` tests the outermost clip on its stack rather than the
innermost, so a point outside a nested clip still reports as inside.

Graphics aimed at another target need their own scissor, computed in that target's pixels, and their own width and
height. Ours is `PageCanvas`.

### P21 — Every `RenderTarget` allocation resets its texture to nearest, with no mip levels

`RenderTarget.createBuffers`, which the constructor and every `resize` run, sets the color texture's minification and
magnification filters to nearest and allocates only mip level 0. A filter set before a resize is silently lost. A
mipmapped minification filter set after it, with no mip chain behind it, leaves the texture incomplete, and **an
incomplete texture samples as black**. `setFilterMode` cannot set a mipmapped filter either: it applies one filter to
both minification and magnification.

Set the filters again after every allocation, through `GlStateManager` so vanilla's binding cache stays true, and
regenerate the mip chain after every draw into the target. Ours is `PageSurface`.

### P22 — Allocating, clearing, or freeing a `RenderTarget` leaves the default framebuffer bound

`resize`, `clear`, and `destroyBuffers` each end with framebuffer 0 bound, and `resize` and `clear` leave the viewport
at the target's size. `resize` also turns depth testing on. **Partway through the GUI pass, everything drawn afterward
then lands outside the main target or in the wrong part of it**, which presents as GUI elements vanishing, or drawing
in a corner, on the frame that rebuilt a target and only then. A `PostChain` allocates its targets the same way when it
is built or resized.

After any of them, rebind the main target with its viewport, `getMainRenderTarget().bindWrite(true)`, and set the depth
test as the following drawing needs it.

### P23 — `RenderSystem`'s projection backup has one slot

`backupProjectionMatrix` and `restoreProjectionMatrix` share a single saved matrix. **A nested backup, such as a helper
that backs up inside a caller that already has, overwrites the outer one**, and the outer restore then reinstates the
inner caller's projection.

Save the reference `getProjectionMatrix` returns, with `getVertexSorting`, and set both back afterward.
`setProjectionMatrix` stores a copy rather than mutating the matrix it replaces, so the saved reference stays intact.

### P24 — Mod GUI layers draw while F1 hides the GUI

Vanilla's HUD layers draw only while `options.hideGui` is false, a condition NeoForge attaches to every vanilla layer
except the sleep overlay, which vanilla registers ungated. A layer registered through `RegisterGuiLayersEvent` gets no
such condition, so **it draws while F1 hides the GUI unless it checks `hideGui` itself**. Each mod layer decides: one
that belongs to the HUD must hide with it, and one that stands in for a screen must not, since vanilla draws its screens
whatever F1 says. Ours is `ClientSurfaceSuppression`.

### P25 — The GUI's center is not half its scaled size

The GUI projection spans the window's width and height divided by the unrounded GUI scale, while
`Window.getGuiScaledWidth` and `getGuiScaledHeight` round up. **Wherever the window's size is not a multiple of the GUI
scale, half the scaled size lies up to half a GUI pixel right of and below the true center**, so anything centered on
it, or picked against it, misses by that much at some window sizes only.

Center on `getWidth() / getGuiScale()` and its height counterpart. Pick from the raw cursor, `mouseHandler.xpos()` and
`ypos()`, rather than a screen's mouse coordinates, which are scaled by the rounded size and reach `render` as whole GUI
pixels.

### P26 — `VertexBuffer.upload` writes into whichever vertex array is bound

`upload` sets up the vertex format's attributes and binds its index buffer without binding the buffer's own vertex
array first. Both are vertex-array state, so **an upload with another vertex array bound rewires that one to this
buffer's data**. The upload itself succeeds, and the damage shows only where that other array is drawn next, as a
vanilla mesh drawing garbage or nothing.

Call `bind()` before `upload` and `VertexBuffer.unbind()` after it, as vanilla's own uploads do.

### P27 — A `RenderType`'s clear turns depth testing off

The depth-test shard's clear disables depth testing and resets the depth function to less-or-equal, for every type
that tested depth at all. Inside a buffer source the next batch sets its own state, but **a draw made by hand after
`clearRenderState` runs untested**, and geometry meant to sit behind earlier parts shows through them.

Set the depth test explicitly before each draw that follows a render type's clear.

### P28 — Entity lights can be set but not read back

`RenderSystem.setShaderLights` keeps the two direction vectors it is given by reference and has no getter, so **a draw
that sets its own lights cannot save and restore whatever was set before**, and everything drawn later is lit by them.
In the GUI pass, `GameRenderer` sets `Lighting.setupFor3DItems()` before the layers and the screen, and `GuiGraphics`
returns to it after each flat item.

After drawing with lights of your own in the GUI pass, call `Lighting.setupFor3DItems()` again.

### P29 — Entity-model space is Blockbench's frame turned half a turn about z

The Java export negates x and runs y down from 24 (**P15** covers the offsets). Negating two axes is a half turn about
z, so **a turn about y or x driven from code goes the opposite way in the model**, while a turn about z keeps its sign,
and faces keep their winding. A bone posed from code with Blockbench's angles swings the wrong way, and only when it
moves.

Negate yaw and pitch, but not roll, when converting an angle from Blockbench's frame into a `ModelPart`'s rotation.

### P30 — The position-texture-color shader drops fragments under a tenth of alpha

`position_tex_color.fsh` multiplies the texture by the vertex color and discards the fragment when the result's alpha
is under 0.1, before it applies `ColorModulator`. **A quad faded out through its vertex alpha vanishes at once below
that line instead of fading the rest of the way**, and a texel at 35% alpha drawn at a vertex alpha under about 0.29 is
gone, though the same fade through `setShaderColor` would still show it.

Fade a textured quad through `setShaderColor`, which applies after the discard, rather than through its vertex alpha.
With premultiplied color, fade all four channels together.

### P31 — Inside `drawManaged`, a blit draws before the fills and text issued ahead of it

`GuiGraphics.innerBlit`, which `blit` and `blitSprite` reach, uploads and draws its quad at once, while fills and text
go to the buffer source. Outside `drawManaged` a fill flushes after each call, so the order holds, but **inside a
managed block every fill and string waits for the block's closing flush, and a blit issued after them draws beneath
them**. `innerBlit` without a color also leaves blending as it finds it.

Issue blits outside the managed block, after it has flushed. Set the blend state for a blit explicitly.

### P32 — `Screen.removed` can't tell a screen closing itself from one being replaced

`Minecraft.setScreen` calls the old screen's `removed()` whenever the new screen differs from it: when the screen
closes itself, as `onClose` does through `popGuiLayer` and `setScreen(null)`, and when another screen replaces it.
During `removed()`, `minecraft.screen` still holds the old screen, so nothing there says which happened. And **setting
the screen that is already open runs its `added()` again with no `removed()` before it**, so state that
`added()` opens is opened twice.

A screen whose close and replacement must differ records its own close in `onClose`, before calling `super.onClose()`,
and `removed()` reads that record. `added()` tolerates running on a screen that is already open.

### P33 — GUI layers stop running while no level is loaded

`GameRenderer` draws the GUI layers only while `minecraft.level` is set. **A layer that frees its resources when it
next draws holds them across a world unload** until a level loads again, and a layer can't be the only place that
lets go of something tied to the world.

Free world-bound resources from a lifecycle event, such as the client's logout, rather than only from a layer.

### P34 — The default in-world screen background darkens GUI layers and can blur them

`Screen.render` calls `renderBackground` before drawing its widgets. The default background applies a blur
post-effect to the main target when the effect is loaded and menu blurriness is enabled, then draws the menu
background texture. GUI layers draw before the screen, so **their content is already in the target and gets
darkened, and can also get blurred**. Setting menu blurriness to zero skips the blur. The menu texture still draws.

When a layer's content must stay sharp, draw the backdrop in the layer before that content and skip the screen's
background pass. Ours is `VillagerBookScreen`, whose render override skips the default pass and whose
`renderBackground` is empty.

### P35 — Blending a sprite onto transparent black can store premultiplied color

With blending enabled, `RenderSystem.defaultBlendFunc` weights source RGB by source alpha and replaces destination
alpha with source alpha. Drawing a straight-alpha sprite onto transparent black therefore stores premultiplied RGB.
**Compositing the resulting texture with straight-alpha blending applies alpha to RGB a second time**, darkening
antialiased edges and any other translucent areas of the sprite.

Composite the cached texture with premultiplied blending (`ONE`, `ONE_MINUS_SRC_ALPHA`). Scale RGB for lighting
while preserving alpha as coverage. For opacity fades, see **P30**. Ours is `BookMeshes`.

### P36 — A GUI layer draws into the depth the layers beneath it left behind

`GameRenderer` clears depth before the HUD renders and again after its layers finish, before it draws the screen.
NeoForge does not clear depth between HUD layers. **A layer that draws in 3D with depth testing inherits depth
written by earlier layers**, so overlapping HUD elements can hide parts of its geometry.

Clear depth at the start of the 3D draw, as `SceneCamera` does. Draw a full-screen backdrop with depth testing off
so it does not write depth, as `VillagerBookLayer` does.

## Build

### P5 — Dagger needs `javax.inject` on the runtime classpath, permanently

`dagger.internal.Provider` extends `javax.inject.Provider`, so the package must resolve at runtime no matter how modern
the rest of the graph is. Migrating to `jakarta.inject` does not remove the requirement and cannot resolve the JPMS
module collision that follows from shipping both. Both packages must resolve, and the `javax.inject` coordinate must
deduplicate to a single canonical artifact.

### P6 — ModDevGradle's `jarJar` fails on manifest-less jars

Some artifacts ship without a `MANIFEST.MF`, which the `jarJar` task NPEs on. The repair is a `buildSrc` artifact
transform that supplies one. Expect to extend it when adding a dependency that gets jarJar'd.

### P7 — Pin the Gradle daemon's JDK

The Gradle version in use does not run on the newest JDKs. The toolchain is pinned deliberately; changing it is a build
migration, not a version bump.
