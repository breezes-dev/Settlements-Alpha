package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.platform.Window;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerBelongingsSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.bootstrap.registry.sounds.SoundEventRegistry;
import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.di.ClientSessionResettable;
import dev.breezes.settlements.presentation.ui.book.pets.PetPortrait;
import dev.breezes.settlements.presentation.ui.book.pets.PetPortraits;
import dev.breezes.settlements.presentation.ui.book.pets.VillagerPetFinder;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.presentation.ui.scene.PlanePicking;
import dev.breezes.settlements.presentation.ui.scene.SceneCamera;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ClientMonotonicClock;
import dev.breezes.settlements.shared.util.RandomUtil;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Client-side state for the visible villager book. At most one book is visible, and its GPU resources stay allocated
 * only for its visible lifetime.
 */
@ClientSide
@ClientScope
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerBookClientState implements ClientSessionResettable {

    // Held in a constant because the check that takes it runs every tick
    private static final Predicate<UUID> CAN_FIND_PET = VillagerPetFinder::canFind;

    private static final int RIFFLE_SHEET_COUNT = 6;

    /**
     * How many faces hold the spreads' pages: the two resting pages and the two a turn or riffle carries, the page it
     * lifts away and the one it brings.
     */
    private static final int PAGE_FACE_COUNT = 4;

    /**
     * Two faces per turning sheet, its recto and its verso.
     */
    private static final int MOST_TURNING_PAGES = 2 * BookMotionSequencer.MOST_TURNING_SHEETS;

    /**
     * Stands in for a turning sheet face's index where a page shown lies open on its block instead.
     */
    private static final int RESTING = -1;

    // Cache the enum arrays because values() copies its array on each call
    private static final BookChapter[] CHAPTERS = BookChapter.values();
    private static final PageSide[] PAGE_SIDES = PageSide.values();
    private static final PageTurnArrow[] ARROWS = PageTurnArrow.values();

    /**
     * Every chapter's depth, in reading order.
     */
    private static final int[] CHAPTER_DEPTHS = Arrays.stream(CHAPTERS)
            .mapToInt(BookChapter::getPaperDepth)
            .toArray();

    private final VillagerPetFinder petFinder;

    /**
     * The faces the spreads' pages are drawn in. Each keeps the page last drawn into it, so a page a turn carries
     * across, or one turned back to, is drawn again only when it changes.
     */
    @Getter(AccessLevel.PACKAGE)
    private final List<PageFace> pageFaces = Stream.generate(PageFace::new).limit(PAGE_FACE_COUNT).toList();

    // Scratch for handing out the page faces at each advance: the spreads' pages shown, the face each takes, where
    // each lies, and which faces are taken
    private final BookPage[] facedPages = new BookPage[PAGE_FACE_COUNT];
    private final PageFace[] facesOfFacedPages = new PageFace[PAGE_FACE_COUNT];
    private final int[] turningPageIndexOfFacedPage = new int[PAGE_FACE_COUNT];
    private final boolean[] pageFaceTaken = new boolean[PAGE_FACE_COUNT];

    /**
     * The face each resting page is drawn in, as last advanced.
     */
    private final Map<PageSide, PageFace> restingPageFaces = new EnumMap<>(Map.of(
            PageSide.LEFT, this.pageFaces.get(0),
            PageSide.RIGHT, this.pageFaces.get(1)));
    private final Map<PageSide, Matrix4f> restingPageToBook = new EnumMap<>(Map.of(
            PageSide.LEFT, new Matrix4f(),
            PageSide.RIGHT, new Matrix4f()));
    private final Map<PageSide, Matrix4f> restingPageToScene = new EnumMap<>(Map.of(
            PageSide.LEFT, new Matrix4f(),
            PageSide.RIGHT, new Matrix4f()));

    /**
     * Arrow slots for the resting pages in page-side ordinal order.
     */
    private final PageTurnArrow[] restingPageArrows = new PageTurnArrow[PAGE_SIDES.length];

    /**
     * Whether each resting page carries an arrow that turns to an unavailable spread, in page-side ordinal order.
     */
    private final boolean[] restingPageArrowDisabled = new boolean[PAGE_SIDES.length];

    /**
     * Each turning sheet's frame to the book's, in start order; those of the turning sheets are placed for the moment
     * last advanced.
     */
    private final Matrix4f[] sheetToBook = newMatrices(BookMotionSequencer.MOST_TURNING_SHEETS);

    // Only the first turningPageCount slots are current, in sheet start order with each recto before its verso
    private final BookPage[] turningPages = new BookPage[MOST_TURNING_PAGES];
    private final PageFace[] turningPageFaces = new PageFace[MOST_TURNING_PAGES];
    private final Matrix4f[] turningPageToBook = newMatrices(MOST_TURNING_PAGES);
    private final PageTurnArrow[] turningPageArrows = new PageTurnArrow[MOST_TURNING_PAGES];

    /**
     * Whether each turning face carries an arrow that turns to an unavailable spread, in the turning pages' order.
     */
    private final boolean[] turningPageArrowDisabled = new boolean[MOST_TURNING_PAGES];

    /**
     * How many turning sheet faces the moment last advanced shows, two per sheet.
     */
    @Getter(AccessLevel.PACKAGE)
    private int turningPageCount;

    /**
     * The book's frame to the scene's, as last advanced.
     */
    private final Matrix4f bookToScene = new Matrix4f();

    /**
     * The cover plate's frame to the book's, as last advanced.
     */
    private final Matrix4f coverPlateToBook = new Matrix4f();

    @Getter(AccessLevel.PACKAGE)
    private final SceneCamera sceneCamera = new SceneCamera();

    @Getter(AccessLevel.PACKAGE)
    private final CoverPlate coverPlate = new CoverPlate();

    @Getter(AccessLevel.PACKAGE)
    private final PageTurnArrowSurfaces pageTurnArrowSurfaces = new PageTurnArrowSurfaces();

    @Getter(AccessLevel.PACKAGE)
    private final BookMeshes meshes = new BookMeshes();

    /**
     * The visible book's pet portraits. Each holds the client's level, so none outlives the book or that level.
     */
    private final PetPortraits<PetPortrait> petPortraits = new PetPortraits<>(PetPortrait::createFor);

    /**
     * How the visible book stands, as last advanced.
     */
    @Getter(AccessLevel.PACKAGE)
    private final BookPose pose = new BookPose();

    /**
     * The visible book's motion; null while no book is visible.
     */
    @Nullable
    private BookMotionSequencer motion;

    /**
     * The visible book's spreads; null while no book is visible.
     */
    @Nullable
    private BookPageSequence pageSequence;

    /**
     * The visible book's binding; null while no book is visible.
     */
    @Nullable
    private VillagerBookBindingModel binding;

    /**
     * The name of the villager whose book is visible; null while no book is visible.
     */
    @Nullable
    private Component villagerName;

    /**
     * Availability of data for the visible book, or AVAILABLE when no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private BookPageState pageState = BookPageState.AVAILABLE;

    /**
     * Whether an item tag reload is waiting for the visible book's data to become available. False while no book is
     * visible.
     */
    private boolean tagReloadPending;

    /**
     * The latest facts for the visible book, or {@link VillagerBookFacts#NONE} while no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private VillagerBookFacts latestFacts = VillagerBookFacts.NONE;

    /**
     * The book's size multiplier for the last sampled canvas. Defaults to the growth minimum before the first sample.
     */
    @Getter(AccessLevel.PACKAGE)
    private float bookScale = BookScale.MINIMUM_GROWN_SCALE;

    /**
     * The point of the resting binding that projects lowest on screen, in scene coordinates.
     */
    private final Vector3f restingBookLowestPointInScene = new Vector3f();

    /**
     * How a book at rest stands. Never changed.
     */
    private final BookPose restingPose = new BookPose();

    /**
     * The resting book's frame to the scene's, as last placed for its lowest point.
     */
    private final Matrix4f restingBookToScene = new Matrix4f();

    /**
     * The sheets of scribbles a riffle shows between the spread it leaves and the one it reaches, alternating left and
     * right pages from a left page; empty while no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private List<BookPage> riffleSheets = List.of();

    /**
     * The face each riffle sheet is drawn in, in the same order; empty while no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private List<PageFace> riffleSheetFaces = List.of();

    /**
     * Each chapter's ribbon, in reading order; empty while no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private List<ChapterRibbon> ribbons = List.of();

    /**
     * Each chapter's ribbon placement at the last advance, in reading order. Empty while no book is visible.
     */
    @Getter(AccessLevel.PACKAGE)
    private List<RibbonLayout.Placement> ribbonPlacements = List.of();
    private List<Matrix4f> ribbonToBook = List.of();

    /**
     * The rectangles the cursor can be over, in the scene's frame; empty while the book moves, and null while no book
     * is visible.
     */
    @Nullable
    private BookPickTargets pickTargets;

    /**
     * Whether the targets have been built for the book's current rest.
     */
    private boolean pickTargetsBuilt;

    // Scratch for placing a target's frame, reused by every rebuild
    private final Matrix4f pickFrame = new Matrix4f();
    private final Matrix4f pickPartToBook = new Matrix4f();

    /**
     * The target under the cursor as last updated; null when none, or while the book moves.
     */
    @Nullable
    private BookPickTarget hoveredTarget;

    /**
     * What the hovered page reports at the cursor; null when no page is hovered or it reports nothing.
     */
    @Nullable
    private PageHit hoveredPageHit;

    /**
     * The clasp's hover box text, held so a frame builds none; null while no book is visible.
     */
    @Nullable
    private Component claspHoverText;

    /**
     * Cached chapter names in reading order. Empty while no book is visible.
     */
    private List<Component> chapterNames = List.of();

    /**
     * Whether the book's screen is open.
     */
    private boolean screenShowing;

    /**
     * Whether an animation ran at the moment last advanced.
     */
    private boolean animatingAtLastAdvance;

    /**
     * Replaces any visible book and opens from the fastened pose at the first chapter's first spread, with its pages
     * loading. Each page and riffle sheet keeps a background from a fresh shuffle for the book's visible lifetime.
     * Requires the render thread.
     *
     * @param font         the font for the page content
     * @param villagerName the name its cover plate carries
     * @param baby         whether to use the baby's Day spread
     */
    void open(@Nonnull Font font, @Nonnull Component villagerName, boolean baby) {
        this.forget();
        Window window = Minecraft.getInstance().getWindow();
        // The resting bottom point depends on the current canvas even before the first frame
        this.updateBookScale((float) (window.getWidth() / window.getGuiScale()),
                (float) (window.getHeight() / window.getGuiScale()));
        // Baked on each open, so a resource reload's layer is the one drawn
        this.binding = new VillagerBookBindingModel(
                Minecraft.getInstance().getEntityModels().bakeLayer(VillagerBookBindingModel.LAYER));
        this.villagerName = villagerName;

        this.updateRestingBookLowestPoint();

        PageBackgroundDeal backgroundDeal = new PageBackgroundDeal(RandomUtil.RANDOM);
        // The pages are dealt first, so a pool smaller than the book repeats on the riffle sheets before any page
        // Fix the spreads at open so Day keeps the same pages if the villager grows up
        BookPageSequence spreads = BookPageSequence.createForVillager(font, backgroundDeal, villagerName, baby,
                this.petPortraits, this.petFinder::find);
        this.pageSequence = spreads;
        this.pageState = BookPageState.LOADING;
        List<BookPage> sheets = new ArrayList<>(RIFFLE_SHEET_COUNT);
        for (int sheetIndex = 0; sheetIndex < RIFFLE_SHEET_COUNT; sheetIndex++) {
            PageSide side = sheetIndex % 2 == 0 ? PageSide.LEFT : PageSide.RIGHT;
            sheets.add(new NodeTreePage(new PlaceholderScribblesNode(PageColumn.BOTTOM),
                    backgroundDeal.dealNextBackgroundTexture(), side, font));
        }
        this.riffleSheets = List.copyOf(sheets);
        this.riffleSheetFaces = Stream.generate(PageFace::new).limit(RIFFLE_SHEET_COUNT).toList();

        float boardForeEdgeX = this.rightBlockBoardForeEdgeX();
        this.ribbons = Arrays.stream(CHAPTERS)
                .map(chapter -> new ChapterRibbon(chapter.getGlyphSprite(), boardForeEdgeX))
                .toList();

        // Placed again in place on every advance, so a motion places its parts without allocating
        this.ribbonPlacements = Stream.generate(RibbonLayout.Placement::new).limit(CHAPTERS.length).toList();
        this.ribbonToBook = Stream.generate(Matrix4f::new).limit(CHAPTERS.length).toList();

        // Reserve room for one arrow per resting page so rebuilding the targets needs no resize
        this.pickTargets = new BookPickTargets(CHAPTERS.length + 1 + 2 * PAGE_SIDES.length);
        this.pickTargetsBuilt = false;
        this.claspHoverText = Component.translatable("ui.settlements.book.clasp");
        // Cache chapter names so ribbon hover text can reuse them without allocating
        this.chapterNames = Arrays.stream(CHAPTERS).map(BookChapter::getName).toList();

        int[] spreadCounts = Arrays.stream(CHAPTERS).mapToInt(chapter -> spreads.getSpreads(chapter).size()).toArray();
        this.motion = new BookMotionSequencer(CHAPTER_DEPTHS, spreadCounts);
        this.motion.startOpening(ClientMonotonicClock.nowMillis(), 0, 0);
        this.screenShowing = true;
    }

    /**
     * Sends the book on its way out on Escape, unless it is already leaving, and gives input back at once. Call it as
     * the book's screen closes itself.
     */
    void requestEscape() {
        if (this.motion != null) {
            this.motion.requestEscape(ClientMonotonicClock.nowMillis());
        }
    }

    /**
     * Lets go of the book's screen as it is removed. A book that is leaving plays out its leaving; any other is
     * forgotten at once, since another screen has replaced the book's. Call it on the render thread.
     */
    void forgetUnlessLeaving() {
        this.screenShowing = false;
        if (this.motion == null || !this.motion.isLeaving()) {
            this.forget();
        }
    }

    /**
     * Whether a book holds the player's input through its open screen, so that screen stays open and keeps its book.
     * A book leaving without its screen holds nothing.
     */
    boolean holdsInput() {
        if (this.motion == null || !this.screenShowing) {
            return false;
        }
        this.motion.advanceTo(ClientMonotonicClock.nowMillis());
        return this.motion.holdsInput();
    }

    /**
     * Advances the book to the present moment and updates its render state. Forgets a book once its exit animation
     * ends or another screen takes over the view. At rest, applies the latest spread availability and starts a turn
     * to the chapter's first spread if the open spread is unavailable. Requires the render thread before drawing.
     * Advancing a visible book allocates only when the automatic turn starts.
     *
     * @param canvasWidth   the positive, finite GUI width in GUI pixels before rounding
     * @param canvasHeight  the positive, finite GUI height in GUI pixels before rounding, used to scale the rise
     * @param anyScreenOpen whether any screen is open, the book's own included
     * @return whether a book is visible
     */
    boolean advanceToPresent(float canvasWidth, float canvasHeight, boolean anyScreenOpen) {
        if (this.motion == null) {
            return false;
        }
        if (anyScreenOpen && !this.screenShowing) {
            this.forget();
            return false;
        }

        this.motion.advanceTo(ClientMonotonicClock.nowMillis());
        if (!this.motion.isVisible()) {
            this.forget();
            return false;
        }
        // Apply before sampling so the pose and pick targets both reflect any new turn on this frame
        if (!this.motion.isAnimating()) {
            this.applyAvailabilityAtRest();
        }
        this.motion.samplePose(this.pose);
        this.animatingAtLastAdvance = this.motion.isAnimating();
        this.updateBookScale(canvasWidth, canvasHeight);
        this.updateFrames(canvasHeight);
        this.assignPageFaces(this.motion);
        // Keep picking at rest because resting targets would miss their surfaces during motion
        if (this.animatingAtLastAdvance) {
            this.stopPicking();
        } else if (!this.pickTargetsBuilt) {
            this.rebuildPickTargets();
        }
        return true;
    }

    /**
     * Forgets the book, even one still leaving: its GUI layer stops drawing while no level is loaded, so it would hold
     * its GPU resources until the next world.
     */
    @Override
    public void onClientSessionEnded() {
        this.forget();
    }

    /**
     * Forgets the book, if any, frees its GPU resources, and lets go of the client's level. Call it on the render
     * thread.
     */
    public void forget() {
        this.motion = null;
        this.pageSequence = null;
        this.binding = null;
        this.villagerName = null;
        this.pageState = BookPageState.AVAILABLE;
        this.tagReloadPending = false;
        this.latestFacts = VillagerBookFacts.NONE;
        for (PageFace face : this.pageFaces) {
            face.release();
        }
        for (PageFace face : this.riffleSheetFaces) {
            face.release();
        }
        this.riffleSheets = List.of();
        this.riffleSheetFaces = List.of();
        Arrays.fill(this.turningPages, null);
        Arrays.fill(this.turningPageFaces, null);
        Arrays.fill(this.turningPageArrows, null);
        Arrays.fill(this.restingPageArrows, null);
        Arrays.fill(this.restingPageArrowDisabled, false);
        Arrays.fill(this.turningPageArrowDisabled, false);
        Arrays.fill(this.facedPages, null);
        this.turningPageCount = 0;
        for (ChapterRibbon ribbon : this.ribbons) {
            ribbon.release();
        }
        this.ribbons = List.of();
        this.ribbonPlacements = List.of();
        this.ribbonToBook = List.of();
        this.pickTargets = null;
        this.pickTargetsBuilt = false;
        this.hoveredTarget = null;
        this.hoveredPageHit = null;
        this.claspHoverText = null;
        this.chapterNames = List.of();
        this.coverPlate.release();
        this.pageTurnArrowSurfaces.release();
        this.meshes.release();
        this.petPortraits.release();
        this.sceneCamera.forgetFrame();
    }

    /**
     * Sets the visible book's page data availability. Available pages show the latest facts, loading pages omit them,
     * and unavailable pages keep their current content. Does nothing when no book is visible or the state is unchanged.
     * Requires the render thread.
     */
    public void setPageState(@Nonnull BookPageState pageState) {
        if (this.pageSequence == null || pageState.equals(this.pageState)) {
            return;
        }

        this.pageState = pageState;
        switch (pageState.kind()) {
            case AVAILABLE -> {
                this.pageSequence.showFacts(this.latestFacts);
                if (this.tagReloadPending) {
                    this.tagReloadPending = false;
                    this.pageSequence.markItemTagsReloaded();
                }
            }
            case LOADING -> this.pageSequence.showFacts(VillagerBookFacts.NONE);
            case UNAVAILABLE -> {
                // Keep the existing page content so it remains readable when the data becomes unavailable
            }
        }
    }

    /**
     * Marks the visible book's pages that depend on item tags for a rebuild. If the book's data is unavailable,
     * defers marking the pages until the data is available. Does nothing when no book is visible. Requires the
     * render thread.
     */
    public void markItemTagsReloaded() {
        if (this.pageSequence == null) {
            return;
        }
        if (this.pageState.isUnavailable()) {
            this.tagReloadPending = true;
            return;
        }
        this.pageSequence.markItemTagsReloaded();
    }

    /**
     * Stores the visible book's latest live facts and updates its content immediately if page data is available. Does
     * nothing when no book is visible. Requires the render thread.
     */
    public void applyLiveFacts(@Nonnull VillagerLiveFactsSnapshot liveFacts) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withLiveFacts(liveFacts));
    }

    /**
     * Stores the visible book's latest nature and updates its content immediately if page data is available. Does
     * nothing when no book is visible. Requires the render thread.
     */
    public void applyNature(@Nonnull VillagerNatureSnapshot nature) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withNature(nature));
    }

    /**
     * Applies a Day plan snapshot to the visible book's stored facts and updates the content immediately if page data
     * is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applyDayPlan(@Nonnull VillagerDayPlanSnapshot plan) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withDayPlan(plan));
    }

    /**
     * Applies a Day progress snapshot to the visible book's stored facts and updates the content immediately if page
     * data is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applyDayProgress(@Nonnull VillagerDayProgressSnapshot progress) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withDayProgress(progress));
    }

    /**
     * Applies a Day record snapshot to the visible book's stored facts and updates the content immediately if page
     * data is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applyDayRecord(@Nonnull VillagerDayRecordSnapshot record) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withDayRecord(record));
    }

    /**
     * Applies a belongings snapshot to the visible book's stored facts and updates the content immediately if page
     * data is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applyBelongings(@Nonnull VillagerBelongingsSnapshot belongings) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withBelongings(belongings));
    }

    /**
     * Applies a supply and demand snapshot to the visible book's stored facts and updates the content immediately if
     * page data is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applySupplyDemand(@Nonnull VillagerSupplyDemandSnapshot supplyDemand) {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withSupplyDemand(supplyDemand));
    }

    /**
     * Applies a pets snapshot to the visible book's stored facts and updates the content immediately if page data is
     * available. Does nothing when no book is visible. Requires the render thread.
     */
    public void applyPets(@Nonnull VillagerPetsSnapshot pets) {
        if (this.pageSequence == null) {
            return;
        }
        this.petPortraits.keepOnly(pets.pets());
        this.replaceLatestFacts(this.latestFacts.withPets(pets));
    }

    /**
     * Clears the visible book's stored Day, Goods, and Pets facts and updates the content immediately if page data
     * is available. Does nothing when no book is visible. Requires the render thread.
     */
    public void clearSessionFacts() {
        if (this.pageSequence == null) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withoutDayFacts().withoutBelongings().withoutSupplyDemand()
                .withoutPets());
    }

    /**
     * Reads the book's synced facts from the supplied villager. Stores a changed read and updates the content
     * immediately if page data is available. Does nothing when no book is visible. Requires the render thread.
     * It allocates nothing while the facts are unchanged.
     *
     * @param villager the client-side copy of the visible book's villager
     */
    void refreshSyncedFacts(@Nonnull Villager villager) {
        if (this.pageSequence == null) {
            return;
        }
        VillagerSyncedFacts syncedFacts = this.latestFacts.syncedFacts();
        if (syncedFacts != null && syncedFacts.matches(villager)) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withSyncedFacts(VillagerSyncedFacts.readFrom(villager)));
    }

    /**
     * Reads which of the villager's listed pets this client can find now. Stores a changed read and updates the content
     * immediately if page data is available. Does nothing when no book is visible or the pets are missing. Requires the
     * render thread. It allocates nothing while the reading is unchanged.
     */
    void refreshFindablePets() {
        VillagerPetsSnapshot pets = this.latestFacts.pets();
        if (this.pageSequence == null || pets == null) {
            return;
        }
        VillagerFindablePets findablePets = this.latestFacts.findablePets();
        if (findablePets != null && findablePets.matches(pets.pets(), CAN_FIND_PET)) {
            return;
        }
        this.replaceLatestFacts(this.latestFacts.withFindablePets(
                VillagerFindablePets.readFrom(pets.pets(), CAN_FIND_PET)));
    }

    /**
     * Finds the target under the cursor and keeps it as the hovered one, with what a hovered page reports there. Call it
     * once per frame while the book's screen is open. It allocates nothing, hit or miss.
     */
    void updateHoverUnderCursor() {
        BookPickTarget target = this.pickUnderCursor();
        this.hoveredTarget = target;
        this.hoveredPageHit = null;
        BookPickTargets targets = this.pickTargets;
        if (target != null && target.getKind() == BookPickTarget.Kind.PAGE && targets != null) {
            PlanePicking.RectangleHit hit = targets.getNearestHit();
            this.hoveredPageHit = this.getRestingPage(PAGE_SIDES[target.getIndex()])
                    .hitTestAt(Mth.floor(hit.getLocalX()), Mth.floor(hit.getLocalY()));
        }
        this.reactToHover(target);
    }

    /**
     * A ribbon's hover extension at the current animation time, from 0 at its resting length to 1 at full length.
     *
     * @param chapterIndex the ribbon's chapter, in reading order
     * @throws IllegalStateException     if no book is visible
     * @throws IndexOutOfBoundsException if a book is visible and chapterIndex is outside its chapters
     */
    float getRibbonExtension(int chapterIndex) {
        if (this.motion == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.motion.ribbonExtension(chapterIndex);
    }

    /**
     * The item whose own tooltip is the hover box of the target last found under the cursor. It allocates nothing.
     *
     * @return the item; null where the hover box is text alone or absent
     */
    @Nullable
    ItemStack getHoverItem() {
        if (this.hoveredPageHit == null) {
            return null;
        }
        return this.hoveredPageHit.hoverItem();
    }

    /**
     * The hover box text of the target last found under the cursor. It allocates nothing.
     *
     * @return the text; null where nothing is hovered or what is hovered needs no box
     */
    @Nullable
    Component getHoverText() {
        BookPickTarget target = this.hoveredTarget;
        if (target == null) {
            return null;
        }
        return switch (target.getKind()) {
            case PAGE -> this.hoveredPageHit == null ? null : this.hoveredPageHit.hoverText();
            // Unlabeled arrows and ribbons rely on hover to identify the destination or explain a refusal
            case ARROW -> {
                PageTurnArrow arrow = ARROWS[target.getIndex()];
                Component reason = this.unavailableReasonOfSpreadTurnedToBy(arrow);
                if (reason == null) {
                    yield this.spreadNameTurnedToBy(arrow);
                }
                yield reason;
            }
            case RIBBON -> this.chapterNames.get(target.getIndex());
            case CLASP -> this.claspHoverText;
        };
    }

    /**
     * The text that ends the hover box of the page target last found under the cursor while advanced tooltips are on.
     * It allocates nothing.
     *
     * @return the text; null where nothing on a page is hovered or the hovered part has none
     */
    @Nullable
    Component getAdvancedHoverText() {
        if (this.hoveredPageHit == null) {
            return null;
        }
        return this.hoveredPageHit.advancedHoverText();
    }

    /**
     * What the narrator says for the target last found under the cursor.
     *
     * @return the words; empty where nothing is hovered or what is hovered narrates nothing
     */
    Optional<Component> getHoveredNarration() {
        BookPickTarget target = this.hoveredTarget;
        if (target == null || this.motion == null) {
            return Optional.empty();
        }
        return switch (target.getKind()) {
            case PAGE -> Optional.ofNullable(this.hoveredPageHit).map(PageHit::narration);
            case ARROW -> {
                PageTurnArrow arrow = ARROWS[target.getIndex()];
                Component spreadName = this.spreadNameTurnedToBy(arrow);
                Component reason = this.unavailableReasonOfSpreadTurnedToBy(arrow);
                if (reason == null) {
                    yield Optional.of(spreadName);
                }
                yield Optional.of(CommonComponents.joinForNarration(spreadName, reason));
            }
            case RIBBON -> Optional.of(this.chapterNames.get(target.getIndex()));
            case CLASP -> Optional.ofNullable(this.claspHoverText);
        };
    }

    /**
     * The narration title with the villager's name, the chapter, and the spread name in chapters with multiple spreads.
     * Names the destination during a turn or riffle and includes the reason when the page data is unavailable.
     *
     * @param fallback the title to return when no book is visible
     */
    Component getNarrationTitle(@Nonnull Component fallback) {
        if (this.motion == null || this.villagerName == null || this.pageSequence == null) {
            return fallback;
        }
        int chapterIndex = this.motion.getOpenChapterIndex();
        Component chapterName = this.chapterNames.get(chapterIndex);
        List<BookSpread> spreads = this.pageSequence.getSpreads(CHAPTERS[chapterIndex]);
        MutableComponent title;
        // A chapter's only spread goes by the chapter's name, so naming it would say the chapter twice
        if (spreads.size() == 1) {
            title = Component.translatable("ui.settlements.book.narration.title_single_spread", this.villagerName,
                    chapterName);
        } else {
            title = Component.translatable("ui.settlements.book.narration.title", this.villagerName, chapterName,
                    spreads.get(this.motion.getOpenSpreadIndex()).name());
        }
        Component unavailableReason = this.pageState.unavailableReason();
        if (unavailableReason != null) {
            title.append(CommonComponents.NARRATION_SEPARATOR).append(unavailableReason);
        }
        return title;
    }

    /**
     * The lowest point of the resting binding projected in the last frame, in GUI pixels down from the screen's top
     * edge. Requires a drawn frame for the visible book. Allocates nothing.
     */
    float getRestingBookBottomGuiY() {
        return this.sceneCamera.guiYOf(this.restingBookLowestPointInScene);
    }

    /**
     * Handles a click on a resting book. A page arrow turns one spread in its direction, a linen ribbon starts a
     * riffle to its chapter's first spread, and the clasp starts the close. What lies on a page does what its own click
     * says. An arrow to an unavailable spread, or a refused click on a page, plays the interaction-fail sound and leaves
     * the book at rest.
     *
     * @return whether the book consumed the click, including a refused one
     */
    boolean clickUnderCursor() {
        BookPickTarget target = this.pickUnderCursor();
        if (target == null || this.motion == null) {
            return false;
        }
        if (target.getKind() == BookPickTarget.Kind.PAGE) {
            return this.clickRestingPage(PAGE_SIDES[target.getIndex()]);
        }
        if (!target.isClickable()) {
            return false;
        }

        boolean disabledArrow = target.getKind() == BookPickTarget.Kind.ARROW
                && this.unavailableReasonOfSpreadTurnedToBy(ARROWS[target.getIndex()]) != null;
        if (disabledArrow) {
            // The book stays at rest, so its pick targets and hover remain valid
            playInteractionFailSound();
            return true;
        }

        boolean startedMotion = switch (target.getKind()) {
            case ARROW -> this.requestPageTurn(ARROWS[target.getIndex()]);
            case RIBBON -> this.requestRiffle(target.getIndex());
            case CLASP -> this.motion.requestClaspClose(ClientMonotonicClock.nowMillis());
            case PAGE -> false;
        };
        if (startedMotion) {
            this.stopPicking();
        }
        return startedMotion;
    }

    /**
     * Performs the click of what lies on the resting page where the last cast hit it.
     *
     * @return whether something there takes a click
     */
    private boolean clickRestingPage(@Nonnull PageSide side) {
        PlanePicking.RectangleHit hit = this.pickTargets.getNearestHit();
        PageHit pageHit = this.getRestingPage(side)
                .hitTestAt(Mth.floor(hit.getLocalX()), Mth.floor(hit.getLocalY()));
        if (pageHit == null || pageHit.click() == null) {
            return false;
        }

        switch (pageHit.click().perform()) {
            // The book stays at rest, so its pick targets and hover remain valid
            case REFUSED -> playInteractionFailSound();
            case CLOSE_BOOK -> {
                this.motion.requestPageClickClose(ClientMonotonicClock.nowMillis());
                // A second click can arrive before the next frame, when the targets would still be there
                this.stopPicking();
            }
        }
        return true;
    }

    /**
     * Scrolls the resting page under the cursor, as last drawn, at the cursor.
     *
     * @return whether something there takes the wheel
     */
    boolean scrollRestingPageUnderCursor(double wheelAmount) {
        BookPickTarget target = this.pickUnderCursor();
        BookPickTargets targets = this.pickTargets;
        if (target == null || target.getKind() != BookPickTarget.Kind.PAGE || targets == null) {
            return false;
        }
        PlanePicking.RectangleHit hit = targets.getNearestHit();
        return this.getRestingPage(PAGE_SIDES[target.getIndex()])
                .scrollAt(Mth.floor(hit.getLocalX()), Mth.floor(hit.getLocalY()), wheelAmount);
    }

    /**
     * The visible book's binding.
     *
     * @throws IllegalStateException if no book is visible
     */
    VillagerBookBindingModel getBinding() {
        // Plain branches in the getters the layer reads each frame, since Validate would allocate its arguments
        if (this.binding == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.binding;
    }

    /**
     * The name of the villager whose book is visible.
     *
     * @throws IllegalStateException if no book is visible
     */
    Component getVillagerName() {
        if (this.villagerName == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.villagerName;
    }

    /**
     * The left block's depth in whole layers, in GUI px, as last advanced; the right block holds the rest of the paper.
     *
     * @throws IllegalStateException if no book is visible
     */
    int getLeftBlockDepth() {
        if (this.motion == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.motion.leftBlockLayers();
    }

    /**
     * The book's frame to the scene's, as last advanced.
     */
    Matrix4fc getBookToScene() {
        return this.bookToScene;
    }

    /**
     * The resting page's frame on the side to the book's, in page-local GUI px with (0, 0) at its top-left corner, as
     * last advanced.
     */
    Matrix4fc getRestingPageToBook(@Nonnull PageSide side) {
        return this.restingPageToBook.get(side);
    }

    /**
     * The cover plate's frame to the book's, in plate-local GUI px with (0, 0) at its top-left corner, as last
     * advanced.
     */
    Matrix4fc getCoverPlateToBook() {
        return this.coverPlateToBook;
    }

    /**
     * A ribbon surface's frame to the book's, in surface-local GUI px, as last advanced.
     *
     * @param chapterIndex the ribbon's chapter, in reading order
     * @throws IndexOutOfBoundsException if no book is visible or chapterIndex is outside its chapters
     */
    Matrix4fc getRibbonToBook(int chapterIndex) {
        return this.ribbonToBook.get(chapterIndex);
    }

    /**
     * The spread the book is open at, or the one it is turning to. Null when no book is visible.
     */
    @Nullable
    BookSpread getOpenSpread() {
        if (this.motion == null) {
            return null;
        }
        return this.spreadsOf(this.motion.getOpenChapterIndex()).get(this.motion.getOpenSpreadIndex());
    }

    /**
     * The page lying on the side's block, as last advanced.
     *
     * @throws IllegalStateException if no book is visible
     */
    BookPage getRestingPage(@Nonnull PageSide side) {
        if (this.pageSequence == null || this.motion == null) {
            throw new IllegalStateException("No book is visible");
        }
        BookChapter chapter = CHAPTERS[this.motion.shownChapterIndex(side)];
        return this.pageSequence.getSpreads(chapter).get(this.motion.shownSpreadIndex(side)).pageOn(side);
    }

    /**
     * The face the resting page on the side is drawn in, as last advanced.
     */
    PageFace getRestingPageFace(@Nonnull PageSide side) {
        return this.restingPageFaces.get(side);
    }

    /**
     * The page-turn arrow the resting page on the side carries, as last advanced.
     *
     * @return the arrow; null where the page carries none
     */
    @Nullable
    PageTurnArrow getRestingPageArrow(@Nonnull PageSide side) {
        return this.restingPageArrows[side.ordinal()];
    }

    /**
     * Whether the resting page carries an arrow to an unavailable spread in the last sampled frame.
     */
    boolean isRestingPageArrowDisabled(@Nonnull PageSide side) {
        return this.restingPageArrowDisabled[side.ordinal()];
    }

    /**
     * Whether the arrow is the target last found under the cursor.
     */
    boolean isArrowHovered(@Nonnull PageTurnArrow arrow) {
        BookPickTarget target = this.hoveredTarget;
        return target != null && target.getKind() == BookPickTarget.Kind.ARROW && target.getIndex() == arrow.ordinal();
    }

    /**
     * The page a turning sheet's face carries, as last advanced.
     *
     * @param turningPageIndex below the turning page count: twice a sheet's place in start order for its recto, and
     *                         one more for its verso
     * @throws IndexOutOfBoundsException if no such face turns
     */
    BookPage getTurningPage(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return this.turningPages[turningPageIndex];
    }

    /**
     * The face a turning sheet's page is drawn in, as last advanced.
     *
     * @param turningPageIndex as for getTurningPage
     * @throws IndexOutOfBoundsException if no such face turns
     */
    PageFace getTurningPageFace(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return this.turningPageFaces[turningPageIndex];
    }

    /**
     * A turning sheet's page's frame to the book's, in page-local GUI px with (0, 0) at its top-left corner, as last
     * advanced.
     *
     * @param turningPageIndex as for getTurningPage
     * @throws IndexOutOfBoundsException if no such face turns
     */
    Matrix4fc getTurningPageToBook(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return this.turningPageToBook[turningPageIndex];
    }

    /**
     * The page-turn arrow a turning sheet's page carries, as last advanced.
     *
     * @param turningPageIndex the zero-based index in sheet start order, with each recto before its verso
     * @return the arrow, or null if the face carries no arrow, including faces with riffle scribbles
     * @throws IndexOutOfBoundsException if the index is negative or at least the current turning face count
     */
    @Nullable
    PageTurnArrow getTurningPageArrow(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return this.turningPageArrows[turningPageIndex];
    }

    /**
     * Whether the turning face carries an arrow to an unavailable spread in the last sampled frame.
     *
     * @param turningPageIndex the zero-based face index, in sheet start order with each recto before its verso
     * @throws IndexOutOfBoundsException if turningPageIndex is negative or at least the turning page count
     */
    boolean isTurningPageArrowDisabled(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return this.turningPageArrowDisabled[turningPageIndex];
    }

    /**
     * The side whose resting page a turning sheet's face reads as: RIGHT for a recto, which lies up on the right block,
     * and LEFT for a verso, which lies up on the left.
     *
     * @param turningPageIndex as for getTurningPage
     * @throws IndexOutOfBoundsException if no such face turns
     */
    PageSide getTurningPageSide(int turningPageIndex) {
        this.requireTurningPage(turningPageIndex);
        return turningPageIndex % 2 == 0 ? PageSide.RIGHT : PageSide.LEFT;
    }

    private void replaceLatestFacts(@Nonnull VillagerBookFacts facts) {
        this.latestFacts = facts;
        BookPageSequence pageSequence = this.pageSequence;
        if (pageSequence != null && this.pageState.kind() == BookPageState.Kind.AVAILABLE) {
            pageSequence.showFacts(facts);
        }
    }

    /**
     * Sets the book's scale for the canvas. A change invalidates the pick targets and updates the resting book's lowest
     * point if the binding is present.
     */
    private void updateBookScale(float canvasWidth, float canvasHeight) {
        float scale = BookScale.forCanvas(canvasWidth, canvasHeight);
        if (scale == this.bookScale) {
            return;
        }

        this.bookScale = scale;
        // Cached pick targets would stay at the previous size
        this.pickTargetsBuilt = false;
        if (this.binding != null) {
            this.updateRestingBookLowestPoint();
        }
    }

    private void updateRestingBookLowestPoint() {
        BookBindingGeometry geometry = this.getBinding().getGeometry();
        // The resting pitch puts the far side of the spine's bottom edge below the boards on screen
        // A resting pose has no rise, so its position is independent of screen height
        // Reuses its pose and frame, since a resize places the resting book again mid-frame
        BookFrames.bookToScene(geometry, this.restingPose, 0.0F, this.bookScale, this.restingBookToScene)
                .transformPosition(geometry.bookPivot().x(), geometry.spineTailEdgeY(), geometry.spineOuterFaceZ(),
                        this.restingBookLowestPointInScene);
    }

    private void updateFrames(float screenHeight) {
        BookMotionSequencer bookMotion = this.motion;
        if (bookMotion == null) {
            throw new IllegalStateException("No book is visible");
        }

        BookBindingGeometry geometry = this.getBinding().getGeometry();
        BookFrames.bookToScene(geometry, this.pose, screenHeight, this.bookScale,
                this.bookToScene);
        int leftBlockDepth = bookMotion.leftBlockLayers();
        int rightBlockDepth = BookFrames.PAPER_DEPTH - leftBlockDepth;
        for (PageSide side : PAGE_SIDES) {
            int blockDepth = side == PageSide.LEFT ? leftBlockDepth : rightBlockDepth;
            Matrix4f pageToBook = this.restingPageToBook.get(side);
            BookFrames.restingPageToBook(geometry, this.pose, side, blockDepth, pageToBook);
            this.restingPageToScene.get(side).set(this.bookToScene).mul(pageToBook);
        }
        BookFrames.coverPlateToBook(geometry, this.pose, this.coverPlateToBook);

        int sheetCount = bookMotion.turningSheetCount();
        boolean forward = bookMotion.isTurningForward();
        for (int sheetIndex = 0; sheetIndex < sheetCount; sheetIndex++) {
            float turned = bookMotion.sheetTurnedFraction(sheetIndex);
            // Going forward the sheets leave the right block for the left, and going back the reverse
            float rightHeight = BookFrames.turningSheetHeight(rightBlockDepth, sheetIndex, sheetCount, forward);
            float leftHeight = BookFrames.turningSheetHeight(leftBlockDepth, sheetIndex, sheetCount, !forward);
            Matrix4f sheetFrame = this.sheetToBook[sheetIndex];
            float travel = forward ? turned : 1.0F - turned;
            BookFrames.turningSheetToBook(geometry, this.pose, rightHeight, leftHeight, travel, sheetFrame);
            BookFrames.turningPageToBook(sheetFrame, this.pose, PageSide.RIGHT, this.turningPageToBook[2 * sheetIndex]);
            BookFrames.turningPageToBook(sheetFrame, this.pose, PageSide.LEFT,
                    this.turningPageToBook[2 * sheetIndex + 1]);
        }

        // The right block's frame measures y up from the book's middle, the book pivot's height
        float boardHeadEdgeY = geometry.boardHeadEdgeY() - geometry.bookPivot().y();
        // The open chapter's ribbon is red, so a riffle passes the red to its destination's ribbon as it starts
        RibbonLayout.placeRibbons(bookMotion.getOpenChapterIndex(), this.rightBlockBoardForeEdgeX(),
                boardHeadEdgeY, rightBlockDepth, this.pose, this.ribbonPlacements);
        for (int chapterIndex = 0; chapterIndex < this.ribbonPlacements.size(); chapterIndex++) {
            BookFrames.blockSurfaceToBook(geometry, this.pose, this.ribbonPlacements.get(chapterIndex).getSurface(),
                    this.ribbonToBook.get(chapterIndex));
        }
    }

    /**
     * Assigns the pages, drawing surfaces, and arrows for the resting pages and turning faces. Riffle scribbles use
     * dedicated surfaces and carry no arrows. A spread page keeps its surface if it already holds that page.
     */
    private void assignPageFaces(@Nonnull BookMotionSequencer bookMotion) {
        int facedCount = 0;
        for (PageSide side : PAGE_SIDES) {
            int chapterIndex = bookMotion.shownChapterIndex(side);
            List<BookSpread> spreads = this.spreadsOf(chapterIndex);
            int spreadIndex = bookMotion.shownSpreadIndex(side);
            this.facedPages[facedCount] = spreads.get(spreadIndex).pageOn(side);
            this.turningPageIndexOfFacedPage[facedCount] = RESTING;
            PageTurnArrow restingArrow = PageTurnArrow.carriedBy(side, spreadIndex, spreads.size());
            this.restingPageArrows[side.ordinal()] = restingArrow;
            this.restingPageArrowDisabled[side.ordinal()] = restingArrow != null
                    && this.isSpreadUnavailable(chapterIndex, restingArrow.spreadIndexTurnedTo(spreadIndex));
            facedCount++;
        }

        int sheetCount = bookMotion.turningSheetCount();
        this.turningPageCount = 2 * sheetCount;
        for (int turningPageIndex = 0; turningPageIndex < this.turningPageCount; turningPageIndex++) {
            int sheetIndex = turningPageIndex / 2;
            PageSide side = turningPageIndex % 2 == 0 ? PageSide.RIGHT : PageSide.LEFT;
            // The departure face must match the block the sheet leaves for the old page to lift from it
            boolean carriesDepartingPage = bookMotion.isTurningForward() == (side == PageSide.RIGHT);
            // The arrival page belongs on the last sheet so it stays on top as the sheets land
            int carryingSheetIndex = carriesDepartingPage ? 0 : sheetCount - 1;
            if (sheetIndex != carryingSheetIndex) {
                // The riffle sheets alternate from a left page, so a verso takes an even one and a recto an odd one
                int riffleSheetIndex = (2 * sheetIndex + (side == PageSide.RIGHT ? 1 : 0)) % RIFFLE_SHEET_COUNT;
                this.turningPages[turningPageIndex] = this.riffleSheets.get(riffleSheetIndex);
                this.turningPageFaces[turningPageIndex] = this.riffleSheetFaces.get(riffleSheetIndex);
                this.turningPageArrows[turningPageIndex] = null;
                this.turningPageArrowDisabled[turningPageIndex] = false;
                continue;
            }

            int chapterIndex = carriesDepartingPage
                    ? bookMotion.getDepartedChapterIndex()
                    : bookMotion.getOpenChapterIndex();
            List<BookSpread> spreads = this.spreadsOf(chapterIndex);
            int spreadIndex = carriesDepartingPage
                    ? bookMotion.getDepartedSpreadIndex()
                    : bookMotion.getOpenSpreadIndex();
            BookPage spreadPage = spreads.get(spreadIndex).pageOn(side);
            // Only the first and last sheets carry spreads' pages, so those never outnumber the page faces
            this.turningPages[turningPageIndex] = spreadPage;
            PageTurnArrow turningArrow = PageTurnArrow.carriedBy(side, spreadIndex, spreads.size());
            this.turningPageArrows[turningPageIndex] = turningArrow;
            this.turningPageArrowDisabled[turningPageIndex] = turningArrow != null
                    && this.isSpreadUnavailable(chapterIndex, turningArrow.spreadIndexTurnedTo(spreadIndex));
            this.facedPages[facedCount] = spreadPage;
            this.turningPageIndexOfFacedPage[facedCount] = turningPageIndex;
            facedCount++;
        }

        Arrays.fill(this.pageFaceTaken, false);
        Arrays.fill(this.facesOfFacedPages, null);
        // Reserve surfaces already holding visible pages first to avoid repainting them
        for (int facedIndex = 0; facedIndex < facedCount; facedIndex++) {
            BookPage facedPage = this.facedPages[facedIndex];
            for (int faceIndex = 0; faceIndex < PAGE_FACE_COUNT; faceIndex++) {
                if (!this.pageFaceTaken[faceIndex] && this.pageFaces.get(faceIndex).holds(facedPage)) {
                    this.takePageFace(facedIndex, faceIndex);
                    break;
                }
            }
        }
        for (int facedIndex = 0; facedIndex < facedCount; facedIndex++) {
            for (int faceIndex = 0; faceIndex < PAGE_FACE_COUNT && this.facesOfFacedPages[facedIndex] == null;
                 faceIndex++) {
                if (!this.pageFaceTaken[faceIndex]) {
                    this.takePageFace(facedIndex, faceIndex);
                }
            }
        }

        for (int facedIndex = 0; facedIndex < facedCount; facedIndex++) {
            int turningPageIndex = this.turningPageIndexOfFacedPage[facedIndex];
            if (turningPageIndex == RESTING) {
                this.restingPageFaces.put(PAGE_SIDES[facedIndex], this.facesOfFacedPages[facedIndex]);
            } else {
                this.turningPageFaces[turningPageIndex] = this.facesOfFacedPages[facedIndex];
            }
        }
    }

    private void takePageFace(int facedIndex, int faceIndex) {
        this.facesOfFacedPages[facedIndex] = this.pageFaces.get(faceIndex);
        this.pageFaceTaken[faceIndex] = true;
    }

    /**
     * The visible book's spreads in the chapter, in reading order.
     *
     * @throws IllegalStateException if no book is visible
     */
    private List<BookSpread> spreadsOf(int chapterIndex) {
        if (this.pageSequence == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.pageSequence.getSpreads(CHAPTERS[chapterIndex]);
    }

    /**
     * The name of the spread in the open chapter that the arrow turns to from the open spread.
     *
     * @param arrow an arrow carried by the open spread
     * @throws IllegalStateException if no book is visible
     */
    private Component spreadNameTurnedToBy(@Nonnull PageTurnArrow arrow) {
        if (this.motion == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.spreadsOf(this.motion.getOpenChapterIndex())
                .get(arrow.spreadIndexTurnedTo(this.motion.getOpenSpreadIndex()))
                .name();
    }

    /**
     * Whether the applied availability prevents opening the spread. Allocation-free for a visible book.
     *
     * @throws IllegalStateException     if no book is visible
     * @throws IndexOutOfBoundsException if the chapter or spread index is out of range
     */
    private boolean isSpreadUnavailable(int chapterIndex, int spreadIndex) {
        if (this.pageSequence == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.pageSequence.getAppliedUnavailableReason(CHAPTERS[chapterIndex], spreadIndex) != null;
    }

    /**
     * The applied reason the arrow's destination cannot be opened, or null if it can. Allocation-free for a visible
     * book.
     *
     * @param arrow an arrow carried by the open spread
     * @throws IllegalStateException if no book is visible
     */
    @Nullable
    private Component unavailableReasonOfSpreadTurnedToBy(@Nonnull PageTurnArrow arrow) {
        if (this.motion == null || this.pageSequence == null) {
            throw new IllegalStateException("No book is visible");
        }
        return this.pageSequence.getAppliedUnavailableReason(CHAPTERS[this.motion.getOpenChapterIndex()],
                arrow.spreadIndexTurnedTo(this.motion.getOpenSpreadIndex()));
    }

    /**
     * Applies the latest spread availability and invalidates pick targets if a reason changes. Starts a turn to the
     * chapter's first spread if the open spread is unavailable. Requires a resting book and does nothing when no book
     * is visible. Allocates only when the turn starts.
     */
    private void applyAvailabilityAtRest() {
        BookPageSequence sequence = this.pageSequence;
        BookMotionSequencer bookMotion = this.motion;
        if (sequence == null || bookMotion == null) {
            return;
        }
        if (sequence.applyLatestAvailability()) {
            this.pickTargetsBuilt = false;
        }
        BookChapter openChapter = CHAPTERS[bookMotion.getOpenChapterIndex()];
        // The first spread is always available, so this turn cannot trigger another fallback
        if (sequence.getAppliedUnavailableReason(openChapter, bookMotion.getOpenSpreadIndex()) != null
                && bookMotion.requestTurn(ClientMonotonicClock.nowMillis(), 0)) {
            playPageTurnSound();
            this.stopPicking();
        }
    }

    private void requireTurningPage(int turningPageIndex) {
        if (turningPageIndex < 0 || turningPageIndex >= this.turningPageCount) {
            throw new IndexOutOfBoundsException("No turning sheet face " + turningPageIndex);
        }
    }

    /**
     * The back board's fore-edge in the right block's frame, which measures x from the gutter, the book pivot's x.
     */
    private float rightBlockBoardForeEdgeX() {
        BookBindingGeometry geometry = this.getBinding().getGeometry();
        return geometry.backBoardForeEdgeX() - geometry.bookPivot().x();
    }

    /**
     * Starts a turn of one spread in the arrow's direction while the book is at rest. Plays the page-turn sound once
     * when the turn starts.
     *
     * @param arrow an arrow carried by the open spread of the visible book
     * @return whether the turn started
     */
    private boolean requestPageTurn(@Nonnull PageTurnArrow arrow) {
        long now = ClientMonotonicClock.nowMillis();
        boolean started = this.motion.requestTurn(now, arrow.spreadIndexTurnedTo(this.motion.getOpenSpreadIndex()));
        if (started) {
            playPageTurnSound();
        }
        return started;
    }

    /**
     * Starts a riffle to another chapter's first spread while the book is at rest. Plays the page-turn sound once
     * when the riffle starts.
     */
    private boolean requestRiffle(int chapterIndex) {
        boolean started = this.motion.requestRiffle(ClientMonotonicClock.nowMillis(), chapterIndex);
        if (started) {
            playPageTurnSound();
        }
        return started;
    }

    @Nullable
    private BookPickTarget pickUnderCursor() {
        if (this.pickTargets == null || !this.sceneCamera.isFrameDrawn()) {
            return null;
        }
        return this.pickTargets.pickNearest(this.sceneCamera.getFrameSceneToClip(), this.sceneCamera.getCursorNdcX(),
                this.sceneCamera.getCursorNdcY());
    }

    /**
     * Curls a hovered clasp or extends a hovered linen ribbon at rest. Other targets and a null target let all
     * hover reactions return to their resting positions.
     */
    private void reactToHover(@Nullable BookPickTarget target) {
        if (this.motion == null) {
            return;
        }

        long now = ClientMonotonicClock.nowMillis();
        if (target == null) {
            this.motion.clearHover(now);
            return;
        }
        switch (target.getKind()) {
            case CLASP -> this.motion.hoverClasp(now);
            case RIBBON -> {
                if (target.isClickable()) {
                    this.motion.hoverRibbon(now, target.getIndex());
                } else {
                    this.motion.clearHover(now);
                }
            }
            // An arrow uses a sprite swap, so it needs no timed hover reaction
            case PAGE, ARROW -> this.motion.clearHover(now);
        }
    }

    /**
     * Empties the targets and forgets the hover, as the book starts to move.
     */
    private void stopPicking() {
        if (this.pickTargets != null) {
            this.pickTargets.clear();
        }
        this.pickTargetsBuilt = false;
        this.hoveredTarget = null;
        this.hoveredPageHit = null;
    }

    /**
     * Rebuilds the pick targets from the current resting pose.
     */
    private void rebuildPickTargets() {
        BookPickTargets targets = this.pickTargets;
        targets.clear();
        for (PageSide side : PAGE_SIDES) {
            Matrix4f pageToScene = this.restingPageToScene.get(side);
            targets.add(BookPickTarget.Kind.PAGE, side.ordinal(), false, pageToScene, BookPage.WIDTH, BookPage.HEIGHT);
            PageTurnArrow arrow = this.restingPageArrows[side.ordinal()];
            if (arrow != null) {
                arrow.placeOnPage(pageToScene, this.pickFrame);
                targets.add(BookPickTarget.Kind.ARROW, arrow.ordinal(), true, this.pickFrame, PageTurnArrow.WIDTH,
                        PageTurnArrow.HEIGHT);
            }
        }

        for (int chapterIndex = 0; chapterIndex < this.ribbonPlacements.size(); chapterIndex++) {
            RibbonLayout.Placement placement = this.ribbonPlacements.get(chapterIndex);
            this.pickFrame.set(this.bookToScene).mul(this.ribbonToBook.get(chapterIndex));
            // Exclude the shadow's extra row and column because they fall outside the ribbon itself
            targets.add(BookPickTarget.Kind.RIBBON, chapterIndex, !placement.isCurrent(), this.pickFrame,
                    placement.getSurface().getWidth() - 1, placement.getSurface().getHeight() - 1);
        }

        // The open strap and clasp plate lie along the front board's x axis, in its frame
        BookBindingGeometry geometry = this.getBinding().getGeometry();
        BookFrames.coverToBook(geometry, this.pose, PageSide.LEFT, this.pickPartToBook);
        float halfHeight = geometry.openClaspHalfHeight();
        this.pickFrame.set(this.bookToScene).mul(this.pickPartToBook)
                .translate(geometry.openClaspTipX(), geometry.openClaspCenterY() - halfHeight, geometry.openStrapZ());
        targets.add(BookPickTarget.Kind.CLASP, 0, true, this.pickFrame,
                geometry.openStrapRootX() - geometry.openClaspTipX(), 2.0F * halfHeight);
        this.pickTargetsBuilt = true;
    }

    private static void playInteractionFailSound() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEventRegistry.INTERACTION_FAIL.get(), 1.0F));
    }

    private static void playPageTurnSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
    }

    private static Matrix4f[] newMatrices(int count) {
        Matrix4f[] matrices = new Matrix4f[count];
        for (int index = 0; index < count; index++) {
            matrices[index] = new Matrix4f();
        }
        return matrices;
    }

}
