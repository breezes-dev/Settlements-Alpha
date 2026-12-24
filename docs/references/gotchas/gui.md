# Gotchas: GUI, HUD, and Text

Screens, GUI layers, and what `GuiGraphics` and the font renderer do with what they are given.
The [index](README.md) has the one-line version of each.

---

## P12 — The font renderer reads a near-zero alpha as no alpha at all

Text drawing treats a packed color whose alpha byte is below 4 as a color that never specified an alpha channel, and
substitutes fully opaque. **Text faded toward invisible therefore does not disappear — it flashes back to full
brightness** on whichever frame lands in that range. Whether any frame of a given fade lands there depends on where the
frame times happen to fall, so the flash is intermittent, and it presents as a blink at the end of an animation rather
than as anything to do with color.

Clamp the alpha *byte* up to the floor, never down through it, and let a separate visibility decision — not the color —
be what stops the draw. Four out of 255 is under two percent opacity, so the clamp costs nothing visible.

Clamping the *fraction* being scaled instead is the wrong repair for the same symptom: it brightens a translucent base
color across its entire fade rather than only at the tail, which is a defect that never announces itself.

## P13 — A private-use codepoint is stored correctly and shows up nowhere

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

## P20 — `GuiGraphics` clips in the window's pixels

`GuiGraphics.enableScissor` converts its rectangle to scissor pixels with the window's height and GUI scale, and it
ignores the pose. **Drawing into any other render target, a scissor set through it cuts the wrong rows and columns**,
and under a translated or scaled pose it clips where the untransformed rectangle would sit. Its `guiWidth` and
`guiHeight` read the window too. `containsPointInScissor` tests the outermost clip on its stack rather than the
innermost, so a point outside a nested clip still reports as inside.

Graphics aimed at another target need their own scissor, computed in that target's pixels, and their own width and
height. Ours is `PageCanvas`.

## P24 — Mod GUI layers draw while F1 hides the GUI

Vanilla's HUD layers draw only while `options.hideGui` is false, a condition NeoForge attaches to every vanilla layer
except the sleep overlay, which vanilla registers ungated. A layer registered through `RegisterGuiLayersEvent` gets no
such condition, so **it draws while F1 hides the GUI unless it checks `hideGui` itself**. Each mod layer decides: one
that belongs to the HUD must hide with it, and one that stands in for a screen must not, since vanilla draws its screens
whatever F1 says. Ours is `ClientSurfaceSuppression`.

## P25 — The GUI's center is not half its scaled size

The GUI projection spans the window's width and height divided by the unrounded GUI scale, while
`Window.getGuiScaledWidth` and `getGuiScaledHeight` round up. **Wherever the window's size is not a multiple of the GUI
scale, half the scaled size lies up to half a GUI pixel right of and below the true center**, so anything centered on
it, or picked against it, misses by that much at some window sizes only.

Center on `getWidth() / getGuiScale()` and its height counterpart. Pick from the raw cursor, `mouseHandler.xpos()` and
`ypos()`, rather than a screen's mouse coordinates, which are scaled by the rounded size and reach `render` as whole GUI
pixels.

## P31 — Inside `drawManaged`, a blit draws before the fills and text issued ahead of it

`GuiGraphics.innerBlit`, which `blit` and `blitSprite` reach, uploads and draws its quad at once, while fills and text
go to the buffer source. Outside `drawManaged` a fill flushes after each call, so the order holds, but **inside a
managed block every fill and string waits for the block's closing flush, and a blit issued after them draws beneath
them**. `innerBlit` without a color also leaves blending as it finds it.

Issue blits outside the managed block, after it has flushed. Set the blend state for a blit explicitly.

## P32 — `Screen.removed` can't tell a screen closing itself from one being replaced

`Minecraft.setScreen` calls the old screen's `removed()` whenever the new screen differs from it: when the screen
closes itself, as `onClose` does through `popGuiLayer` and `setScreen(null)`, and when another screen replaces it.
During `removed()`, `minecraft.screen` still holds the old screen, so nothing there says which happened. And **setting
the screen that is already open runs its `added()` again with no `removed()` before it**, so state that
`added()` opens is opened twice.

A screen whose close and replacement must differ records its own close in `onClose`, before calling `super.onClose()`,
and `removed()` reads that record. `added()` tolerates running on a screen that is already open.

## P33 — GUI layers stop running while no level is loaded

`GameRenderer` draws the GUI layers only while `minecraft.level` is set. **A layer that frees its resources when it
next draws holds them across a world unload** until a level loads again, and a layer can't be the only place that
lets go of something tied to the world.

Free world-bound resources from a lifecycle event, such as the client's logout, rather than only from a layer.

## P34 — The default in-world screen background darkens GUI layers and can blur them

`Screen.render` calls `renderBackground` before drawing its widgets. The default background applies a blur
post-effect to the main target when the effect is loaded and menu blurriness is enabled, then draws the menu
background texture. GUI layers draw before the screen, so **their content is already in the target and gets
darkened, and can also get blurred**. Setting menu blurriness to zero skips the blur. The menu texture still draws.

When a layer's content must stay sharp, draw the backdrop in the layer before that content and skip the screen's
background pass. Ours is `VillagerBookScreen`, whose render override skips the default pass and whose
`renderBackground` is empty.

## P36 — A GUI layer draws into the depth the layers beneath it left behind

`GameRenderer` clears depth before the HUD renders and again after its layers finish, before it draws the screen.
NeoForge does not clear depth between HUD layers. **A layer that draws in 3D with depth testing inherits depth
written by earlier layers**, so overlapping HUD elements can hide parts of its geometry.

Clear depth at the start of the 3D draw, as `SceneCamera` does. Draw a full-screen backdrop with depth testing off
so it does not write depth, as `VillagerBookLayer` does.
