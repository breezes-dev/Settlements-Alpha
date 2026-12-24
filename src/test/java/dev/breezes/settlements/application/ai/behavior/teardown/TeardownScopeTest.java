package dev.breezes.settlements.application.ai.behavior.teardown;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.Test;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeardownScopeTest {

    /**
     * A test obligation that logs each cleanup attempt before any simulated failure. It ignores the level, so a null
     * placeholder suffices.
     */
    private static class RecordingObligation implements TeardownObligation {

        private final String id;
        private final List<String> dischargeLog;
        private final boolean shouldThrow;
        private boolean recordSaved;

        RecordingObligation(String id, List<String> dischargeLog) {
            this(id, dischargeLog, false);
        }

        RecordingObligation(String id, List<String> dischargeLog, boolean shouldThrow) {
            this.id = id;
            this.dischargeLog = dischargeLog;
            this.shouldThrow = shouldThrow;
        }

        @Override
        public BlockPos targetPos() {
            return BlockPos.ZERO;
        }

        @Override
        public boolean stillValid(@Nonnull ServerLevel level) {
            return true;
        }

        @Override
        public void discharge(@Nonnull ServerLevel level) {
            this.dischargeLog.add(this.id);
            if (this.shouldThrow) {
                throw new RuntimeException("Simulated discharge failure for " + this.id);
            }
        }

        @Override
        public void writeRecord(@Nonnull ServerLevel level) {
            this.recordSaved = true;
        }

        @Override
        public void eraseRecord(@Nonnull ServerLevel level) {
            this.recordSaved = false;
        }

        @Override
        public String describe() {
            return "recording:" + this.id;
        }

    }

    @Test
    void teardownAll_dischargesInLifoOrder() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", log));
        scope.track(null, new RecordingObligation("B", log));
        scope.track(null, new RecordingObligation("C", log));

        // Act
        scope.teardownAll(null);

        // Assert
        assertEquals(List.of("C", "B", "A"), log);
    }

    @Test
    void teardownAll_isolatesExceptions_allObligationsAttempted() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", log));
        scope.track(null, new RecordingObligation("B", log, true)); // A must still run after B throws
        scope.track(null, new RecordingObligation("C", log));

        // Act
        scope.teardownAll(null);

        // Assert
        assertEquals(3, log.size());
        assertTrue(log.contains("A"));
        assertTrue(log.contains("B"));
        assertTrue(log.contains("C"));
    }

    @Test
    void teardownAll_isIdempotent() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", log));

        // Act
        scope.teardownAll(null);
        scope.teardownAll(null);

        // Assert
        assertEquals(1, log.size());
    }

    @Test
    void artifactHandle_dispose_dischargesAndRemovesFromScope() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        TemporaryArtifactHandle handle = scope.track(null, new RecordingObligation("A", log));

        // Act
        handle.dispose(null);

        // Assert
        assertEquals(List.of("A"), log);
        // Act
        scope.teardownAll(null);
        // Assert
        assertEquals(1, log.size());
    }

    @Test
    void artifactHandle_dispose_isIdempotent() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        TemporaryArtifactHandle handle = scope.track(null, new RecordingObligation("A", log));

        // Act
        handle.dispose(null);
        handle.dispose(null);

        // Assert
        assertEquals(1, log.size());
    }

    @Test
    void teardownAll_afterDispose_doesNotDoubleDischarge() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", log));
        TemporaryArtifactHandle handleB = scope.track(null, new RecordingObligation("B", log));
        scope.track(null, new RecordingObligation("C", log));

        // Act
        handleB.dispose(null);
        scope.teardownAll(null);

        // Assert
        assertEquals(3, log.size());
        assertEquals(1, log.stream().filter("B"::equals).count());
    }

    @Test
    void teardownAll_skipsNotValidObligations_withoutError() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", log));
        // A missing or replaced target no longer belongs to the run
        scope.track(null, new RecordingObligation("B", log) {
            @Override
            public boolean stillValid(@Nonnull ServerLevel level) {
                return false;
            }
        });
        scope.track(null, new RecordingObligation("C", log));

        // Act
        scope.teardownAll(null);

        // Assert
        assertEquals(2, log.size());
        assertTrue(log.contains("A"));
        assertFalse(log.contains("B"));
        assertTrue(log.contains("C"));
    }

    @Test
    void track_savesTheRecord_whileTheChangeIsOpen() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>());

        // Act
        scope.track(null, obligation);

        // Assert
        assertTrue(obligation.recordSaved);
    }

    @Test
    void teardownAll_erasesTheRecord_onceTheChangeIsUndone() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>());
        scope.track(null, obligation);

        // Act
        scope.teardownAll(null);

        // Assert
        assertFalse(obligation.recordSaved);
    }

    @Test
    void teardownAll_erasesTheRecord_whenTheChangeIsNoLongerOurs() {
        // Arrange
        // A stale record could undo someone else's change after a reload
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>()) {
            @Override
            public boolean stillValid(@Nonnull ServerLevel level) {
                return false;
            }
        };
        scope.track(null, obligation);

        // Act
        scope.teardownAll(null);

        // Assert
        assertFalse(obligation.recordSaved);
    }

    @Test
    void teardownAll_keepsTheRecord_whenUndoingFails() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>(), true);
        scope.track(null, obligation);

        // Act
        scope.teardownAll(null);

        // Assert
        // Cleanup needs the record to retry on the next load
        assertTrue(obligation.recordSaved);
    }

    @Test
    void artifactHandle_dispose_erasesTheRecord() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>());
        TemporaryArtifactHandle handle = scope.track(null, obligation);

        // Act
        handle.dispose(null);

        // Assert
        assertFalse(obligation.recordSaved);
    }

    @Test
    void artifactHandle_dispose_keepsTheRecord_whenUndoingFails() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>(), true);
        TemporaryArtifactHandle handle = scope.track(null, obligation);

        // Act
        handle.dispose(null);

        // Assert
        assertTrue(obligation.recordSaved);
    }

    @Test
    void artifactHandle_cancel_erasesTheRecord_withoutUndoingTheChange() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", log);
        TemporaryArtifactHandle handle = scope.track(null, obligation);

        // Act
        handle.cancel(null);
        scope.teardownAll(null);

        // Assert
        assertFalse(obligation.recordSaved);
        assertEquals(List.of(), log);
    }

    @Test
    void artifactHandle_dispose_doesNothing_afterTheRunEnded() {
        // Arrange
        List<String> log = new ArrayList<>();
        TeardownScope scope = new TeardownScope();
        TemporaryArtifactHandle handle = scope.track(null, new RecordingObligation("A", log));
        scope.teardownAll(null);

        // Act
        handle.dispose(null);

        // Assert
        assertEquals(List.of("A"), log);
    }

    @Test
    void artifactHandle_cancel_keepsALaterRunsRecord_afterTheRunEnded() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        RecordingObligation obligation = new RecordingObligation("A", new ArrayList<>());
        TemporaryArtifactHandle handle = scope.track(null, obligation);
        scope.teardownAll(null);
        new TeardownScope().track(null, obligation);

        // Act
        handle.cancel(null);

        // Assert
        assertTrue(obligation.recordSaved);
    }

    @Test
    void openObligations_reflectsCurrentScope() {
        // Arrange
        TeardownScope scope = new TeardownScope();
        scope.track(null, new RecordingObligation("A", new ArrayList<>()));
        TemporaryArtifactHandle handleB = scope.track(null, new RecordingObligation("B", new ArrayList<>()));

        // Assert
        assertEquals(2, scope.openObligations().size());

        // Act
        handleB.dispose(null);

        // Assert
        assertEquals(1, scope.openObligations().size());
        assertFalse(scope.openObligations().isEmpty());
    }

}
