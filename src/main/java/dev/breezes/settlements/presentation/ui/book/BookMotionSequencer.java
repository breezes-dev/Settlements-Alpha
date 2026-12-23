package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import lombok.AccessLevel;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The book's animation and interaction timeline, with zero-based chapter and spread indexes in reading order.
 * <p>
 * Each opening starts a timeline in monotonic milliseconds, and timed operations within it clamp earlier timestamps
 * to the current time.
 * <p>
 * Sampling a visible pose and querying valid indexes allocate nothing.
 */
final class BookMotionSequencer {

    static final long OPENING_MILLIS = 500L;
    static final long PAGE_TURN_MILLIS = 400L;
    static final long RIFFLE_SHEET_MILLIS = 160L;

    /**
     * The time between the starts of consecutive riffle sheets, in milliseconds.
     */
    static final long RIFFLE_SHEET_STAGGER_MILLIS = 45L;

    static final int RIFFLE_SHEETS_TO_AN_ADJACENT_CHAPTER = 3;
    static final int RIFFLE_SHEETS_PAST_A_CHAPTER = 5;

    /**
     * The most sheets any page turn or riffle turns.
     */
    static final int MOST_TURNING_SHEETS = Math.max(RIFFLE_SHEETS_TO_AN_ADJACENT_CHAPTER, RIFFLE_SHEETS_PAST_A_CHAPTER);

    /**
     * The length of the close, whichever way the player asked for it, in milliseconds.
     */
    static final long CLOSE_MILLIS = 300L;

    /**
     * The clasp's full hover curl time in either direction, in milliseconds.
     */
    static final long CLASP_HOVER_MILLIS = 60L;

    /**
     * The clasp undone fraction of a fully hovered clasp: the strap curls from fully undone toward fastening. It must
     * stay above {@link BookPose#CLASP_HOOK_CLEAR_AT}, so a curled strap still clears the back board.
     */
    static final float CLASP_HOVER_UNDONE = 0.85F;

    /**
     * The full travel time in either direction for a ribbon, in milliseconds.
     */
    static final long RIBBON_HOVER_MILLIS = 40L;

    /**
     * The book's starting height on arrival and ending height on departure, measured in screen heights below rest.
     */
    static final float OFFSCREEN_DISTANCE_BELOW_REST = 0.8F;

    static final float ARRIVAL_EXTRA_TILT_DEGREES = 28.0F;

    /**
     * The amplitude scale in degrees for the arrival pitch overshoot toward the reader.
     */
    static final float ARRIVAL_SETTLE_DEGREES = 2.4F;

    static final float ARRIVAL_ROLL_DEGREES = -3.0F;

    static final float DROP_EXTRA_TILT_DEGREES = 16.0F;
    static final float DROP_ROLL_DEGREES = 1.5F;

    static final Span OPENING_RISE = new Span(0.0F, 0.45F);

    /**
     * The interval over which the arrival returns from its initial back tilt to its resting pitch.
     */
    static final Span OPENING_STRAIGHTEN = new Span(0.0F, 0.6F);

    static final Span OPENING_SETTLE = new Span(0.62F, 1.0F);

    static final Span OPENING_ROLL = new Span(0.0F, 0.7F);

    static final Span OPENING_UNCLASP = new Span(0.04F, 0.5F);

    /**
     * The cover starts opening at the moment the unclasp frees the hook from the back board, while the strap still
     * swings out.
     */
    static final Span OPENING_COVER = new Span(
            OPENING_UNCLASP.momentEasedInOutReaches(BookPose.CLASP_HOOK_CLEAR_AT), 0.9F);

    static final Span OPENING_RIBBONS_OUT = new Span(0.74F, 1.0F);

    static final Span CLOSE_SHUT = new Span(0.0F, 0.5F);
    static final Span CLOSE_RIBBONS_IN = new Span(0.0F, 0.35F);

    /**
     * The strap swings over while the cover shuts, and the hook turns in toward the back board from the moment the
     * cover lands.
     */
    static final Span CLOSE_FASTEN = Span.ofLengthEasedInOutReaching(0.4F, 1.0F - BookPose.CLASP_HOOK_CLEAR_AT,
            CLOSE_SHUT.end());

    /**
     * The drop starts while the clasp finishes fastening.
     */
    static final Span CLOSE_DROP = new Span(0.55F, 1.0F);

    private final int[] chapterDepths;
    private final int[] chapterSpreadCounts;

    private final HoverLift claspCurl = new HoverLift(CLASP_HOVER_MILLIS);

    /**
     * Each chapter's ribbon hover extension, in reading order.
     */
    private final HoverLift[] ribbonExtensions;

    private Phase phase = Phase.GONE;
    private long moment = Long.MIN_VALUE;
    private long phaseStartedAt;
    private long phaseLength;

    /**
     * The clasp undone fraction the current close started from: below 1 when the clasp was curled by hover.
     */
    private float claspUndoneAtCloseStart = 1.0F;

    /**
     * The destination chapter during a turn or riffle. The displayed chapter at rest.
     */
    @Getter(AccessLevel.PACKAGE)
    private int openChapterIndex;

    /**
     * The destination spread during a turn or riffle. The displayed spread at rest.
     */
    @Getter(AccessLevel.PACKAGE)
    private int openSpreadIndex;

    /**
     * The source chapter during a turn or riffle. The open chapter otherwise.
     */
    @Getter(AccessLevel.PACKAGE)
    private int departedChapterIndex;

    /**
     * The source spread during a turn or riffle. The open spread otherwise.
     */
    @Getter(AccessLevel.PACKAGE)
    private int departedSpreadIndex;

    /**
     * Whether sheets turn from right to left toward later spreads. Defined during a page turn or riffle.
     */
    @Getter(AccessLevel.PACKAGE)
    private boolean turningForward;

    private int riffleSheetCount;

    /**
     * Copies the chapter layout for the animation timeline.
     *
     * @param chapterDepths       strictly increasing left block depths in GUI pixels, in reading order
     * @param chapterSpreadCounts a positive spread count for each chapter, in reading order
     * @throws IllegalArgumentException if the arrays have different lengths, there are no chapters, a chapter has no
     *                                  spreads, or the depths fail to increase in reading order
     */
    BookMotionSequencer(@Nonnull int[] chapterDepths,
                        @Nonnull int[] chapterSpreadCounts) {
        Validate.isTrue(chapterDepths.length > 0, "The book needs a chapter");
        Validate.isTrue(chapterDepths.length == chapterSpreadCounts.length, "Got %d chapter depths for %d chapters",
                chapterDepths.length, chapterSpreadCounts.length);
        // A forward riffle moves sheets onto the left block, so later chapters must have greater left block depth
        for (int chapterIndex = 1; chapterIndex < chapterDepths.length; chapterIndex++) {
            Validate.isTrue(chapterDepths[chapterIndex] > chapterDepths[chapterIndex - 1],
                    "Chapter %d is no deeper than the one before it", chapterIndex);
        }
        for (int spreadCount : chapterSpreadCounts) {
            Validate.isTrue(spreadCount > 0, "Every chapter needs a spread");
        }
        this.chapterDepths = chapterDepths.clone();
        this.chapterSpreadCounts = chapterSpreadCounts.clone();

        this.ribbonExtensions = new HoverLift[chapterDepths.length];
        for (int chapterIndex = 0; chapterIndex < this.ribbonExtensions.length; chapterIndex++) {
            this.ribbonExtensions[chapterIndex] = new HoverLift(RIBBON_HOVER_MILLIS);
        }
    }

    /**
     * Starts opening at now with the book fastened and the selected spread in place. Replaces any active animation
     * and resets hover reactions.
     *
     * @throws IllegalArgumentException if the book holds no such spread
     */
    void startOpening(long now, int chapterIndex, int spreadIndex) {
        this.requireSpread(chapterIndex, spreadIndex);
        this.moment = now;
        this.openChapterIndex = chapterIndex;
        this.openSpreadIndex = spreadIndex;
        this.departedChapterIndex = chapterIndex;
        this.departedSpreadIndex = spreadIndex;
        this.claspCurl.drop(now);
        for (HoverLift ribbonExtension : this.ribbonExtensions) {
            ribbonExtension.drop(now);
        }
        this.startPhase(Phase.OPENING, now, OPENING_MILLIS);
    }

    /**
     * Advances the timeline and completes animations whose end times have passed. An animation remains active at its
     * exact end time so its final state can be sampled.
     */
    void advanceTo(long now) {
        this.moment = Math.max(this.moment, now);
        while (this.isAnimating() && this.moment > this.phaseEnd()) {
            this.endPhase();
        }
    }

    /**
     * Returns whether the book can be rendered, from the start of opening through the final sample of its leaving.
     */
    boolean isVisible() {
        return this.phase != Phase.GONE;
    }

    /**
     * Returns whether an opening, page turn, riffle, or leaving is active.
     */
    boolean isAnimating() {
        return this.phase != Phase.GONE && this.phase != Phase.AT_REST;
    }

    /**
     * Returns whether the book is leaving: rewinding its opening, or playing a close.
     */
    boolean isLeaving() {
        return switch (this.phase) {
            case OPENING_REWIND, ESCAPE_CLOSE, CLASP_CLOSE, PAGE_CLICK_CLOSE -> true;
            case GONE, OPENING, AT_REST, PAGE_TURN, RIFFLE -> false;
        };
    }

    /**
     * Returns whether the book currently captures player input. The book can remain visible after releasing input. A
     * clasp close holds input through its last sample before the clasp has fastened, and a page click's close until the
     * book is gone.
     */
    boolean holdsInput() {
        return switch (this.phase) {
            case GONE, OPENING_REWIND, ESCAPE_CLOSE -> false;
            case CLASP_CLOSE -> this.phaseProgress() <= CLOSE_FASTEN.end();
            case OPENING, AT_REST, PAGE_TURN, RIFFLE, PAGE_CLICK_CLOSE -> true;
        };
    }

    /**
     * Overwrites destination with the current pose. During a page turn or riffle, the book is open and its ribbons
     * stay fully extended while a clasp curled by hover returns to fully undone.
     *
     * @throws IllegalStateException if the book is gone
     */
    void samplePose(@Nonnull BookPose destination) {
        float progress = this.phaseProgress();
        switch (this.phase) {
            case GONE -> throw new IllegalStateException("A book that is gone has no pose");
            case OPENING -> poseOpening(progress, destination);
            case OPENING_REWIND -> poseOpening(this.rewoundOpeningProgress(), destination);
            case ESCAPE_CLOSE, CLASP_CLOSE, PAGE_CLICK_CLOSE ->
                    poseClose(progress, this.claspUndoneAtCloseStart, destination);
            case AT_REST, PAGE_TURN, RIFFLE -> {
                poseAtRest(destination);
                destination.setClaspUndone(this.hoverCurledClaspUndone());
            }
        }
    }

    /**
     * The chapter index of the page displayed on the given block. During a turn or riffle, the source block shows
     * the destination spread and the receiving block keeps the previous spread through the final sample.
     */
    int shownChapterIndex(@Nonnull PageSide side) {
        return this.showsDepartedPage(side) ? this.departedChapterIndex : this.openChapterIndex;
    }

    /**
     * The displayed spread index within the chapter shown on the given block.
     */
    int shownSpreadIndex(@Nonnull PageSide side) {
        return this.showsDepartedPage(side) ? this.departedSpreadIndex : this.openSpreadIndex;
    }

    /**
     * Returns the number of sheets in the active turn or riffle, including sheets scheduled to start later.
     * Returns zero outside a turn or riffle.
     */
    int turningSheetCount() {
        return switch (this.phase) {
            case PAGE_TURN -> 1;
            case RIFFLE -> this.riffleSheetCount;
            default -> 0;
        };
    }

    /**
     * Returns a sheet's eased progress from 0 on its source block to 1 on its destination block. Riffle sheets are
     * indexed in start order, with index zero reserved for the departing page.
     *
     * @throws IndexOutOfBoundsException if no sheet with that index turns
     */
    float sheetTurnedFraction(int sheetIndex) {
        if (sheetIndex < 0 || sheetIndex >= this.turningSheetCount()) {
            throw new IndexOutOfBoundsException("No turning sheet " + sheetIndex);
        }

        if (this.phase == Phase.PAGE_TURN) {
            return easeInOut(this.phaseProgress());
        }
        long sheetStartedAt = this.phaseStartedAt + sheetIndex * RIFFLE_SHEET_STAGGER_MILLIS;
        return easeInOut(Math.clamp((float) (this.moment - sheetStartedAt) / RIFFLE_SHEET_MILLIS, 0.0F, 1.0F));
    }

    /**
     * The left block's depth in GUI pixels. During a riffle it follows the sheets from the departure chapter's depth
     * to the destination chapter's depth. Otherwise it is the open chapter's depth.
     */
    float leftBlockDepth() {
        int openDepth = this.chapterDepths[this.openChapterIndex];
        if (this.phase != Phase.RIFFLE) {
            return openDepth;
        }

        // Give each sheet the same share of the depth change so the paper transfer tracks the whole riffle.
        float turnedSum = 0.0F;
        for (int sheetIndex = 0; sheetIndex < this.riffleSheetCount; sheetIndex++) {
            turnedSum += this.sheetTurnedFraction(sheetIndex);
        }
        int departedDepth = this.chapterDepths[this.departedChapterIndex];
        return departedDepth + (openDepth - departedDepth) * (turnedSum / this.riffleSheetCount);
    }

    /**
     * Returns how many whole 1 px layers the left block holds: its depth rounded to the nearest layer, so a riffle
     * hands the paper across one layer at a time.
     */
    int leftBlockLayers() {
        // Rounding moves each layer as the sheets carrying it stand mid-turn, clear of both blocks, rather than as they
        // leave one block or land on the other
        return Math.round(this.leftBlockDepth());
    }

    /**
     * Starts a turn to another spread in the open chapter while the book is at rest. Every animation ignores the
     * request, so nothing queues.
     *
     * @return whether the turn started
     * @throws IllegalArgumentException if the book is at rest and the spread doesn't exist
     */
    boolean requestTurn(long now, int spreadIndex) {
        this.advanceTo(now);
        if (this.phase != Phase.AT_REST || spreadIndex == this.openSpreadIndex) {
            return false;
        }

        this.requireSpread(this.openChapterIndex, spreadIndex);
        this.departFor(this.openChapterIndex, spreadIndex, spreadIndex > this.openSpreadIndex);
        this.startPhase(Phase.PAGE_TURN, this.moment, PAGE_TURN_MILLIS);
        return true;
    }

    /**
     * Starts a riffle to another chapter's first spread while the book is at rest.
     *
     * @return whether the riffle started
     * @throws IllegalArgumentException if the book is at rest and the chapter index is out of range
     */
    boolean requestRiffle(long now, int chapterIndex) {
        this.advanceTo(now);
        if (this.phase != Phase.AT_REST || chapterIndex == this.openChapterIndex) {
            return false;
        }

        this.requireSpread(chapterIndex, 0);
        this.riffleSheetCount = Math.abs(chapterIndex - this.openChapterIndex) == 1
                ? RIFFLE_SHEETS_TO_AN_ADJACENT_CHAPTER
                : RIFFLE_SHEETS_PAST_A_CHAPTER;
        this.departFor(chapterIndex, 0, chapterIndex > this.openChapterIndex);
        // Keep the riffle active until the last staggered sheet reaches the destination block.
        this.startPhase(Phase.RIFFLE, this.moment,
                RIFFLE_SHEET_MILLIS + (this.riffleSheetCount - 1) * RIFFLE_SHEET_STAGGER_MILLIS);
        return true;
    }

    /**
     * Sends a visible book that isn't already leaving on its way out, releasing input immediately. An opening plays
     * backward from the moment it reached, at its own pace, so the book leaves the way it came. Any other book plays
     * the Escape close-out, a page turn or riffle in progress first snapping to its end.
     *
     * @return whether the book started leaving
     */
    boolean requestEscape(long now) {
        this.advanceTo(now);
        if (this.phase == Phase.GONE || this.isLeaving()) {
            return false;
        }

        if (this.phase == Phase.OPENING) {
            // The rewind lasts as long as the opening has run, so its first sample repeats the opening's last
            this.startPhase(Phase.OPENING_REWIND, this.moment, this.moment - this.phaseStartedAt);
            return true;
        }
        if (this.isAnimating()) {
            this.endPhase();
        }
        this.startPhase(Phase.ESCAPE_CLOSE, this.moment, CLOSE_MILLIS);
        return true;
    }

    /**
     * Starts the clasp close while the book is at rest. It plays as the Escape close-out does, but keeps input until
     * the clasp has fastened.
     *
     * @return whether the clasp close started
     */
    boolean requestClaspClose(long now) {
        return this.closeAtRest(now, Phase.CLASP_CLOSE);
    }

    /**
     * Starts the close for a click on a page while the book is at rest. It plays as the Escape close-out does, but
     * keeps input until the book is gone, so the second press of a double-click never reaches the world.
     *
     * @return whether the close started
     */
    boolean requestPageClickClose(long now) {
        return this.closeAtRest(now, Phase.PAGE_CLICK_CLOSE);
    }

    private boolean closeAtRest(long now, @Nonnull Phase close) {
        this.advanceTo(now);
        if (this.phase != Phase.AT_REST) {
            return false;
        }

        this.startPhase(close, this.moment, CLOSE_MILLIS);
        return true;
    }

    /**
     * Selects the clasp as the hover target.
     */
    void hoverClasp(long now) {
        this.advanceTo(now);
        this.liftOnly(this.claspCurl);
    }

    /**
     * Extends the chapter's ribbon while the book is at rest.
     *
     * @param chapterIndex the index of a chapter whose ribbon supports hover
     * @throws IndexOutOfBoundsException if chapterIndex is outside the chapter indexes
     */
    void hoverRibbon(long now, int chapterIndex) {
        this.advanceTo(now);
        this.liftOnly(this.ribbonExtensions[chapterIndex]);
    }

    /**
     * Clears the hover target so the clasp and ribbons return to their resting positions.
     */
    void clearHover(long now) {
        this.advanceTo(now);
        this.liftOnly(null);
    }

    /**
     * The clasp's hover curl fraction, from 0 at rest to 1 at the hover limit.
     */
    float claspCurl() {
        return this.claspCurl.liftAt(this.moment);
    }

    /**
     * The ribbon's hover extension fraction, from 0 at its tucked resting length to 1 at full length.
     *
     * @throws IndexOutOfBoundsException if the book holds no such chapter
     */
    float ribbonExtension(int chapterIndex) {
        return this.ribbonExtensions[chapterIndex].liftAt(this.moment);
    }

    private long phaseEnd() {
        return this.phaseStartedAt + this.phaseLength;
    }

    private float phaseProgress() {
        // A rewind from the opening's first moment lasts no time at all, and is over at its only sample
        if (!this.isAnimating() || this.phaseLength == 0L) {
            return 1.0F;
        }
        return Math.clamp((float) (this.moment - this.phaseStartedAt) / this.phaseLength, 0.0F, 1.0F);
    }

    /**
     * The opening's progress that the rewind has wound back to.
     */
    private float rewoundOpeningProgress() {
        long rewound = Math.min(this.moment - this.phaseStartedAt, this.phaseLength);
        return (float) (this.phaseLength - rewound) / OPENING_MILLIS;
    }

    private void startPhase(@Nonnull Phase startedPhase, long startedAt, long length) {
        this.phase = startedPhase;
        this.phaseStartedAt = startedAt;
        this.phaseLength = length;
        if (startedPhase == Phase.ESCAPE_CLOSE
                || startedPhase == Phase.CLASP_CLOSE
                || startedPhase == Phase.PAGE_CLICK_CLOSE) {
            // The close carries on from a curled strap, so the curl must not fall back as the close begins
            this.claspUndoneAtCloseStart = this.hoverCurledClaspUndone();
            this.claspCurl.drop(this.moment);
        }
        this.liftOnly(null);
    }

    private void endPhase() {
        switch (this.phase) {
            case OPENING, RIFFLE, PAGE_TURN -> this.settleAtRest();
            case OPENING_REWIND, ESCAPE_CLOSE, CLASP_CLOSE, PAGE_CLICK_CLOSE -> this.phase = Phase.GONE;
            case GONE, AT_REST -> {
            }
        }
    }

    private void settleAtRest() {
        this.phase = Phase.AT_REST;
        this.departedChapterIndex = this.openChapterIndex;
        this.departedSpreadIndex = this.openSpreadIndex;
    }

    private void departFor(int chapterIndex, int spreadIndex, boolean forward) {
        this.departedChapterIndex = this.openChapterIndex;
        this.departedSpreadIndex = this.openSpreadIndex;
        this.openChapterIndex = chapterIndex;
        this.openSpreadIndex = spreadIndex;
        this.turningForward = forward;
    }

    private boolean showsDepartedPage(@Nonnull PageSide side) {
        if (this.phase != Phase.PAGE_TURN && this.phase != Phase.RIFFLE) {
            return false;
        }
        // The receiving block keeps its previous page underneath the approaching sheets.
        PageSide reachedSide = this.turningForward ? PageSide.LEFT : PageSide.RIGHT;
        return side == reachedSide;
    }

    /**
     * Moves the selected hover reaction toward full strength only at rest. All other reactions return to zero.
     * A null target returns every reaction to zero.
     */
    private void liftOnly(@Nullable HoverLift raised) {
        boolean atRest = this.phase == Phase.AT_REST;
        this.claspCurl.moveToward(atRest && this.claspCurl == raised, this.moment);
        for (HoverLift ribbonExtension : this.ribbonExtensions) {
            ribbonExtension.moveToward(atRest && ribbonExtension == raised, this.moment);
        }
    }

    private void requireSpread(int chapterIndex, int spreadIndex) {
        Validate.isTrue(chapterIndex >= 0 && chapterIndex < this.chapterSpreadCounts.length,
                "The book holds no chapter %d", chapterIndex);
        Validate.isTrue(spreadIndex >= 0 && spreadIndex < this.chapterSpreadCounts[chapterIndex],
                "Chapter %d holds no spread %d", chapterIndex, spreadIndex);
    }

    private float hoverCurledClaspUndone() {
        return 1.0F - (1.0F - CLASP_HOVER_UNDONE) * this.claspCurl.liftAt(this.moment);
    }

    private static void poseAtRest(@Nonnull BookPose pose) {
        pose.setOpenness(1.0F)
                .setClaspUndone(1.0F)
                .setRibbonsOut(1.0F)
                .setPresence(1.0F)
                .setRise(0.0F)
                .setExtraTiltDegrees(0.0F)
                .setRollDegrees(0.0F)
                .setRecentering(1.0F);
    }

    private static void poseOpening(float progress, @Nonnull BookPose pose) {
        // Share the rise span with the backdrop fade so the book arrives as the backdrop reaches full strength.
        float riseProgress = OPENING_RISE.progressThrough(progress);
        // Share the cover's eased progress with recentering so the rotation center follows the opening.
        float cover = easeInOut(OPENING_COVER.progressThrough(progress));
        float settleProgress = OPENING_SETTLE.progressThrough(progress);
        // A half sine wave gives one overshoot. The decreasing amplitude softens its return to resting pitch.
        float settleSwing = (float) (ARRIVAL_SETTLE_DEGREES * Math.sin(Math.PI * settleProgress)
                * (1.0F - settleProgress));
        pose.setOpenness(cover)
                .setClaspUndone(easeInOut(OPENING_UNCLASP.progressThrough(progress)))
                .setRibbonsOut(easeOut(OPENING_RIBBONS_OUT.progressThrough(progress)))
                .setPresence(riseProgress)
                .setRise(-OFFSCREEN_DISTANCE_BELOW_REST * (1.0F - easeOut(riseProgress)))
                .setExtraTiltDegrees(ARRIVAL_EXTRA_TILT_DEGREES
                        * (1.0F - easeOut(OPENING_STRAIGHTEN.progressThrough(progress))) - settleSwing)
                .setRollDegrees(ARRIVAL_ROLL_DEGREES * (1.0F - easeOut(OPENING_ROLL.progressThrough(progress))))
                .setRecentering(cover);
    }

    private static void poseClose(float progress, float claspUndoneAtStart, @Nonnull BookPose pose) {
        float shut = easeInOut(CLOSE_SHUT.progressThrough(progress));
        pose.setOpenness(1.0F - shut)
                .setClaspUndone(fastenedFrom(claspUndoneAtStart,
                        1.0F - easeInOut(CLOSE_FASTEN.progressThrough(progress))))
                .setRibbonsOut(1.0F - easeOut(CLOSE_RIBBONS_IN.progressThrough(progress)))
                .setRecentering(1.0F - shut);
        poseDrop(CLOSE_DROP.progressThrough(progress), pose);
    }

    /**
     * Maps a fastening that runs from fully undone to fastened onto one that starts from a curled strap. The hook
     * keeps clearing the back board at the same moment, and the strap holds the curl until the fastening starts.
     *
     * @param undoneAtStart the clasp undone fraction the close started from, at least the hook-clear fraction
     * @param fullyUndone   the fastening's clasp undone fraction as if it started from 1
     */
    private static float fastenedFrom(float undoneAtStart, float fullyUndone) {
        float hookClear = BookPose.CLASP_HOOK_CLEAR_AT;
        if (fullyUndone <= hookClear) {
            return fullyUndone;
        }
        return hookClear + (fullyUndone - hookClear) * (undoneAtStart - hookClear) / (1.0F - hookClear);
    }

    /**
     * Samples the book's placement and backdrop opacity during the drop.
     *
     * @param dropProgress from 0 at the resting position to 1 at the lowest position with the backdrop fully faded
     */
    private static void poseDrop(float dropProgress, @Nonnull BookPose pose) {
        float fall = easeIn(dropProgress);
        pose.setPresence(1.0F - dropProgress)
                .setRise(-OFFSCREEN_DISTANCE_BELOW_REST * fall)
                .setExtraTiltDegrees(DROP_EXTRA_TILT_DEGREES * fall)
                .setRollDegrees(DROP_ROLL_DEGREES * dropProgress);
    }

    private static float easeOut(float t) {
        float remaining = 1.0F - t;
        return 1.0F - remaining * remaining * remaining;
    }

    private static float easeIn(float t) {
        return t * t * t;
    }

    private static float easeInOut(float t) {
        if (t < 0.5F) {
            return 4.0F * t * t * t;
        }
        float remaining = 2.0F - 2.0F * t;
        return 1.0F - remaining * remaining * remaining / 2.0F;
    }

    /**
     * Returns the progress at which ease-in-out reaches the eased value, the inverse of easeInOut.
     */
    private static float inverseEaseInOut(float easedValue) {
        if (easedValue < 0.5F) {
            return (float) Math.cbrt(easedValue / 4.0);
        }
        return (float) (1.0 - Math.cbrt(2.0 * (1.0 - easedValue)) / 2.0);
    }

    /**
     * An interval on the animation timeline, measured as fractions of the full duration.
     */
    record Span(float start, float end) {

        /**
         * @throws IllegalArgumentException if the endpoints are outside the range from 0 to 1 or start is at or after end
         */
        Span {
            Validate.isTrue(start >= 0.0F && start < end && end <= 1.0F, "A span must lie within 0..1, got %s..%s",
                    start, end);
        }

        /**
         * Returns the span of the given length whose ease-in-out reaches the eased value at the given moment.
         *
         * @throws IllegalArgumentException if that span reaches outside the timeline
         */
        static Span ofLengthEasedInOutReaching(float length, float easedValue, float moment) {
            float start = moment - length * inverseEaseInOut(easedValue);
            return new Span(start, start + length);
        }

        /**
         * Maps overall animation progress to progress within the span. Returns 0 at or before the start and 1 at or
         * after the end.
         */
        float progressThrough(float animationProgress) {
            return Math.clamp((animationProgress - this.start) / (this.end - this.start), 0.0F, 1.0F);
        }

        /**
         * Returns the overall animation progress at which the span's ease-in-out reaches the eased value.
         */
        float momentEasedInOutReaches(float easedValue) {
            return this.start + (this.end - this.start) * inverseEaseInOut(easedValue);
        }

    }

    private enum Phase {

        GONE,
        OPENING,
        AT_REST,
        PAGE_TURN,
        RIFFLE,
        OPENING_REWIND,
        ESCAPE_CLOSE,
        CLASP_CLOSE,
        PAGE_CLICK_CLOSE

    }

    /**
     * A hover reaction fraction that changes at a constant rate in either direction.
     */
    private static final class HoverLift {

        private final long lengthMillis;
        private float liftAtChange;
        private long changedAt;
        private boolean raised;

        private HoverLift(long lengthMillis) {
            this.lengthMillis = lengthMillis;
        }

        float liftAt(long moment) {
            float travelled = Math.max(0.0F, (float) (moment - this.changedAt) / this.lengthMillis);
            return Math.clamp(this.raised ? this.liftAtChange + travelled : this.liftAtChange - travelled, 0.0F,
                    1.0F);
        }

        void moveToward(boolean raise, long moment) {
            if (raise == this.raised) {
                return;
            }
            // Sample before reversing so rapid hover changes stay continuous
            this.liftAtChange = this.liftAt(moment);
            this.changedAt = moment;
            this.raised = raise;
        }

        /**
         * Resets the hover fraction and its target to zero immediately.
         */
        void drop(long moment) {
            this.liftAtChange = 0.0F;
            this.changedAt = moment;
            this.raised = false;
        }

    }

}
