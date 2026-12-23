package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookMotionSequencerTest {

    /**
     * Increasing left block depths for the test chapters.
     */
    private static final int[] CHAPTER_DEPTHS = {BookFrames.PAPER_DEPTH / 6, BookFrames.PAPER_DEPTH / 3,
            BookFrames.PAPER_DEPTH / 2, BookFrames.PAPER_DEPTH * 3 / 4};
    private static final int[] CHAPTER_SPREAD_COUNTS = {1, 3, 1, 1};
    private static final int FIRST_CHAPTER = 0;
    private static final int SECOND_CHAPTER = 1;
    private static final int THIRD_CHAPTER = 2;
    private static final int LAST_CHAPTER = 3;
    private static final int FIRST_SPREAD = 0;
    private static final int SECOND_SPREAD = 1;
    private static final int THIRD_SPREAD = 2;

    /**
     * When each test's book starts to open, and the first moment it rests open.
     */
    private static final long OPENED_AT = 1_000L;
    private static final long AT_REST = OPENED_AT + BookMotionSequencer.OPENING_MILLIS + 1L;

    private static final float VALUE_TOLERANCE = 1.0e-4F;

    @Test
    void opening_startsShutFastenedAndOutOfSightBelow() {
        // Act
        BookPose pose = poseAt(openedAt(SECOND_CHAPTER, FIRST_SPREAD), OPENED_AT);

        // Assert: an opening that starts open, unfastened, in place, or present pops the book into view rather than
        // bringing it
        assertArrived(pose);
    }

    @Test
    void opening_endsExactlyAtRest_andIsOverPastItsEnd() {
        // Arrange
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        long end = OPENED_AT + BookMotionSequencer.OPENING_MILLIS;

        // Act
        BookPose atEnd = poseAt(motion, end);

        // Assert: a settle that doesn't damp out, or a value short of its rest, leaves the resting book tilted or ajar
        assertAtRest(atEnd);
        assertTrue(motion.isAnimating(), "The opening is over before its end moment");
        motion.advanceTo(end + 1L);
        assertFalse(motion.isAnimating(), "The opening runs past its end");
        assertTrue(motion.holdsInput(), "The open book gives input back");
    }

    @Test
    void opening_holdsEachValueAtItsArrival_untilItsSpanStarts() {
        // Act
        BookPose beforeCover = openingPoseAt(atOrBefore(BookMotionSequencer.OPENING_COVER.start()));
        BookPose beforeUnclasp = openingPoseAt(atOrBefore(BookMotionSequencer.OPENING_UNCLASP.start()));
        BookPose beforeRibbons = openingPoseAt(atOrBefore(BookMotionSequencer.OPENING_RIBBONS_OUT.start()));

        // Assert: a value moving before its span starts swings the cover, strap, or ribbons out early
        assertEquals(0.0F, beforeCover.getOpenness(), VALUE_TOLERANCE);
        assertEquals(0.0F, beforeCover.getRecentering(), VALUE_TOLERANCE);
        assertEquals(0.0F, beforeUnclasp.getClaspUndone(), VALUE_TOLERANCE);
        assertEquals(0.0F, beforeRibbons.getRibbonsOut(), VALUE_TOLERANCE);
    }

    @Test
    void opening_bringsEachValueToRest_byTheEndOfItsSpan() {
        // Act
        BookPose risen = openingPoseAt(atOrAfter(BookMotionSequencer.OPENING_RISE.end()));
        BookPose unclasped = openingPoseAt(atOrAfter(BookMotionSequencer.OPENING_UNCLASP.end()));
        BookPose unrolled = openingPoseAt(atOrAfter(BookMotionSequencer.OPENING_ROLL.end()));
        BookPose coverOpen = openingPoseAt(atOrAfter(BookMotionSequencer.OPENING_COVER.end()));

        // Assert: a value eased past its span, or short of its rest at the span's end, jumps when the span hands over
        assertEquals(0.0F, risen.getRise(), VALUE_TOLERANCE);
        assertEquals(1.0F, risen.getPresence(), VALUE_TOLERANCE);
        assertEquals(1.0F, unclasped.getClaspUndone(), VALUE_TOLERANCE);
        assertEquals(0.0F, unrolled.getRollDegrees(), VALUE_TOLERANCE);
        assertEquals(1.0F, coverOpen.getOpenness(), VALUE_TOLERANCE);
        assertEquals(1.0F, coverOpen.getRecentering(), VALUE_TOLERANCE);
    }

    @Test
    void everyOpeningAndLeaving_keepsTheCoverShut_whileTheHookReachesUnderTheBackBoard() {
        for (Timeline timeline : Timeline.values()) {
            // Arrange
            BookMotionSequencer motion = timeline.start();

            for (long elapsed = 0L; elapsed <= timeline.length(); elapsed++) {
                // Act
                BookPose pose = poseAt(motion, timeline.startedAt() + elapsed);

                // Assert: a cover turning while the hook still reaches under the back board drags it through the board
                if (pose.getOpenness() > 0.0F) {
                    assertTrue(pose.getClaspUndone() >= BookPose.CLASP_HOOK_CLEAR_AT,
                            timeline + " at " + elapsed + " ms");
                }
            }
        }
    }

    @Test
    void opening_opensTheCover_whileTheStrapStillSwingsOut() {
        // Act
        boolean overlapping = anyMomentOf(Timeline.OPENING,
                pose -> pose.getOpenness() > 0.0F && pose.getClaspUndone() < 1.0F);

        // Assert: a cover that waits for the strap to finish lets the clasp play mostly before it
        assertTrue(overlapping);
    }

    @Test
    void closes_swingTheStrapOverWhileTheCoverStillShuts() {
        for (Timeline timeline : List.of(Timeline.ESCAPE_CLOSE, Timeline.CLASP_CLOSE, Timeline.PAGE_CLICK_CLOSE)) {
            // Act
            boolean strapWithCover = anyMomentOf(timeline,
                    pose -> pose.getOpenness() > 0.0F && pose.getClaspUndone() < 1.0F);

            // Assert: a strap waiting for the cover plays the close one part after another and keeps the player from
            // the game for longer
            assertTrue(strapWithCover, timeline + " swings the strap only once the cover has shut");
        }
    }

    @Test
    void everyOpeningAndLeaving_keepsTheRibbonsIn_whileTheBookIsShut() {
        for (Timeline timeline : Timeline.values()) {
            BookMotionSequencer motion = timeline.start();
            for (long elapsed = 0L; elapsed <= timeline.length(); elapsed++) {
                // Act
                BookPose pose = poseAt(motion, timeline.startedAt() + elapsed);

                // Assert: a ribbon standing out of a shut book shows past its covers
                if (pose.getOpenness() == 0.0F) {
                    assertEquals(0.0F, pose.getRibbonsOut(), VALUE_TOLERANCE, timeline + " at " + elapsed + " ms");
                }
            }
        }
    }

    @Test
    void escape_givesInputBackAtOnce_andTheBookIsGoneAfterTheCloseOut() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        long end = AT_REST + BookMotionSequencer.CLOSE_MILLIS;

        // Act
        boolean honored = motion.requestEscape(AT_REST);

        // Assert: input held through the close-out keeps the player waiting, and a book that never goes stays drawn
        assertTrue(honored);
        assertFalse(motion.holdsInput(), "The book holds input through its close-out");
        assertTrue(motion.isLeaving());
        motion.advanceTo(end);
        assertTrue(motion.isVisible(), "The book is gone before its close-out ends");
        motion.advanceTo(end + 1L);
        assertFalse(motion.isVisible(), "The book outlives its close-out");
    }

    @Test
    void escapeClose_shutsFastensAndDropsOutOfSight_byTheEndOfEachSpan() {
        // Act
        BookPose shut = escapeClosePoseAt(atOrAfter(BookMotionSequencer.CLOSE_SHUT.end(),
                BookMotionSequencer.CLOSE_MILLIS));
        BookPose ribbonsIn = escapeClosePoseAt(atOrAfter(BookMotionSequencer.CLOSE_RIBBONS_IN.end(),
                BookMotionSequencer.CLOSE_MILLIS));
        BookPose fastened = escapeClosePoseAt(atOrAfter(BookMotionSequencer.CLOSE_FASTEN.end(),
                BookMotionSequencer.CLOSE_MILLIS));
        BookPose beforeTheDrop = escapeClosePoseAt(atOrBefore(BookMotionSequencer.CLOSE_DROP.start(),
                BookMotionSequencer.CLOSE_MILLIS));
        BookPose dropped = escapeClosePoseAt(BookMotionSequencer.CLOSE_MILLIS);

        // Assert: a book still ajar, unfastened, or in sight at the end of a span pops into its next state
        assertEquals(0.0F, shut.getOpenness(), VALUE_TOLERANCE);
        assertEquals(0.0F, shut.getRecentering(), VALUE_TOLERANCE);
        assertEquals(0.0F, ribbonsIn.getRibbonsOut(), VALUE_TOLERANCE);
        assertEquals(0.0F, fastened.getClaspUndone(), VALUE_TOLERANCE);
        assertEquals(0.0F, beforeTheDrop.getRise(), VALUE_TOLERANCE);
        assertEquals(1.0F, beforeTheDrop.getPresence(), VALUE_TOLERANCE);
        assertDroppedOutOfSight(dropped);
    }

    @Test
    void clickedCloses_moveExactlyAsTheEscapeCloseOutDoes() {
        for (Timeline clicked : List.of(Timeline.CLASP_CLOSE, Timeline.PAGE_CLICK_CLOSE)) {
            // Arrange
            BookMotionSequencer escaping = Timeline.ESCAPE_CLOSE.start();
            BookMotionSequencer closing = clicked.start();

            for (long elapsed = 0L; elapsed <= BookMotionSequencer.CLOSE_MILLIS; elapsed++) {
                // Act
                BookPose escapePose = poseAt(escaping, AT_REST + elapsed);
                BookPose closingPose = poseAt(closing, AT_REST + elapsed);

                // Assert: a clicked close with a choreography of its own leaves the book differently for the same close
                assertSamePose(escapePose, closingPose, clicked + " at " + elapsed + " ms");
            }
            closing.advanceTo(AT_REST + BookMotionSequencer.CLOSE_MILLIS + 1L);
            assertFalse(closing.isVisible(), clicked + " outlives the Escape close-out");
        }
    }

    @Test
    void claspClose_holdsInputUntilTheClaspHasFastened_thenGivesItBack() {
        // Arrange: the last moment the fastening span still runs, and the first past it
        BookMotionSequencer motion = Timeline.CLASP_CLOSE.start();
        long lastFastening = AT_REST + atOrBefore(BookMotionSequencer.CLOSE_FASTEN.end(),
                BookMotionSequencer.CLOSE_MILLIS);
        long firstFastened = lastFastening + 1L;

        // Act
        motion.advanceTo(lastFastening);
        boolean heldWhileFastening = motion.holdsInput();
        BookPose fastened = poseAt(motion, firstFastened);

        // Assert: input given back before the clasp has fastened ends the click mid-gesture, and input kept once it
        // has keeps the player from the game for the drop
        assertTrue(heldWhileFastening, "Input returns before the clasp has fastened");
        assertEquals(0.0F, fastened.getClaspUndone(), VALUE_TOLERANCE);
        assertFalse(motion.holdsInput(), "The fastened book still holds input");
        assertTrue(motion.isLeaving());
    }

    @Test
    void pageClickClose_holdsInputUntilTheBookIsGone() {
        // Arrange
        BookMotionSequencer motion = Timeline.PAGE_CLICK_CLOSE.start();
        long end = AT_REST + BookMotionSequencer.CLOSE_MILLIS;

        for (long moment = AT_REST; moment <= end; moment++) {
            // Act
            motion.advanceTo(moment);

            // Assert: input given back while the book still drops lets a double-click's second press hit the villager
            assertTrue(motion.holdsInput(), "Input returns " + (end - moment) + " ms before the book is gone");
            assertTrue(motion.isLeaving());
        }
        motion.advanceTo(end + 1L);
        assertFalse(motion.holdsInput(), "The book holds input once it is gone");
        assertFalse(motion.isVisible(), "The book outlives its close");
    }

    @Test
    void pageClickClose_startsOnlyAtRest() {
        // Arrange
        BookMotionSequencer turning = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        turning.requestTurn(AT_REST, SECOND_SPREAD);
        BookMotionSequencer closing = Timeline.PAGE_CLICK_CLOSE.start();
        long midClose = AT_REST + BookMotionSequencer.CLOSE_MILLIS / 2;

        // Act
        boolean closedMidTurn = turning.requestPageClickClose(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2);
        boolean closedAgain = closing.requestPageClickClose(midClose);
        closing.advanceTo(AT_REST + BookMotionSequencer.CLOSE_MILLIS + 1L);

        // Assert: a second click that restarts the close plays the book's leaving twice and holds input for longer
        assertFalse(closedMidTurn);
        assertFalse(turning.isLeaving());
        assertFalse(closedAgain);
        assertFalse(closing.isVisible(), "The second click moved the close's end");
    }

    @Test
    void pageTurn_showsTheNewPageUnderTheSheetAtOnce_andTheOtherOnceTheSheetLands() {
        // Arrange
        BookMotionSequencer forward = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        BookMotionSequencer backward = atRest(SECOND_CHAPTER, THIRD_SPREAD);
        long end = AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS;

        // Act
        forward.requestTurn(AT_REST, SECOND_SPREAD);
        backward.requestTurn(AT_REST, SECOND_SPREAD);

        // Assert: a block that changes its page too early shows the new page through the turning sheet, and one too
        // late shows the old page beside the landed sheet
        assertTrue(forward.isTurningForward());
        assertFalse(backward.isTurningForward());
        for (long moment : new long[]{AT_REST, end}) {
            forward.advanceTo(moment);
            backward.advanceTo(moment);
            assertEquals(SECOND_SPREAD, forward.shownSpreadIndex(PageSide.RIGHT), "At " + moment);
            assertEquals(FIRST_SPREAD, forward.shownSpreadIndex(PageSide.LEFT), "At " + moment);
            assertEquals(SECOND_SPREAD, backward.shownSpreadIndex(PageSide.LEFT), "At " + moment);
            assertEquals(THIRD_SPREAD, backward.shownSpreadIndex(PageSide.RIGHT), "At " + moment);
        }
        for (BookMotionSequencer motion : List.of(forward, backward)) {
            motion.advanceTo(end + 1L);
            assertEquals(SECOND_SPREAD, motion.shownSpreadIndex(PageSide.LEFT));
            assertEquals(SECOND_SPREAD, motion.shownSpreadIndex(PageSide.RIGHT));
        }
    }

    @Test
    void pageTurn_carriesItsSheetFromTheBlockItLeavesToTheOther() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestTurn(AT_REST, SECOND_SPREAD);
        float lastTurned = 0.0F;

        for (long elapsed = 0L; elapsed <= BookMotionSequencer.PAGE_TURN_MILLIS; elapsed++) {
            // Act
            motion.advanceTo(AT_REST + elapsed);
            float turned = motion.sheetTurnedFraction(0);

            // Assert: a sheet starting off its block, turning back on itself, or short of the other block jumps
            assertEquals(1, motion.turningSheetCount());
            assertTrue(turned >= lastTurned, "The sheet turns back at " + elapsed + " ms");
            if (elapsed == 0L) {
                assertEquals(0.0F, turned, VALUE_TOLERANCE);
            }
            lastTurned = turned;
        }
        assertEquals(1.0F, lastTurned, VALUE_TOLERANCE);
    }

    @Test
    void turnRequestedDuringATurn_isRefused_andTheTurnLandsWhereItWasGoing() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestTurn(AT_REST, SECOND_SPREAD);
        long landing = AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS;

        // Act
        boolean toAnotherSpread = motion.requestTurn(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2, THIRD_SPREAD);
        boolean backToTheSource = motion.requestTurn(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2, FIRST_SPREAD);

        // Assert: a request that queues, or redirects the sheet in flight, moves the book somewhere the player
        // didn't wait for
        assertFalse(toAnotherSpread);
        assertFalse(backToTheSource);
        motion.advanceTo(landing + 1L);
        assertFalse(motion.isAnimating(), "A refused turn started another once the first landed");
        assertEquals(SECOND_SPREAD, motion.getOpenSpreadIndex());
    }

    @Test
    void turnRequestedDuringARiffle_isRefused_andTheRiffleLandsWhereItWasGoing() {
        // Arrange
        BookMotionSequencer motion = riffledAtRest(FIRST_CHAPTER, LAST_CHAPTER);
        long length = riffleLength(BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER);

        // Act
        boolean turned = motion.requestTurn(AT_REST + length / 2, SECOND_SPREAD);

        // Assert
        assertFalse(turned);
        motion.advanceTo(AT_REST + length + 1L);
        assertFalse(motion.isAnimating(), "A refused turn started once the riffle landed");
        assertEquals(LAST_CHAPTER, motion.getOpenChapterIndex());
        assertEquals(FIRST_SPREAD, motion.getOpenSpreadIndex());
    }

    @Test
    void riffleRequestedDuringATurn_isIgnored() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestTurn(AT_REST, SECOND_SPREAD);

        // Act
        boolean started = motion.requestRiffle(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2, LAST_CHAPTER);

        // Assert: a riffle started mid-turn tears the turning sheet away
        assertFalse(started);
        motion.advanceTo(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS + 1L);
        assertFalse(motion.isAnimating());
        assertEquals(SECOND_CHAPTER, motion.getOpenChapterIndex());
        assertEquals(SECOND_SPREAD, motion.getOpenSpreadIndex());
    }

    @Test
    void requestsDuringTheOpening_areIgnored() {
        // Arrange
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        long midOpening = OPENED_AT + BookMotionSequencer.OPENING_MILLIS / 2;

        // Act
        boolean turned = motion.requestTurn(midOpening, SECOND_SPREAD);
        boolean riffled = motion.requestRiffle(midOpening, LAST_CHAPTER);
        boolean clasped = motion.requestClaspClose(midOpening);

        // Assert: a click landing on a book still arriving acts on parts that are not yet targets
        assertFalse(turned);
        assertFalse(riffled);
        assertFalse(clasped);
        motion.advanceTo(AT_REST);
        assertFalse(motion.isAnimating());
        assertEquals(FIRST_SPREAD, motion.getOpenSpreadIndex());
    }

    @Test
    void riffle_turnsMoreSheetsPastAnAdjacentChapter_eachStartingAStaggerAfterTheLast() {
        // Arrange
        int[][] riffles = {{FIRST_CHAPTER, SECOND_CHAPTER}, {THIRD_CHAPTER, SECOND_CHAPTER},
                {FIRST_CHAPTER, THIRD_CHAPTER}, {FIRST_CHAPTER, LAST_CHAPTER}, {LAST_CHAPTER, SECOND_CHAPTER}};
        for (int[] fromTo : riffles) {
            // Arrange
            int fromChapter = fromTo[0];
            int toChapter = fromTo[1];
            int sheetCount = Math.abs(toChapter - fromChapter) == 1
                    ? BookMotionSequencer.RIFFLE_SHEETS_TO_AN_ADJACENT_CHAPTER
                    : BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER;
            long length = riffleLength(sheetCount);

            for (int sheetIndex = 0; sheetIndex < sheetCount; sheetIndex++) {
                long sheetStart = AT_REST + sheetIndex * BookMotionSequencer.RIFFLE_SHEET_STAGGER_MILLIS;
                BookMotionSequencer starting = riffledAtRest(fromChapter, toChapter);
                BookMotionSequencer landing = riffledAtRest(fromChapter, toChapter);

                // Act
                starting.advanceTo(sheetStart);
                landing.advanceTo(sheetStart + BookMotionSequencer.RIFFLE_SHEET_MILLIS);

                // Assert
                String message = "Sheet " + sheetIndex + " from chapter " + fromChapter + " to " + toChapter;
                // More sheets distinguish a far riffle from an adjacent one
                assertEquals(sheetCount, starting.turningSheetCount(), message);
                // A shorter interval between starts can make separate sheets read as one
                assertEquals(0.0F, starting.sheetTurnedFraction(sheetIndex), VALUE_TOLERANCE, message);
                assertEquals(1.0F, landing.sheetTurnedFraction(sheetIndex), VALUE_TOLERANCE, message);
            }
            BookMotionSequencer motion = riffledAtRest(fromChapter, toChapter);
            motion.advanceTo(AT_REST + length);
            assertTrue(motion.isAnimating(), "The riffle ends before its last sheet lands");
            motion.advanceTo(AT_REST + length + 1L);
            assertFalse(motion.isAnimating(), "The riffle runs past its last sheet's landing");
        }
    }

    @Test
    void riffle_landsAtTheNewChaptersFirstSpread_carryingTheLeftBlocksDepthAcross() {
        // The way back lands in the chapter of several spreads, where a landing on another spread would show
        for (int[] fromTo : new int[][]{{FIRST_CHAPTER, LAST_CHAPTER}, {LAST_CHAPTER, SECOND_CHAPTER}}) {
            // Arrange
            int fromChapter = fromTo[0];
            int toChapter = fromTo[1];
            BookMotionSequencer motion = riffledAtRest(fromChapter, toChapter);
            long length = riffleLength(BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER);
            String message = "From chapter " + fromChapter + " to " + toChapter;

            // Act and assert: a block changing its page too early or too late shows the wrong chapter beside the
            // sheets, and a depth that jumps rather than following the sheets moves the gutter in one step
            assertEquals(CHAPTER_DEPTHS[fromChapter], motion.leftBlockDepth(), VALUE_TOLERANCE, message);
            PageSide receivingSide = toChapter > fromChapter ? PageSide.LEFT : PageSide.RIGHT;
            PageSide leavingSide = toChapter > fromChapter ? PageSide.RIGHT : PageSide.LEFT;
            assertEquals(fromChapter, motion.shownChapterIndex(receivingSide), message);
            assertEquals(toChapter, motion.shownChapterIndex(leavingSide), message);
            motion.advanceTo(AT_REST + length / 2);
            float midDepth = motion.leftBlockDepth();
            float shallower = Math.min(CHAPTER_DEPTHS[fromChapter], CHAPTER_DEPTHS[toChapter]);
            float deeper = Math.max(CHAPTER_DEPTHS[fromChapter], CHAPTER_DEPTHS[toChapter]);
            assertTrue(midDepth > shallower && midDepth < deeper, message + ": mid-riffle depth " + midDepth);
            motion.advanceTo(AT_REST + length);
            assertEquals(CHAPTER_DEPTHS[toChapter], motion.leftBlockDepth(), VALUE_TOLERANCE, message);
            motion.advanceTo(AT_REST + length + 1L);
            assertEquals(toChapter, motion.shownChapterIndex(receivingSide), message);
            assertEquals(FIRST_SPREAD, motion.getOpenSpreadIndex(), message);
        }
    }

    @Test
    void riffle_handsTheLeftBlocksLayersAcrossOneAtATime() {
        for (int[] fromTo : new int[][]{{FIRST_CHAPTER, LAST_CHAPTER}, {LAST_CHAPTER, FIRST_CHAPTER}}) {
            // Arrange
            int fromChapter = fromTo[0];
            int toChapter = fromTo[1];
            BookMotionSequencer motion = riffledAtRest(fromChapter, toChapter);
            long length = riffleLength(BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER);
            int step = Integer.signum(CHAPTER_DEPTHS[toChapter] - CHAPTER_DEPTHS[fromChapter]);
            int lastLayers = motion.leftBlockLayers();
            String message = "From chapter " + fromChapter + " to " + toChapter;
            assertEquals(CHAPTER_DEPTHS[fromChapter], lastLayers, message);

            for (long elapsed = 1L; elapsed <= length; elapsed++) {
                // Act
                motion.advanceTo(AT_REST + elapsed);
                int layers = motion.leftBlockLayers();

                // Assert: layers moving against the riffle, or several at once, pump the paper or jump the gutter
                int change = layers - lastLayers;
                assertTrue(change == 0 || change == step, message + " at " + elapsed + " ms");
                lastLayers = layers;
            }
            assertEquals(CHAPTER_DEPTHS[toChapter], lastLayers, message);
        }
    }

    @Test
    void riffle_keepsTheRibbonsOut_withTheChapterItReachesOpen_fromItsFirstMoment() {
        // Leave the last spread of a multi-spread chapter to exercise a riffle that changes both indices
        int[][] riffles = {{SECOND_CHAPTER, THIRD_CHAPTER}, {LAST_CHAPTER, FIRST_CHAPTER}};
        for (int[] fromTo : riffles) {
            // Arrange
            int fromChapter = fromTo[0];
            int toChapter = fromTo[1];
            BookMotionSequencer motion = atRest(fromChapter, CHAPTER_SPREAD_COUNTS[fromChapter] - 1);
            assertTrue(motion.requestRiffle(AT_REST, toChapter), "The riffle didn't start");
            int sheetCount = Math.abs(toChapter - fromChapter) == 1
                    ? BookMotionSequencer.RIFFLE_SHEETS_TO_AN_ADJACENT_CHAPTER
                    : BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER;
            long length = riffleLength(sheetCount);

            for (long elapsed = 0L; elapsed <= length; elapsed++) {
                // Act
                BookPose pose = poseAt(motion, AT_REST + elapsed);

                // Assert: a tuck would hide the clicked ribbon, while delaying the chapter switch would keep the old
                // one red
                String message = "From chapter " + fromChapter + " to " + toChapter + " at " + elapsed + " ms";
                assertEquals(1.0F, pose.getRibbonsOut(), VALUE_TOLERANCE, message);
                assertEquals(toChapter, motion.getOpenChapterIndex(), message);
            }
        }
    }

    @Test
    void pageTurn_leavesTheRibbonsOut_andTheChapterOpen() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        assertTrue(motion.requestTurn(AT_REST, SECOND_SPREAD), "The turn didn't start");

        for (long elapsed = 0L; elapsed <= BookMotionSequencer.PAGE_TURN_MILLIS; elapsed++) {
            // Act
            BookPose pose = poseAt(motion, AT_REST + elapsed);

            // Assert: tucking the ribbons or switching chapters would make a turn look like a chapter change
            String message = "At " + elapsed + " ms";
            assertEquals(1.0F, pose.getRibbonsOut(), VALUE_TOLERANCE, message);
            assertEquals(SECOND_CHAPTER, motion.getOpenChapterIndex(), message);
        }
    }

    @Test
    void escape_snapsARunningTurnToItsLanding() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestTurn(AT_REST, SECOND_SPREAD);
        long midTurn = AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2;

        // Act
        boolean honored = motion.requestEscape(midTurn);

        // Assert: a turn left half done shuts the book on a sheet in midair
        assertTrue(honored);
        assertEquals(0, motion.turningSheetCount());
        assertEquals(SECOND_SPREAD, motion.shownSpreadIndex(PageSide.LEFT));
        assertEquals(SECOND_SPREAD, motion.shownSpreadIndex(PageSide.RIGHT));
        motion.advanceTo(midTurn + BookMotionSequencer.CLOSE_MILLIS);
        assertTrue(motion.isVisible(), "The close-out didn't start at the Escape");
        motion.advanceTo(midTurn + BookMotionSequencer.CLOSE_MILLIS + 1L);
        assertFalse(motion.isVisible(), "The book plays something after its close-out");
    }

    @Test
    void escape_snapsARunningRiffleToItsLanding() {
        // Arrange
        BookMotionSequencer motion = riffledAtRest(FIRST_CHAPTER, LAST_CHAPTER);
        long midRiffle = AT_REST + riffleLength(BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER) / 2;

        // Act
        boolean honored = motion.requestEscape(midRiffle);

        // Assert: a riffle left half done shuts the book on sheets in midair and paper still crossing the gutter
        assertTrue(honored);
        assertEquals(0, motion.turningSheetCount());
        assertEquals(CHAPTER_DEPTHS[LAST_CHAPTER], motion.leftBlockLayers());
        assertEquals(LAST_CHAPTER, motion.shownChapterIndex(PageSide.LEFT));
    }

    @Test
    void escapeMidOpening_rewindsTheOpeningFromThePoseLastShown_atTheOpeningsPace() {
        // Arrange: a book that has opened for a while, and how it stood at each moment of its opening
        long openedFor = BookMotionSequencer.OPENING_MILLIS * 2 / 3;
        long escapedAt = OPENED_AT + openedFor;
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        BookPose lastShown = poseAt(motion, escapedAt);

        // Act
        boolean honored = motion.requestEscape(escapedAt);

        // Assert: a rewind starting anywhere but the pose last shown jumps, and one at another pace, or along another
        // path, leaves some other way than the book came
        assertTrue(honored);
        assertSamePose(lastShown, poseAt(motion, escapedAt), "At the Escape");
        for (long rewound = 1L; rewound <= openedFor; rewound++) {
            BookPose opening = poseAt(openedAt(SECOND_CHAPTER, FIRST_SPREAD), escapedAt - rewound);
            assertSamePose(opening, poseAt(motion, escapedAt + rewound), rewound + " ms into the rewind");
        }
    }

    @Test
    void escapeMidOpening_givesInputBackAtOnce_andTheBookIsGoneOnceTheRewindHasRunAsLongAsTheOpeningDid() {
        // Arrange
        long openedFor = BookMotionSequencer.OPENING_MILLIS / 3;
        long escapedAt = OPENED_AT + openedFor;
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);

        // Act
        motion.requestEscape(escapedAt);

        // Assert: input held through the rewind keeps the player waiting, and a rewind ending early or late leaves
        // the book short of, or lingering past, where it arrived from
        assertFalse(motion.holdsInput(), "The rewinding book holds input");
        assertTrue(motion.isLeaving());
        assertArrived(poseAt(motion, escapedAt + openedFor));
        assertTrue(motion.isVisible(), "The book is gone before the rewind ends");
        motion.advanceTo(escapedAt + openedFor + 1L);
        assertFalse(motion.isVisible(), "The book outlives its rewind");
    }

    @Test
    void requestsDuringTheRewind_areIgnored() {
        // Arrange
        long openedFor = BookMotionSequencer.OPENING_MILLIS / 2;
        long escapedAt = OPENED_AT + openedFor;
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestEscape(escapedAt);
        long midRewind = escapedAt + openedFor / 2;

        // Act
        boolean escapedAgain = motion.requestEscape(midRewind);
        boolean turned = motion.requestTurn(midRewind, SECOND_SPREAD);
        boolean clasped = motion.requestClaspClose(midRewind);

        // Assert: an Escape restarting the leaving plays it twice, and a turn or close acts on a book on its way out
        assertFalse(escapedAgain);
        assertFalse(turned);
        assertFalse(clasped);
        motion.advanceTo(escapedAt + openedFor + 1L);
        assertFalse(motion.isVisible(), "The rewind's end moved");
    }

    @Test
    void escapeAtTheOpeningsFirstMoment_isGoneTheMomentAfter() {
        // Arrange
        BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);

        // Act
        motion.requestEscape(OPENED_AT);

        // Assert: an opening that has run no time rewinds for none, and still shows its one moment, as any animation
        // runs through its end moment
        assertArrived(poseAt(motion, OPENED_AT));
        assertTrue(motion.isVisible());
        motion.advanceTo(OPENED_AT + 1L);
        assertFalse(motion.isVisible(), "The book lingers after an Escape that undid nothing");
    }

    @Test
    void escapeAtTheOpeningsEndMoment_rewindsTheWholeOpening_andOneMomentLater_closesOut() {
        // Arrange
        long openingEnd = OPENED_AT + BookMotionSequencer.OPENING_MILLIS;
        BookMotionSequencer atTheEnd = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        BookMotionSequencer pastTheEnd = openedAt(SECOND_CHAPTER, FIRST_SPREAD);

        // Act
        atTheEnd.requestEscape(openingEnd);
        pastTheEnd.requestEscape(openingEnd + 1L);

        // Assert: the opening still runs at its end moment, so Escape there rewinds it whole, while the moment after,
        // the book rests and closes out
        assertAtRest(poseAt(atTheEnd, openingEnd));
        atTheEnd.advanceTo(openingEnd + BookMotionSequencer.OPENING_MILLIS);
        assertTrue(atTheEnd.isVisible(), "The rewind of the whole opening ends early");
        pastTheEnd.advanceTo(openingEnd + 1L + BookMotionSequencer.CLOSE_MILLIS);
        assertTrue(pastTheEnd.isVisible(), "The close-out ends early");
        pastTheEnd.advanceTo(openingEnd + 1L + BookMotionSequencer.CLOSE_MILLIS + 1L);
        assertFalse(pastTheEnd.isVisible(), "Escape at rest plays something other than the close-out");
    }

    @Test
    void escape_isIgnored_whileTheBookIsLeaving() {
        for (Timeline leaving : List.of(Timeline.ESCAPE_CLOSE, Timeline.CLASP_CLOSE, Timeline.PAGE_CLICK_CLOSE)) {
            // Arrange
            BookMotionSequencer motion = leaving.start();

            // Act
            boolean honored = motion.requestEscape(leaving.startedAt() + leaving.length() / 2);

            // Assert: an Escape restarting the close-out plays the book's leaving twice
            assertFalse(honored, leaving.name());
            motion.advanceTo(leaving.startedAt() + leaving.length());
            assertTrue(motion.isVisible(), leaving + " ends early");
            motion.advanceTo(leaving.startedAt() + leaving.length() + 1L);
            assertFalse(motion.isVisible(), leaving + " ends late");
        }
    }

    @Test
    void requests_areIgnored_onceTheBookIsGone() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestEscape(AT_REST);
        long gone = AT_REST + BookMotionSequencer.CLOSE_MILLIS + 1L;

        // Act and assert: a request bringing a gone book back plays motion with no screen to answer it
        assertFalse(motion.requestTurn(gone, SECOND_SPREAD));
        assertFalse(motion.requestRiffle(gone, LAST_CHAPTER));
        assertFalse(motion.requestEscape(gone));
        assertFalse(motion.requestClaspClose(gone));
        assertFalse(motion.requestPageClickClose(gone));
        assertFalse(motion.isVisible());
    }

    @Test
    void samplePose_setsEveryValue_inEveryPhase() {
        // Arrange: each kind of motion partway through, and the book at rest
        BookMotionSequencer opening = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        opening.advanceTo(OPENED_AT + BookMotionSequencer.OPENING_MILLIS / 2);
        BookMotionSequencer turning = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        turning.requestTurn(AT_REST, SECOND_SPREAD);
        turning.advanceTo(AT_REST + BookMotionSequencer.PAGE_TURN_MILLIS / 2);
        BookMotionSequencer riffling = riffledAtRest(FIRST_CHAPTER, LAST_CHAPTER);
        riffling.advanceTo(AT_REST + riffleLength(BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER) / 2);
        BookMotionSequencer rewinding = Timeline.REWIND.start();
        rewinding.advanceTo(Timeline.REWIND.startedAt() + Timeline.REWIND.length() / 2);
        BookMotionSequencer escaping = Timeline.ESCAPE_CLOSE.start();
        escaping.advanceTo(AT_REST + BookMotionSequencer.CLOSE_MILLIS / 3);
        BookMotionSequencer clasping = Timeline.CLASP_CLOSE.start();
        clasping.advanceTo(AT_REST + BookMotionSequencer.CLOSE_MILLIS * 2 / 3);
        List<BookMotionSequencer> motions = List.of(opening, atRest(SECOND_CHAPTER, FIRST_SPREAD), turning,
                riffling, rewinding, escaping, clasping);

        for (int motionIndex = 0; motionIndex < motions.size(); motionIndex++) {
            BookMotionSequencer motion = motions.get(motionIndex);
            BookPose fresh = new BookPose();
            BookPose leftover = leftoverPose();

            // Act
            motion.samplePose(fresh);
            motion.samplePose(leftover);

            // Assert: a value a phase leaves unset keeps whatever the layer's reused pose held from the frame before
            assertSamePose(fresh, leftover, "Motion " + motionIndex);
        }
    }

    @Test
    void rejectsABookWhoseChaptersDoNotDeepenInReadingOrder_orAChapterWithNoSpread() {
        // Act and assert
        // Decreasing depths move paper against the direction of a forward riffle
        assertThrows(IllegalArgumentException.class, () -> new BookMotionSequencer(
                new int[]{CHAPTER_DEPTHS[1], CHAPTER_DEPTHS[0]}, new int[]{1, 1}));
        // A chapter needs a spread to open
        assertThrows(IllegalArgumentException.class,
                () -> new BookMotionSequencer(CHAPTER_DEPTHS, new int[]{1, 0, 1, 1}));
        assertThrows(IllegalArgumentException.class,
                () -> new BookMotionSequencer(CHAPTER_DEPTHS, new int[]{1, 1}));
    }

    @Test
    void opening_runsOnAClockReadingBelowZero() {
        // Arrange: a monotonic clock's origin is arbitrary, so its readings may be negative
        long openedAt = -10L * BookMotionSequencer.OPENING_MILLIS;
        BookMotionSequencer motion = new BookMotionSequencer(CHAPTER_DEPTHS, CHAPTER_SPREAD_COUNTS);
        motion.startOpening(openedAt, SECOND_CHAPTER, FIRST_SPREAD);

        // Act
        motion.advanceTo(openedAt + BookMotionSequencer.OPENING_MILLIS + 1L);

        // Assert: a current moment that starts at zero never moves for a clock below it, so the book never opens
        assertFalse(motion.isAnimating());
        assertTrue(motion.isVisible());
    }

    @Test
    void hoverReaction_risesOverItsLength_andFallsBackFromWhereverItReached() {
        // Arrange
        BookMotionSequencer leftMidRise = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        BookMotionSequencer heldOn = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        long halfRisen = AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS / 2;

        // Act
        leftMidRise.hoverClasp(AT_REST);
        leftMidRise.advanceTo(halfRisen);
        float midRise = leftMidRise.claspCurl();
        leftMidRise.clearHover(halfRisen);
        leftMidRise.advanceTo(halfRisen + 1L);
        float justAfterLeaving = leftMidRise.claspCurl();
        leftMidRise.advanceTo(halfRisen + BookMotionSequencer.CLASP_HOVER_MILLIS);
        float fallen = leftMidRise.claspCurl();
        heldOn.hoverClasp(AT_REST);
        heldOn.advanceTo(AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS);
        float risen = heldOn.claspCurl();

        // Assert: a reaction that jumps when the cursor leaves mid-rise flickers, one that never falls stays, and one
        // that stops short never reaches what the hover previews
        assertTrue(midRise > 0.0F && midRise < 1.0F, "The curl jumps instead of rising");
        assertTrue(justAfterLeaving < midRise && justAfterLeaving > 0.0F, "The curl jumps as it falls back");
        assertEquals(0.0F, fallen, VALUE_TOLERANCE);
        assertEquals(1.0F, risen, VALUE_TOLERANCE);
    }

    @Test
    void hoveringTheSamePartEveryFrame_keepsItsRiseGoing() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        long halfExtended = AT_REST + BookMotionSequencer.RIBBON_HOVER_MILLIS / 2;
        motion.hoverRibbon(AT_REST, FIRST_CHAPTER);
        motion.advanceTo(halfExtended);
        float untouched = motion.ribbonExtension(FIRST_CHAPTER);

        // Act
        BookMotionSequencer repeated = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        repeated.hoverRibbon(AT_REST, FIRST_CHAPTER);
        repeated.hoverRibbon(AT_REST + 1L, FIRST_CHAPTER);
        repeated.hoverRibbon(halfExtended, FIRST_CHAPTER);

        // Assert: a repeat that restarts the ramp holds the ribbon near its tuck for as long as the cursor rests
        assertEquals(untouched, repeated.ribbonExtension(FIRST_CHAPTER), VALUE_TOLERANCE);
    }

    @Test
    void claspHover_curlsTheStrapTowardFastening_andLeavingUncurlsIt() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        long curled = AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS;

        // Act
        motion.hoverClasp(AT_REST);
        float hovered = poseAt(motion, curled).getClaspUndone();
        motion.clearHover(curled);
        float left = poseAt(motion, curled + BookMotionSequencer.CLASP_HOVER_MILLIS).getClaspUndone();

        // Assert: a hover that leaves the strap open gives the click no preview, and a curl that stays after the cursor
        // leaves promises a fastened book
        assertTrue(hovered < 1.0F, "Hovering the clasp leaves the strap fully undone");
        assertEquals(1.0F, left, VALUE_TOLERANCE);
    }

    @Test
    void closeFromACurledClasp_carriesOnFromTheCurl_withoutSpringingOpen() {
        for (boolean claspClick : new boolean[]{true, false}) {
            // Arrange
            BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
            long curled = AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS;
            motion.hoverClasp(AT_REST);
            float curledUndone = poseAt(motion, curled).getClaspUndone();

            // Act
            boolean started = claspClick ? motion.requestClaspClose(curled) : motion.requestEscape(curled);
            float highest = 0.0F;
            float atStart = poseAt(motion, curled).getClaspUndone();
            for (long elapsed = 0L; elapsed <= BookMotionSequencer.CLOSE_MILLIS; elapsed++) {
                highest = Math.max(highest, poseAt(motion, curled + elapsed).getClaspUndone());
            }

            // Assert: a close that drops the curl first opens the strap again before it fastens
            assertTrue(started);
            assertEquals(curledUndone, atStart, VALUE_TOLERANCE, "The close starts away from the curl");
            assertTrue(highest <= curledUndone + VALUE_TOLERANCE, "The strap springs open as the close starts");
        }
    }

    @Test
    void closeFromACurledClasp_bringsTheHookToTheBackBoard_whenAnUncurledCloseDoes() {
        for (boolean claspClick : new boolean[]{true, false}) {
            // Arrange: one book closing from a fully curled clasp, and one closing from a fully undone clasp
            long curled = AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS;
            BookMotionSequencer curledMotion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
            curledMotion.hoverClasp(AT_REST);
            curledMotion.advanceTo(curled);
            BookMotionSequencer uncurledMotion = atRest(SECOND_CHAPTER, FIRST_SPREAD);

            // Act
            if (claspClick) {
                curledMotion.requestClaspClose(curled);
                uncurledMotion.requestClaspClose(curled);
            } else {
                curledMotion.requestEscape(curled);
                uncurledMotion.requestEscape(curled);
            }

            // Assert: a fastening scaled whole from the curl brings the hook onto the back board before the cover
            // lands, and once the hook is there both closes must fasten alike
            for (long elapsed = 0L; elapsed <= BookMotionSequencer.CLOSE_MILLIS; elapsed++) {
                float curledUndone = poseAt(curledMotion, curled + elapsed).getClaspUndone();
                float uncurledUndone = poseAt(uncurledMotion, curled + elapsed).getClaspUndone();
                if (uncurledUndone > BookPose.CLASP_HOOK_CLEAR_AT) {
                    assertTrue(curledUndone > BookPose.CLASP_HOOK_CLEAR_AT,
                            elapsed + " ms in, the curled close's hook reaches the back board early");
                } else {
                    assertEquals(uncurledUndone, curledUndone, VALUE_TOLERANCE,
                            elapsed + " ms in, the closes fasten apart");
                }
            }
        }
    }

    @Test
    void ribbonHover_extendsOverItsOwnLength() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);

        // Act
        motion.hoverRibbon(AT_REST, LAST_CHAPTER);
        motion.advanceTo(AT_REST + BookMotionSequencer.RIBBON_HOVER_MILLIS - 1L);
        float almostExtended = motion.ribbonExtension(LAST_CHAPTER);
        motion.advanceTo(AT_REST + BookMotionSequencer.RIBBON_HOVER_MILLIS);
        float extended = motion.ribbonExtension(LAST_CHAPTER);

        // Assert: using the clasp's timing would extend the ribbon at the wrong speed
        assertTrue(almostExtended < 1.0F, "The ribbon extends before its length");
        assertEquals(1.0F, extended, VALUE_TOLERANCE);
    }

    @Test
    void hoveringAnotherPart_lowersTheFirst() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.hoverRibbon(AT_REST, FIRST_CHAPTER);
        long extended = AT_REST + BookMotionSequencer.RIBBON_HOVER_MILLIS;

        // Act
        motion.hoverClasp(extended);
        motion.advanceTo(extended + Math.max(BookMotionSequencer.RIBBON_HOVER_MILLIS,
                BookMotionSequencer.CLASP_HOVER_MILLIS));

        // Assert: a part left reacting after the cursor moves on promises a click the cursor no longer aims
        assertEquals(0.0F, motion.ribbonExtension(FIRST_CHAPTER), VALUE_TOLERANCE);
        assertEquals(1.0F, motion.claspCurl(), VALUE_TOLERANCE);
    }

    @Test
    void lifts_fallBack_whenAnAnimationStarts() {
        // Arrange
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.hoverClasp(AT_REST);
        long risen = AT_REST + BookMotionSequencer.CLASP_HOVER_MILLIS;
        motion.advanceTo(risen);

        // Act
        motion.requestTurn(risen, SECOND_SPREAD);
        motion.advanceTo(risen + BookMotionSequencer.CLASP_HOVER_MILLIS);

        // Assert: a clasp left curled during motion would still suggest that it is clickable
        assertEquals(0.0F, motion.claspCurl(), VALUE_TOLERANCE);
    }

    @Test
    void hover_isRefused_whileAnimating() {
        // Arrange
        BookMotionSequencer claspHovered = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        BookMotionSequencer ribbonHovered = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
        long midOpening = OPENED_AT + BookMotionSequencer.OPENING_MILLIS / 2;

        // Act
        claspHovered.hoverClasp(midOpening);
        claspHovered.advanceTo(midOpening + 1L);
        ribbonHovered.hoverRibbon(midOpening, FIRST_CHAPTER);
        ribbonHovered.advanceTo(midOpening + 1L);

        // Assert: a part reacting on a moving book reacts to a target that isn't there
        assertEquals(0.0F, claspHovered.claspCurl(), VALUE_TOLERANCE);
        assertEquals(0.0F, ribbonHovered.ribbonExtension(FIRST_CHAPTER), VALUE_TOLERANCE);
    }

    private static BookMotionSequencer openedAt(int chapterIndex, int spreadIndex) {
        BookMotionSequencer motion = new BookMotionSequencer(CHAPTER_DEPTHS, CHAPTER_SPREAD_COUNTS);
        motion.startOpening(OPENED_AT, chapterIndex, spreadIndex);
        return motion;
    }

    /**
     * A book that has finished opening at the spread and rests there at AT_REST.
     */
    private static BookMotionSequencer atRest(int chapterIndex, int spreadIndex) {
        BookMotionSequencer motion = openedAt(chapterIndex, spreadIndex);
        motion.advanceTo(AT_REST);
        return motion;
    }

    /**
     * A book that has just started a riffle from the source chapter's first spread.
     */
    private static BookMotionSequencer riffledAtRest(int fromChapterIndex, int toChapterIndex) {
        BookMotionSequencer motion = atRest(fromChapterIndex, FIRST_SPREAD);
        assertTrue(motion.requestRiffle(AT_REST, toChapterIndex), "The riffle didn't start");
        return motion;
    }

    private static long riffleLength(int sheetCount) {
        return BookMotionSequencer.RIFFLE_SHEET_MILLIS
                + (sheetCount - 1) * BookMotionSequencer.RIFFLE_SHEET_STAGGER_MILLIS;
    }

    /**
     * Advances the book and samples it into a leftover pose, as the layer samples every frame into one pose it reuses,
     * so a value some phase leaves unset reads as the leftover rather than as a fresh pose's rest.
     */
    private static BookPose poseAt(BookMotionSequencer motion, long moment) {
        motion.advanceTo(moment);
        BookPose pose = leftoverPose();
        motion.samplePose(pose);
        return pose;
    }

    /**
     * A pose an earlier sample left away from rest, arrival, and leaving alike, with a rise above rest that no motion
     * reaches.
     */
    private static BookPose leftoverPose() {
        return new BookPose()
                .setOpenness(0.5F)
                .setClaspUndone(0.5F)
                .setRibbonsOut(0.5F)
                .setPresence(0.5F)
                .setRise(0.5F)
                .setExtraTiltDegrees(-45.0F)
                .setRollDegrees(45.0F)
                .setRecentering(0.5F);
    }

    private static BookPose openingPoseAt(long elapsed) {
        return poseAt(openedAt(SECOND_CHAPTER, FIRST_SPREAD), OPENED_AT + elapsed);
    }

    private static BookPose escapeClosePoseAt(long elapsed) {
        BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
        motion.requestEscape(AT_REST);
        return poseAt(motion, AT_REST + elapsed);
    }

    private static boolean anyMomentOf(Timeline timeline, Predicate<BookPose> condition) {
        BookMotionSequencer motion = timeline.start();
        for (long elapsed = 0L; elapsed <= timeline.length(); elapsed++) {
            if (condition.test(poseAt(motion, timeline.startedAt() + elapsed))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The first whole millisecond of the opening at or past a fraction of it.
     */
    private static long atOrAfter(float fraction) {
        return atOrAfter(fraction, BookMotionSequencer.OPENING_MILLIS);
    }

    private static long atOrAfter(float fraction, long length) {
        return (long) Math.ceil((double) fraction * length);
    }

    /**
     * The last whole millisecond of the opening at or before a fraction of it.
     */
    private static long atOrBefore(float fraction) {
        return atOrBefore(fraction, BookMotionSequencer.OPENING_MILLIS);
    }

    private static long atOrBefore(float fraction, long length) {
        return (long) Math.floor((double) fraction * length);
    }

    private static void assertAtRest(BookPose pose) {
        assertEquals(1.0F, pose.getOpenness(), VALUE_TOLERANCE);
        assertEquals(1.0F, pose.getClaspUndone(), VALUE_TOLERANCE);
        assertEquals(1.0F, pose.getRibbonsOut(), VALUE_TOLERANCE);
        assertEquals(1.0F, pose.getPresence(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getRise(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getExtraTiltDegrees(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getRollDegrees(), VALUE_TOLERANCE);
        assertEquals(1.0F, pose.getRecentering(), VALUE_TOLERANCE);
    }

    /**
     * The book as it arrives: shut, fastened, out of sight below, tilted back and rolled, with the backdrop clear.
     */
    private static void assertArrived(BookPose pose) {
        assertEquals(0.0F, pose.getOpenness(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getClaspUndone(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getRibbonsOut(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getPresence(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getRecentering(), VALUE_TOLERANCE);
        assertEquals(-BookMotionSequencer.OFFSCREEN_DISTANCE_BELOW_REST, pose.getRise(), VALUE_TOLERANCE);
        assertEquals(BookMotionSequencer.ARRIVAL_EXTRA_TILT_DEGREES, pose.getExtraTiltDegrees(), VALUE_TOLERANCE);
        assertEquals(BookMotionSequencer.ARRIVAL_ROLL_DEGREES, pose.getRollDegrees(), VALUE_TOLERANCE);
    }

    private static void assertDroppedOutOfSight(BookPose pose) {
        assertEquals(-BookMotionSequencer.OFFSCREEN_DISTANCE_BELOW_REST, pose.getRise(), VALUE_TOLERANCE);
        assertEquals(0.0F, pose.getPresence(), VALUE_TOLERANCE);
        assertEquals(BookMotionSequencer.DROP_EXTRA_TILT_DEGREES, pose.getExtraTiltDegrees(), VALUE_TOLERANCE);
        assertEquals(BookMotionSequencer.DROP_ROLL_DEGREES, pose.getRollDegrees(), VALUE_TOLERANCE);
    }

    private static void assertSamePose(BookPose expected, BookPose actual, String message) {
        assertEquals(expected.getOpenness(), actual.getOpenness(), VALUE_TOLERANCE, message);
        assertEquals(expected.getClaspUndone(), actual.getClaspUndone(), VALUE_TOLERANCE, message);
        assertEquals(expected.getRibbonsOut(), actual.getRibbonsOut(), VALUE_TOLERANCE, message);
        assertEquals(expected.getPresence(), actual.getPresence(), VALUE_TOLERANCE, message);
        assertEquals(expected.getRise(), actual.getRise(), VALUE_TOLERANCE, message);
        assertEquals(expected.getExtraTiltDegrees(), actual.getExtraTiltDegrees(), VALUE_TOLERANCE, message);
        assertEquals(expected.getRollDegrees(), actual.getRollDegrees(), VALUE_TOLERANCE, message);
        assertEquals(expected.getRecentering(), actual.getRecentering(), VALUE_TOLERANCE, message);
    }

    /**
     * The motions that bring the book or take it away, each started at its own moment.
     */
    private enum Timeline {

        OPENING,
        /**
         * Escape partway through the opening, which rewinds it.
         */
        REWIND,
        ESCAPE_CLOSE,
        CLASP_CLOSE,
        PAGE_CLICK_CLOSE;

        /**
         * How long the opening has run when the rewind starts, and so how long the rewind lasts.
         */
        private static final long REWOUND_OPENING = BookMotionSequencer.OPENING_MILLIS * 3 / 4;

        BookMotionSequencer start() {
            return switch (this) {
                case OPENING -> openedAt(SECOND_CHAPTER, FIRST_SPREAD);
                case REWIND -> {
                    BookMotionSequencer motion = openedAt(SECOND_CHAPTER, FIRST_SPREAD);
                    assertTrue(motion.requestEscape(this.startedAt()), "The rewind didn't start");
                    yield motion;
                }
                case ESCAPE_CLOSE -> {
                    BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
                    assertTrue(motion.requestEscape(AT_REST), "The close-out didn't start");
                    yield motion;
                }
                case CLASP_CLOSE -> {
                    BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
                    assertTrue(motion.requestClaspClose(AT_REST), "The clasp close didn't start");
                    yield motion;
                }
                case PAGE_CLICK_CLOSE -> {
                    BookMotionSequencer motion = atRest(SECOND_CHAPTER, FIRST_SPREAD);
                    assertTrue(motion.requestPageClickClose(AT_REST), "The page click's close didn't start");
                    yield motion;
                }
            };
        }

        long startedAt() {
            return switch (this) {
                case OPENING -> OPENED_AT;
                case REWIND -> OPENED_AT + REWOUND_OPENING;
                case ESCAPE_CLOSE, CLASP_CLOSE, PAGE_CLICK_CLOSE -> AT_REST;
            };
        }

        long length() {
            return switch (this) {
                case OPENING -> BookMotionSequencer.OPENING_MILLIS;
                case REWIND -> REWOUND_OPENING;
                case ESCAPE_CLOSE, CLASP_CLOSE, PAGE_CLICK_CLOSE -> BookMotionSequencer.CLOSE_MILLIS;
            };
        }

    }

}
