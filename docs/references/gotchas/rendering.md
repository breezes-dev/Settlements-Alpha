# Gotchas: Rendering

Entity rendering, render targets, and the global render state that a draw leaves changed.
The [index](README.md) has the one-line version of each.

---

## P8 — A supplementary entity render re-enters every render callback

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

## P21 — Every `RenderTarget` allocation resets its texture to nearest, with no mip levels

`RenderTarget.createBuffers`, which the constructor and every `resize` run, sets the color texture's minification and
magnification filters to nearest and allocates only mip level 0. A filter set before a resize is silently lost. A
mipmapped minification filter set after it, with no mip chain behind it, leaves the texture incomplete, and **an
incomplete texture samples as black**. `setFilterMode` cannot set a mipmapped filter either: it applies one filter to
both minification and magnification.

Set the filters again after every allocation, through `GlStateManager` so vanilla's binding cache stays true, and
regenerate the mip chain after every draw into the target. Ours is `PageSurface`.

## P22 — Allocating, clearing, or freeing a `RenderTarget` leaves the default framebuffer bound

`resize`, `clear`, and `destroyBuffers` each end with framebuffer 0 bound, and `resize` and `clear` leave the viewport
at the target's size. `resize` also turns depth testing on. **Partway through the GUI pass, everything drawn afterward
then lands outside the main target or in the wrong part of it**, which presents as GUI elements vanishing, or drawing
in a corner, on the frame that rebuilt a target and only then. A `PostChain` allocates its targets the same way when it
is built or resized.

After any of them, rebind the main target with its viewport, `getMainRenderTarget().bindWrite(true)`, and set the depth
test as the following drawing needs it.

## P23 — `RenderSystem`'s projection backup has one slot

`backupProjectionMatrix` and `restoreProjectionMatrix` share a single saved matrix. **A nested backup, such as a helper
that backs up inside a caller that already has, overwrites the outer one**, and the outer restore then reinstates the
inner caller's projection.

Save the reference `getProjectionMatrix` returns, with `getVertexSorting`, and set both back afterward.
`setProjectionMatrix` stores a copy rather than mutating the matrix it replaces, so the saved reference stays intact.

## P26 — `VertexBuffer.upload` writes into whichever vertex array is bound

`upload` sets up the vertex format's attributes and binds its index buffer without binding the buffer's own vertex
array first. Both are vertex-array state, so **an upload with another vertex array bound rewires that one to this
buffer's data**. The upload itself succeeds, and the damage shows only where that other array is drawn next, as a
vanilla mesh drawing garbage or nothing.

Call `bind()` before `upload` and `VertexBuffer.unbind()` after it, as vanilla's own uploads do.

## P27 — A `RenderType`'s clear turns depth testing off

The depth-test shard's clear disables depth testing and resets the depth function to less-or-equal, for every type
that tested depth at all. Inside a buffer source the next batch sets its own state, but **a draw made by hand after
`clearRenderState` runs untested**, and geometry meant to sit behind earlier parts shows through them.

Set the depth test explicitly before each draw that follows a render type's clear.

## P28 — Entity lights can be set but not read back

`RenderSystem.setShaderLights` keeps the two direction vectors it is given by reference and has no getter, so **a draw
that sets its own lights cannot save and restore whatever was set before**, and everything drawn later is lit by them.
In the GUI pass, `GameRenderer` sets `Lighting.setupFor3DItems()` before the layers and the screen, and `GuiGraphics`
returns to it after each flat item.

After drawing with lights of your own in the GUI pass, call `Lighting.setupFor3DItems()` again.

## P30 — The position-texture-color shader drops fragments under a tenth of alpha

`position_tex_color.fsh` multiplies the texture by the vertex color and discards the fragment when the result's alpha
is under 0.1, before it applies `ColorModulator`. **A quad faded out through its vertex alpha vanishes at once below
that line instead of fading the rest of the way**, and a texel at 35% alpha drawn at a vertex alpha under about 0.29 is
gone, though the same fade through `setShaderColor` would still show it.

Fade a textured quad through `setShaderColor`, which applies after the discard, rather than through its vertex alpha.
With premultiplied color, fade all four channels together.

## P35 — Blending a sprite onto transparent black can store premultiplied color

With blending enabled, `RenderSystem.defaultBlendFunc` weights source RGB by source alpha and replaces destination
alpha with source alpha. Drawing a straight-alpha sprite onto transparent black therefore stores premultiplied RGB.
**Compositing the resulting texture with straight-alpha blending applies alpha to RGB a second time**, darkening
antialiased edges and any other translucent areas of the sprite.

Composite the cached texture with premultiplied blending (`ONE`, `ONE_MINUS_SRC_ALPHA`). Scale RGB for lighting
while preserving alpha as coverage. For opacity fades, see **P30**. Ours is `BookMeshes`.

## P43 — An entity type with no renderer crashes the client

`EntityRenderDispatcher.getRenderer` answers null for an entity type that no renderer was registered for, and its
callers use the answer unchecked. **The client crashes on the first frame that includes such an entity**, while a
dedicated server runs without complaint. An entity type that reuses a vanilla entity class is still a new type, so
vanilla's renderer does not cover it.

Register a renderer in `EntityRenderersEvent.RegisterRenderers` in the same change that adds the type, with
`NoopRenderer` for one that draws nothing. A living entity's type also needs its attributes registered.
