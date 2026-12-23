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
- The page tree builders live under `presentation/ui/book`: Persona's and Talents' in `character`, Day's in `day`,
  Goods' in `goods`, and Pets' in `pets`. [Book code][book-source]
- `UiSyncModule` and `UiSyncClientModule` bind the channel on each side, and `UiSyncModule` holds the ordered list of
  the book's snapshot publishers. The builders and publishers live in `application/ui/book`, with the Day, Goods, and
  Pets ones in `day`, `goods`, and `pets` below it. The packets, codecs, and client dispatcher live in
  `infrastructure/network/features/ui/book`.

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
- Keep pose sampling, face assignment, hover resolution, and picking allocation-free. Rebuilding or repainting a page
  surface can allocate. See `VillagerBookClientState.advanceToPresent` and `BookPage.hitTestAt`. Page nodes build
  their text and hits at layout, and `NodeTreePage` names the page work that still allocates.

## Motion and picking

`BookMotionSequencer` samples the pose and page positions using monotonic time (**P16**). Ribbons riffle to the first
spread of the selected chapter. Page-turn arrows move one spread within the current chapter. Turns, riffles, and clasp
clicks are accepted at rest. Each turn runs for its set duration, and repeated input never queues another turn.

Escape closes the screen immediately. During opening, the book rewinds from its current pose. During a turn or riffle,
the motion snaps to its destination before the exit animation. A clasp click keeps input until the clasp fastens and
the screen next ticks. A click on a page that closes the book plays the same exit but keeps input until the book is
gone, so the second press of a double-click can't hit the villager behind it. Escape during either close releases input
immediately while the animation continues. The screen closes itself at the first tick the book no longer holds input.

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
Page hits are converted to page-local pixels for hover, narration, clicks, and vertical scrolling. Left-click acts on
arrows, linen ribbons, the clasp, and any page hit that carries a click. The current chapter's ribbon provides hover
feedback. Escape is the book's only handled key, and the screen has no focus navigation. Narration reports the hovered
part and names the villager and chapter. It includes the spread name in chapters with multiple spreads and reads the
destination during a turn or riffle.

A `PageHit` gives the hover box as text, as an item, or as both. With an item, the box is the item's own tooltip, as in
an inventory, with the text after its lines. A hit can also carry advanced hover text, which ends the box in dark gray
only while the game's advanced tooltips are on, as vanilla ends an item's tooltip with its id. The screen reads the
setting each frame, so toggling it needs no rebuild, and the text never makes a box where the hit shows none.

A hit can carry a `PageClick`, which does its work and answers either that it was refused or that the book should close.
The book plays the interaction-fail sound for a refusal and stays at rest with its hover, so the hit's hover text should
already say why. Neither the page toolkit nor `VillagerBookClientState` knows what a click does. A click on a hit
without one does nothing. Clicks work on a grayed book too, whose hits are as they were when its data became
unavailable, so a click that depends on the world checks it again.

## Page surfaces

`BookScale.forCanvas` uses the unrounded canvas dimensions to size the book (**P25**). It reduces the scale as needed
to fit the boards and height, allowing the strap to overhang. `BookScale.texelsPerGuiPixel` derives texture density
from the GUI and book scales so small text stays legible. Pages, the cover plate, ribbons, and arrows use that density
through `PageSurface`, which samples through mipmaps. A texture repaints when its assigned content changes, its page
requests a redraw, or a density change rebuilds it. A page requests one when its content or scroll changed, or when
something it shows changes with time, as the baby's picture follows the time of day and a group cell follows the cycle.

`PageCanvas.drawInto` flushes pending GUI work before switching targets and restores the main target, its viewport,
and the projection afterward. See **P21** for filtering and mip levels, **P22** for framebuffer state, and **P23** for
projection backup. The cover plate, ribbons, and arrows use premultiplied blending when drawn into the 3D scene,
which keeps translucent edges from darkening twice (**P35**).

Vanilla's item render types mostly do not blend, so a ghosted item is not drawn translucent. `PageCanvas` draws the
page's ground and remembers it, and `fadeTowardGround` lays that ground back over a page rectangle at a given opacity:
an item drawn in full ends at the remaining opacity whatever renderer drew it, and the paper around it is unchanged.
The item grid draws its ghosted items and group marks first, fades once over its rectangle, then draws its lit cells,
marks, and counts. The fade reaches 1 px above and left of the grid so a ghosted mark's halo fades with the mark.
`renderItemBarAndDecorators` draws an item's decorations without vanilla's count or the local player's cooldown.

## Pages and spreads

`BookPage` defines a fixed 162-by-200 grid in page-local GUI pixels. Its canvas starts cleared. `PageCanvas` uses that
grid for dimensions and computes clipping in the page target's pixels independently of the window (**P20**).
`BabyDayPicturePage` implements `BookPage` directly so its picture can follow the world's time of day.

Most pages use `NodeTreePage`. The same tree drives drawing, hit testing, and scrolling. Hover text and narration
come from the hit, so both refer to the same node. Containers such as `PageStackNode` and `PageLayersNode` place
children. `PageTextLineNode` fits text with `OneLineFitting` and can expose the full text on hover. `PageTextBlockNode`
reserves a fixed number of lines and scrolls overflowing text by rows. `PageClampedTextNode` never scrolls: text beyond
its declared lines ends its last line with an ellipsis, and the full text shows on hover only then. The fitting and
wrapping logic take a text width function.

`PageRowListNode` scrolls keyed rows of varying height by whole rows in a fixed viewport. A row's height never depends
on where it is laid out, and its content stays left of `PageColumn.ROW_CONTENT_RIGHT`, clear of the thumb. The row
forms are `PageTableRowNode`, an item icon beside a first line with an optional time and status mark, over an optional
second text; `PageCenteredRuleNode`, a glyph and label between two faint rules; and `PageNoteRowNode`, one line of
secondary text. `PageIconStripNode` is a label followed by item icons. `PageStatusMark` and `PageRuleGlyph` name the
sprites under `book/day/` and set their size.

`PageWellRowNode` is a framed square well beside a label with an optional right-justified value, over an optional detail
line. Its well holds any node and can wash it out with the well's own color. A line may name a `PageLineIcon` sprite to
stand before it. The sprites live under `book/pets/`. A row can carry a click and a hint about it, and its hover text
gives what it cut and then that hint.

`PageIconRowNode` is an 18 px row of an item icon, a label, and a value in its own ink. Its icon and value may be
missing while unknown, the label keeps priority over the value when the row is cut, and a hit anywhere in it narrates
the full text. `PageItemGridNode` is a grid of item cells in 7 columns at a 21 px pitch that declares its rows, so its
height holds whether it fills them or not. It scrolls by whole rows with the row list's thumb, and a rebuilt grid
keeps the first shown row of the grid it continues, matched by equal scroll identity and clamped to its new range. A
`PageItemCell` is a value the grid draws, not a node: its items, each paired with the prebuilt hit the cell answers
while that item shows, whether it is a group, an optional printed count, and whether it is ghosted. A printed count may
be 1, and a ghosted cell has none. A cell's hit area is its whole pitch wide, so a count printed past the item is part
of it. A count larger than the largest printed one prints as that largest number. A grid with no cells shows its
optional empty line in their place.

A group cell stands for several items, such as a tag, and carries a `#` mark at its top-left corner, drawn as the count
is, over a paper halo that reaches 1 px outside the cell. A group of one item keeps the mark and never cycles. A cell
with several items shows one at a time: the cycle step picks the item, `Math.floorMod` of the step by the item count,
so every step maps into range. The grid answers hits for the item it last drew, so a group's hover box follows the
icon. A group's builder gives all its hits one narration: the narrator speaks again only when its text changes, so it
names the group once while the icon cycles.

A page finds its `PageCyclingNode`s in its tree as it finds its scrolling nodes. `PageItemGridNode` is one: it answers
whether a cell in its shown rows cycles, so a cycling cell scrolled out of view asks for nothing, and it takes the step
its next draw shows. `NodeTreePage` owns the cycle's clock, the client's monotonic
clock divided into steps, which every page shares. It hands the current step to its cycling nodes when it draws.
`needsRedraw` reads the clock only while a node shows cycling content, and then reports a redraw when the step differs
from the one drawn. `PageFace` asks only the pages on visible faces, so a page out of sight redraws nothing, and a
rebuilt tree takes the current step at its next draw.

`NodeTreePage.TreeBuilder` declares the fact groups its tree reads. Missing facts still get a full layout, with blank
values or an explicit absence so later values leave surrounding content in place. `NodeTreePage.showFacts` only
records the latest facts and marks the page stale, and only for changes to the declared groups. A stale page rebuilds
once, at its next draw, hit test, or scroll, so facts arriving together cost one rebuild and a page out of sight
rebuilds only once it is shown. Each scrolling node keeps its place from the node it continues in the
previous tree, to avoid jumping on updates: a text block continues one with equal paragraphs, and a row list one with
an equal scroll identity. Nodes match wherever they sit in their trees, never by position.

A builder that resolves item tags on the client declares `NodeTreePage.TreeBuilder.dependsOnItemTags`, because a tag's
members can change without any fact changing. `VillagerBookTagReloadClientEvents` listens for `TagsUpdatedEvent` and
acts only on the cause `CLIENT_PACKET_RECEIVED`, since an integrated server also posts the data-load cause. It calls
`VillagerBookClientState.markItemTagsReloaded`, which marks those pages stale, and a mark outlasts an update with
equal facts. While the book is unavailable, the state holds the mark and applies it once the book is available.

A page finds the nodes with a capability by walking its tree once: `PageNode.collectSubtreeInto` visits a node before
its children, which follow in drawing order, and `collectNodesOfType` filters that walk by type. Only a container
overrides the walk, so a new capability changes no container.

`PageInks` and `PageGrounds` define colors in code. The shipped paper backgrounds meet the reading floor in
`PageGrounds`. Resource packs that replace the paper can change text contrast.

`BookPageSequence` requires at least one spread per chapter and chooses the age-specific spreads when the book opens.
A villager aging while the book is open keeps the same spreads. `BookChapter` defines the ribbon order and determines
each chapter's left-paper depth. Depth increases in reading order so a forward riffle moves paper to the left while
both blocks retain a layer. `PageTurnArrow.carriedBy` uses the spread's position and side to determine where turns are
possible. The sequence deals backgrounds through `PageBackgroundDeal` in reading order, with no repeats until the
shuffled pool runs out.

Each spread has a `BookSpreadAvailability` rule that gives, from the facts shown, the reason it cannot be opened, or
null while it can. Until facts are shown, the rules see `VillagerBookFacts.NONE`, and a book whose data is unavailable
keeps the availability of the facts it last showed. A chapter's first spread always uses
`BookSpreadAvailability.ALWAYS`, because ribbons riffle to it and a turn back from an unavailable spread lands on it;
the sequence refuses any other rule there.

A change in availability takes effect only while the book is at rest. One that arrives during a turn, riffle, open, or
close waits, so the art, pick targets, hover, and narration agree on every drawn frame. A book at rest on a spread that
has become unavailable turns back to the chapter's first spread with the page-turn sound, and the screen narrates the
spread it turns to.

An arrow whose destination spread is unavailable shows its disabled sprite, on resting and turning pages alike, and
never highlights. Its hover box shows the reason alone, and its narration is the destination's name followed by the
reason. Clicking it plays the interaction-fail sound and starts no turn; the hover stays. The adult Day chapter's
Tomorrow spread is available only while the facts hold a plan for the next day.

### The Goods spread

The Goods chapter is one spread, always available, and both pages read their own fact group. Both lay out at their full
height while their facts are missing, so the sections stay in place when the facts arrive.

`BelongingsPageTreeBuilder` builds the left page: a ruled heading, the purse row, and a pack grid with one cell per kind
of item. A cell's hover box is the stack's own tooltip. When the count exceeds the largest printed one, the box adds the
exact count. A kind sent without its details shows the plain item, and its box adds "Too detailed to show here". Past
the packet's bound on kinds, a line under the grid reads "+N more kinds" and stays in view at every scroll position.
Once the facts arrive, the grid's empty line shows only when the pack holds nothing and no kind was left out.

`SellsAndNeedsPageTreeBuilder` builds the right page: a Sells grid over a Needs grid, each showing its empty line once
the facts arrive and it has no cells. An offer cell prints the count the villager can sell now, or is ghosted without a
count when it has none to spare. A need cell is always lit and prints its shortfall when one is known. A cell's hover
box is the shown item's own tooltip followed by the offer's or need's status, if any. The client resolves every match.
An item resolves by its registry id, and a tag resolves by the client's copy of the tag, as a group cell that cycles
through the tag's items in order. A tag cell's hover box names the group before the status: the tag's translated name,
or `#` and its id without one. While advanced tooltips are on, the box ends with the `#`-prefixed id. A match with no
items gets no cell, and so does a need with several choices, because its cell would read as requiring every choice.

### The Pets spread

The Pets chapter is one spread, always available, and both pages read the pets fact group. The left page also reads
which of those pets can be found. `PetsPageTreeBuilder` builds the left page: a ruled heading over a row list with a row
per pet, in the order the pets were bonded, keyed by pet id so the list keeps its place as facts change. A row's well
holds the pet's portrait. Its label is the pet's custom name in the player's language, or its kind in secondary ink, its
value is the pet's health, and its detail is where the pet is. A pet with no position reads as far off, and a pet with
no known state shows a silhouette of its kind and no health. A last line counts the pets the snapshot left out.

A portrait draws a stand-in, never the pet: the client doesn't have a pet past its tracking range, and a live one would
bring its walk, hurt flash, and name tag onto the page. `PetPortrait` makes the stand-in, a client-only entity that is
in no level, and gives it the display tag the snapshot carries. Its health is set at each draw, so the Tuffie's cracks
and a wolf's tail follow the pet's health with the same stand-in. `PetPortraits` keeps the stand-ins across page
rebuilds, makes one when its row is first drawn, and replaces it only when the pet's kind or display tag changes. A
stand-in holds the client's level, so the book lets go of them all when it is forgotten, and a level unloading on the
client forgets the book.

**A pet never takes the page down with it.** A kind with no `PetPortraitFraming`, and a stand-in that throws while it is
made or drawn, show the item the kind goes by instead. The failure is logged once and not tried again while the pet
stays in the list. To give a new kind a portrait, implement `VillagerPet`'s display tag methods and add its framing.
Draw entities on a page only through `PageCanvas.renderEntity`, which puts back the rendering state that vanilla's
inventory drawing leaves changed after a throw.

Clicking a row finds the pet: the book closes, the pet is outlined for a short time, the action bar says it is glowing,
and its petting sound plays from its direction. A pet can be found while it is alive in the client's level. Such a row's
hover box says what a click does. Every other row gives the same reason whatever dimension the pet is in, and refuses
the click without looking, so a click never does what the row says it can't. `VillagerPetFinder` looks the pet up,
starts the outline, shows the message, and plays the sound. An invisible pet is outlined too, because the player asked
for it. A distant pet's sound plays close to the player, still in the pet's direction, so it is heard at any distance
and a subtitle points the right way. Nothing is sent to the server. The outline belongs to `FoundPetHighlightProvider`,
not to the book, so it outlives the book and continues when the villager dies. See [Player Surfaces](player_surfaces.md)
for how outlines share the screen.

`RoomForMorePageTreeBuilder` builds the right page: a row for each kind the villager's trade takes in, with the icon of
the behavior that gets it that kind, how many it keeps against today's limit, and what a later level adds. The icon is
washed out while the limit is zero.

A baby's book, and an adult's once the facts show no pets and no room for any, holds a picture slot facing a centered
note instead. Like the Day chapter, the spread takes the villager's age from when the book opened. While the facts are
missing, an adult's pages hold their headings alone.

Health and counts can be arbitrarily large, so `PetNumberText` shortens them to fit their lines. Coordinates are written
as on the Persona page. They are cut like any other text when they are too wide, and the hover box gives them in full.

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
allocation-free comparison until the values change. Which of the listed pets can be found is read the same way, from the
client's level, because only the client knows which entities it has. The client also has the name used at open, the
world's day time, registry contents, and icons. Keeping those inputs client-side keeps most book codecs independent of
registry access.

```mermaid
flowchart LR
    A["Server villager and viewer"] --> B["Snapshot builders"]
    B --> C["The channel's snapshot publishers, in list order"]
    C --> D["Book packets and client dispatcher"]
    D --> F["VillagerBookClientState stores latest groups"]
    E["Client villager and level"] --> F
    F -->|" When available "| G["BookPageSequence updates fact-reading pages"]
```

The key handler opens the screen before it sends the request. Each request carries an ID that the server's
acknowledgment or refusal echoes, and `UiClientState` applies a reply only when it names the one open still pending, so
a late reply never reaches a newer book. The server acknowledges the session before the initial snapshots so the client
can match their session ID. `VillagerBookSessionAttacher` attaches the acknowledged session to the open book.
`VillagerBookSnapshotClientDispatcher` requires the session ID to match both the active UI session and the open book
before applying a snapshot.

`UiSessionRegistry.tickSessions` runs each server tick. It ends invalid sessions and ticks each remaining session's
publishers in the order of the channel's list in `UiSyncModule`, and opening a session sends their opening snapshots in
that order. Each publisher checks its own inputs on its own schedule. Character checks live facts and nature on
separate intervals and resends a group only when its value changes. Heartbeat acknowledgments keep an attached session
live even when its values stay the same. Closing the screen requests closure of its attached session. The book's
channel validator always accepts, and `UiSessionRegistry` still ends a session whose villager is gone. The villager can
be at any distance from the player. See `UiSyncModule` for the channel policy.

`VillagerBookScreen` sets availability each tick. It uses the server's reason for a refusal or ended session. A
pending open can time out, and an attached session can become stale when heartbeat acknowledgments stop.

- **Loading** shows page structure without fact values until the first live facts arrive.
- **Available** shows the most recent groups. `BookPageSequence` forwards updates to the pages registered to read them.
- **Unavailable** retains the last displayed values. A draw-time shader desaturates the cached page textures, and the
  screen narrates the reason and draws it near the lower edge of the book.

### Goods facts

The `BELONGINGS` and `SUPPLY_DEMAND` groups each have their own packet and codec, and `VillagerGoodsSnapshotBuilder`
builds both snapshots. `VillagerGoodsLimits` bounds the lists they carry, and the decoders check the list lengths. A
pack kind carries a stack with its components, so its codec reads and writes a `RegistryFriendlyByteBuf` and
`PacketRegistry.registerClient` accepts a codec over that type. `BackpackEntryListCodec` caps the encoded size of each
kind's stack. A stack over the cap, or one that fails to encode, travels as its plain item with a details-omitted flag,
so the pack never loses a kind for its size. The supply and demand codec needs no registry and writes matches through
`ItemMatchCodec`.

After the opening snapshots, `VillagerGoodsSnapshotPublisher` checks a few counters per open session and builds a
snapshot only when one moved, so an unchanged villager costs no build. Belongings checks the purse and the backpack
version. Supply and demand checks the profession and the backpack version. A build that equals the last one sent sends
nothing. A server reload of data (`TagsUpdatedEvent` with the cause `SERVER_DATA_LOAD`, handled in
`UiSyncServerEvents`) marks supply and demand for a build at the next check of each session still publishing Goods,
because a reload can change offers, demands, and tag members while every checked input stays equal. An exception while
building or sending stops the session's Goods packets until it closes.

The numbers come from the economy's own rules, so the book agrees with what the villager does.
`OfferEntry.sellableCount` gives how many of one concrete item a sale can take: whole bundles above the offer's keep.
`PartnerScanner` reads the same rule to decide whether a villager can sell. For a tag offer the snapshot sums the rule
over each concrete item of the tag that the pack holds. Needs are the trade catalog's demands, including shared stock,
that the backpack falls short of, as `DemandEvaluator.resolveCatalogShortfalls` finds them. Requirements that behaviors
declare are not among them.

The backpack's version is `StackLedger`'s own counter, which only a change to the backpack moves.
`VillagerInventory.getBackpackVersion` exposes it, so a villager swapping its held tool leaves the Goods checks alone.

### Pets facts

The `PETS` group has its own packet and codec. `VillagerPetsSnapshotBuilder` reads the villager's recorded pets and, for
each, its current state, whether it is loaded or not. It sends a position only for a pet in the villager's dimension,
since coordinates from another one would read as a place in this one. A state also carries the pet's display tag, which
the codec bounds in size and never interprets. The state of a pet that isn't loaded is the one saved as it left its
level, with the display tag it will have when it loads again. `VillagerPetCountLimitLookup` gives how many of each kind
it keeps and may keep, from the pet-giving behaviors of the villager's profession. `VillagerPetsLimits` bounds the
lists, and the snapshot counts the pets past the bound. `VillagerPetsSnapshotPublisher` checks on an interval, sends
only a snapshot that differs from the last one sent, and stops the session's Pets packets until it closes if building or
sending throws.

A pet's name is sent with its translation key, here and in the Day facts that name whom an action was for, and the
client translates it. A dedicated server has only the English text, so translating a name there would show every player
the English one.

## Common changes

- **Add a chapter.** Add its name key and ribbon glyph to `BookChapter`, localize the name under
  `assets/settlements/lang/`, and give it spreads in `BookPageSequence.createForVillager`. Check the ribbons still
  fit the board in game. `BookChapterTest` checks the depth invariant.
- **Add a spread or page.** Assemble it in reading order so the background deal follows the sequence. If either page
  gains an arrow, keep its content above the turn row. Register pages that read facts in the sequence's list of
  fact-reading pages and declare the groups each builder reads, plus `dependsOnItemTags` when it resolves tags. For a
  new interactive node, prepare its `PageHit` during layout so per-frame hit testing can reuse it. Give the hit a
  `PageClick` to take clicks.
- **Add decoration art.** Put the exact-size sprite under
  `assets/settlements/textures/gui/sprites/book/deco/<slot folder>/<subject>.png` and wire it in `BookDecorationTable`.
  For a new slot, define it in `PageDecorationSlot` and place its node in the page layout. `PageDecorationSlotTest`
  checks authored sprite dimensions and folder names.
- **Add a fact.** Choose a group by source and update rate. For a client-synced fact, update
  `VillagerSyncedFacts.readFrom` and `matches`. For a server snapshot, update its record, builder, codec, and
  round-trip test. Bump `PacketRegistry.NETWORK_VERSION` when the wire format changes (**P18**). Update the pages
  that display the fact.
- **Tune motion, scale, geometry, or snapshot checks.** Start with `BookMotionSequencer`, `BookScale`,
  `BookBindingGeometry`, `VillagerCharacterSnapshotPublisher`, or `VillagerGoodsSnapshotPublisher`. The clasp's hover
  curl must still let the hook clear the back board.
- **Add an item tag to a trade catalog or shared stock.** Give the tag a `tag.item.<namespace>.<path>` name in every
  shipped lang file, with `/` in the path written as `.`, such as `tag.item.c.foods`. `ShippedCatalogTagTranslationTest`
  fails for a tag the shipped catalogs reference without a name in each lang file, and requires `en_us.json` and
  `zh_cn.json` to be among them.

Unit tests live under `src/test/java` in the packages of the code they cover. They exercise logic and codecs without
a running Minecraft client. Check drawing and layout changes in game.

[book-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/book/
[page-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/pages/
[scene-source]: ../../src/main/java/dev/breezes/settlements/presentation/ui/scene/
