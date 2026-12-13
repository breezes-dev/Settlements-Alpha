package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VillagerDaySnapshotBuilderNowTest {

    private static final CivilDateTime SLEEP_START = new CivilDateTime(18_000L);
    private static final CivilDateTime RECORDED_ACTIVITY_START = new CivilDateTime(12_000L);

    @Test
    void idleActivityOf_isAsleep_forAVillagerAsleepInABedWithNoRecordedActivity() {
        // Act
        VillagerDayIdleActivity idleActivity = VillagerDaySnapshotBuilder.idleActivityOf(null, true);

        // Assert
        assertEquals(VillagerDayIdleActivity.ASLEEP, idleActivity);
    }

    @Test
    void nowOf_isAsleepSinceTheSleepStart_forAVillagerAsleepInABedWithNoRunAndNoRecordedActivity() {
        // Arrange
        ForegroundActionExecutionState foregroundExecution = foregroundExecutionWithNoInstalledRun();

        // Act
        VillagerDayNow now = VillagerDaySnapshotBuilder.nowOf(foregroundExecution, null, true,
                SLEEP_START, RECORDED_ACTIVITY_START);

        // Assert
        VillagerDayNowIdle idle = assertInstanceOf(VillagerDayNowIdle.class, now);
        assertEquals(VillagerDayIdleActivity.ASLEEP, idle.activity());
        assertEquals(SLEEP_START, idle.since());
    }

    @Test
    void nowOf_isAbsent_forAnAwakeVillagerWithNoRunAndNoRecordedActivity() {
        // Arrange
        ForegroundActionExecutionState foregroundExecution = foregroundExecutionWithNoInstalledRun();

        // Act
        VillagerDayNow now = VillagerDaySnapshotBuilder.nowOf(foregroundExecution, null, false,
                SLEEP_START, RECORDED_ACTIVITY_START);

        // Assert
        assertNull(now);
    }

    private static ForegroundActionExecutionState foregroundExecutionWithNoInstalledRun() {
        ForegroundActionExecutionState foregroundExecution = mock(ForegroundActionExecutionState.class);
        when(foregroundExecution.installedRun()).thenReturn(null);
        return foregroundExecution;
    }

}
