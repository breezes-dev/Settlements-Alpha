# Villager Book

The villager's book is a 3D GUI surface with pages laid out on a fixed 2D grid. It uses a perspective camera inside
the GUI pass, separate from the world camera. Its backdrop darkens the world and any HUD content already drawn.

In Controls, bind **[DEBUG] Open Villager Book**, which is unbound by default. With no screen open, aim at a
Settlements villager and press that key. The book opens to the first spread of the first chapter without pausing the
game. If the raycast finds no eligible villager in range, the key handler shows a message in the action bar.

## Where to start

- `VillagerBookClientGameEvents` handles the key, opens the local screen, and requests the `VILLAGER_BOOK` session.
- `VillagerBookClientState` coordinates one visible book at a time, including motion, pages, picking, and facts.
  `VillagerBookLayer` draws the book, and `VillagerBookScreen` handles input. [Book code][book-source]
- `BookPageSequence.createForVillager` assembles the spreads. `NodeTreePage` connects the book to the shared canvas,
  node tree, and decoration slots. [Page toolkit][page-source]
- `SceneCamera`, `PageSurface`, and `PlanePicking` provide the reusable 3D-in-GUI camera, texture, and picking
  helpers. [Scene helpers][scene-source]
- `UiSyncModule` and `UiSyncClientModule` bind the channel on each side. The snapshot builder and publisher live in
  `application/ui/book`. The packets, codecs, and client dispatcher live in `infrastructure/network/features/ui/book`.

## Drawing and input

`ClientModEvents` registers `VillagerBookLayer` above the vanilla HUD layers. The layer owns the backdrop and the 3D
draw so the exit animation can continue after the screen releases the mouse. `VillagerBookScreen` handles pointer
input, narration, availability feedback, and session heartbeats. It queues tooltips for vanilla's screen tooltip pass.

```mermaid
flowchart TD
    A["Layer prepares the pose and updates cached page surfaces"] --> B["Layer draws the backdrop, then the 3D book"]
    B --> C["Screen resolves hover using the rendered projection"]
    C --> D["Screen draws availability feedback and queues the tooltip"]
```

- The layer draws the backdrop with depth testing off. `SceneCamera` clears the main target's depth at the start of
  each 3D draw so depth from earlier HUD layers cannot occlude the book (**P36**).
- The screen skips the default background pass because that pass would darken the drawn book and blur it when menu
  blurriness is enabled (**P34**).
- The book follows screen visibility rules. It draws when F1 hides the HUD, and it can draw while its own screen is
  open. See `ClientSurfaceSuppression.isVillagerBookSuppressed` (**P24**).
- If another screen takes over, the layer gives up the view immediately. The client state releases the book's GPU
  resources when it discards the book. It also resets through `ClientSessionResettable` because the GUI layers stop
  drawing without a level (**P33**).
- Keep pose sampling, face assignment, hover, and picking allocation-free. Rebuilding or repainting a page surface
  can allocate. See `VillagerBookClientState.advanceToPresent` and `BookPage.hitTestAt`.

## Motion and picking

`BookMotionSequencer` samples the pose and page positions using monotonic time (**P16**). Ribbons riffle to the first
spread of the selected chapter. Page-turn arrows move one spread within the current chapter. Turns, riffles, and clasp
clicks are accepted at rest. Each turn runs for its set duration, and repeated input never queues another turn.

Escape closes the screen immediately. During opening, the book rewinds from its current pose. During a turn or riffle,
the motion snaps to its destination before the exit animation. A clasp click keeps input until the clasp fastens and
the screen next ticks. Escape during fastening releases input immediately while the clasp animation continues.

`BookFrames` connects the pose to the model and the perspective scene. The book frame matches the flat Blockbench
binding. Textured quads and pick rectangles share surface-local GUI pixels with y down. The baked
`VillagerBookBindingModel` supplies the pivots for `BookBindingGeometry`, so pivot changes have one source when the
model is re-exported from `assets/models/villager_book.bbmodel` (**P15**, **P29**).

`RibbonLayout` and `PaperBlock` use the chapter's paper split to position the ribbons and show layers moving across
the gutter. `BookMeshes` owns the mesh cache, which is reused when the book moves as a whole. Page faces keep their
cached textures when a turn can reuse the same page.

`BookPickTargets` uses the last rendered `SceneCamera` projection and a ray from `PlanePicking`. Until the camera has
drawn a frame, picking returns no hit. Targets are built from the resting geometry, rebuilt when book scale changes,
and cleared when a turn, riffle, or close begins, because resting rectangles would miss moving surfaces. Hover curls
the clasp and extends linen ribbons using the motion clock. The ribbon or clasp animates back when hover ends.

The nearest rectangle wins. A page can hide a ribbon's target, and an arrow takes precedence over the page beneath it.
Page hits are converted to page-local pixels for hover, narration, and vertical scrolling. Left-click acts on arrows,
linen ribbons, and the clasp. The current chapter's ribbon provides hover feedback. Escape is the book's only handled
key, and the screen has no focus navigation. Narration reports the hovered part and names the villager and chapter.
It includes the spread name in chapters with multiple spreads and reads the destination during a turn or riffle.

## Page surfaces

`BookScale.forCanvas` uses the unrounded canvas dimensions to size the book (**P25**). It reduces the scale as needed
to fit the boards and height, allowing the strap to overhang. `BookScale.texelsPerGuiPixel` derives texture density
from the GUI and book scales so small text stays legible. Pages, the cover plate, ribbons, and arrows use that density
through `PageSurface`, which samples through mipmaps. A texture repaints when its assigned content changes, its page
requests a redraw, or a density change rebuilds it.

`PageCanvas.drawInto` flushes pending GUI work before switching targets and restores the main target, its viewport,
and the projection afterward. See **P21** for filtering and mip levels, **P22** for framebuffer state, and **P23** for
projection backup. The cover plate, ribbons, and arrows use premultiplied blending when drawn into the 3D scene,
which keeps translucent edges from darkening twice (**P35**).

## Pages and spreads

`BookPage` defines a fixed 162-by-200 grid in page-local GUI pixels. Its canvas starts cleared. `PageCanvas` uses that
grid for dimensions and computes clipping in the page target's pixels independently of the window (**P20**).
`BabyDayPicturePage` implements `BookPage` directly so its picture can follow the world's time of day.

Most pages use `NodeTreePage`. The same tree drives drawing, hit testing, and scrolling. Hover text and narration
come from the hit, so both refer to the same node. Containers such as `PageStackNode` and `PageLayersNode` place
children. `PageTextLineNode` fits text with `OneLineFitting` and can expose the full text on hover. `PageTextBlockNode`
reserves a fixed number of lines and scrolls overflowing text by rows. The fitting and wrapping logic take a text
width function.

`NodeTreePage.TreeBuilder` declares the fact groups its tree reads. Missing facts still get a full layout, with blank
values or an explicit absence so later values leave surrounding content in place. `NodeTreePage.showFacts` rebuilds
only for changes to the declared groups. Corresponding text blocks with unchanged paragraphs keep their scroll
position to avoid jumping on updates.

`PageInks` and `PageGrounds` define colors in code. The shipped paper backgrounds meet the reading floor in
`PageGrounds`. Resource packs that replace the paper can change text contrast.

`BookPageSequence` requires at least one spread per chapter and chooses the age-specific spreads when the book opens.
A villager aging while the book is open keeps the same spreads. `BookChapter` defines the ribbon order and determines
each chapter's left-paper depth. Depth increases in reading order so a forward riffle moves paper to the left while
both blocks retain a layer. `PageTurnArrow.carriedBy` uses the spread's position and side to determine where turns are
possible. The sequence deals backgrounds through `PageBackgroundDeal` in reading order, with no repeats until the
shuffled pool runs out.

### Decorations

`PageDecorationSlot` defines each slot's size and position in page pixels. Art must match the slot's dimensions for
one sprite pixel per page pixel. Keep decorations clear of text and the reserved arrow row on pages that carry an
arrow. `PageColumn.BOTTOM_ABOVE_TURN_ROW` marks the layout boundary for those pages.

`PageDecorationSlotNode` reserves the space even when no art matches, drawing a dashed outline in that case. It has no
hit target or narration. `BookDecorationTable` selects sprites by decoration set and slot, and multiple sets can use
the same art. It also owns the baby picture's time-of-day selection.

## Facts and availability

`VillagerBookFacts` holds independent groups because their sources and update rates differ. A book packet carries a
whole group. Synced facts are read each screen tick from the client copy of the villager when it is present, with an
allocation-free comparison until the values change. The client also has the name used at open, the world's day time,
registry contents, and icons. Keeping those inputs client-side keeps the book codecs independent of registry access.

```mermaid
flowchart LR
    A["Server villager and viewer"] --> B["VillagerCharacterSnapshotBuilder"]
    B --> C["VillagerCharacterSnapshotPublisher"]
    C --> D["Book packets and client dispatcher"]
    D --> F["VillagerBookClientState stores latest groups"]
    E["Client villager and synced facts"] --> F
    F -->|" When available "| G["BookPageSequence updates fact-reading pages"]
```

The key handler opens the screen before it sends the request. The server sends the session open before the initial
snapshots so the client can match their session ID. `VillagerBookSessionAttacher` attaches the response to an open
book for that villager or requests closure of the unmatched session. `VillagerBookSnapshotClientDispatcher` requires
the session ID to match both the active UI session and the open book before applying a snapshot.

The publisher checks live facts and nature on separate intervals after sending both on open. It resends a group only
when the value changes. Heartbeat acknowledgments keep an attached session live even when its values stay the same.
Closing the screen requests closure of its attached session. The book's channel validator always accepts, and the
shared session registry still closes sessions whose villager is gone. See `UiSyncModule` for the channel policy.

`VillagerBookScreen` sets availability each tick. It uses the server's reason for a refusal or ended session. A
pending open can time out, and an attached session can become stale when heartbeat acknowledgments stop.

- **Loading** shows page structure without fact values until the first live facts arrive.
- **Available** shows the most recent groups. `BookPageSequence` forwards updates to the pages registered to read them.
- **Unavailable** retains the last displayed values. A draw-time shader desaturates the cached page textures, and the
  screen narrates the reason and draws it near the lower edge of the book.

## Common changes

- **Add a chapter.** Add its name key and ribbon glyph to `BookChapter`, localize the name under
  `assets/settlements/lang/`, and give it spreads in `BookPageSequence.createForVillager`. Check the ribbons still
  fit the board in game. `BookChapterTest` checks the depth invariant.
- **Add a spread or page.** Assemble it in reading order so the background deal follows the sequence. If either page
  gains an arrow, keep its content above the turn row. Register pages that read facts in the sequence's list of
  fact-reading pages and declare the groups each builder reads. For a new interactive node, prepare its `PageHit`
  during layout so per-frame hit testing can reuse it.
- **Add decoration art.** Put the exact-size sprite under
  `assets/settlements/textures/gui/sprites/book/deco/<slot folder>/<subject>.png` and wire it in `BookDecorationTable`.
  For a new slot, define it in `PageDecorationSlot` and place its node in the page layout. `PageDecorationSlotTest`
  checks authored sprite dimensions and folder names.
- **Add a fact.** Choose a group by source and update rate. For a client-synced fact, update
  `VillagerSyncedFacts.readFrom` and `matches`. For a server snapshot, update its record, builder, codec, and
  round-trip test. Bump `PacketRegistry.NETWORK_VERSION` when the wire format changes (**P18**). Update the pages
  that display the fact.
- **Tune motion, scale, geometry, or snapshot checks.** Start with `BookMotionSequencer`, `BookScale`,
  `BookBindingGeometry`, or `VillagerCharacterSnapshotPublisher`. The clasp's hover curl must still let the hook
  clear the back board.

Unit tests live under `src/test/java` in the packages of the code they cover. They exercise logic and codecs without
a running Minecraft client. Check drawing and layout changes in game.

[book-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/book/
[page-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/pages/
[scene-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/scene/
