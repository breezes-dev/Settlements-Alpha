package dev.breezes.settlements.application.ui.book.day;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class VillagerDayNoChanceReasonTest {

    @Test
    void of_asleepInBed_winsOverRest() {
        // Act & Assert
        Assertions.assertEquals(VillagerDayNoChanceReason.ASLEEP, VillagerDayNoChanceReason.of(true, true));
        Assertions.assertEquals(VillagerDayNoChanceReason.ASLEEP, VillagerDayNoChanceReason.of(true, false));
    }

    @Test
    void of_restActivityNotInBed_isRest() {
        // Act & Assert
        Assertions.assertEquals(VillagerDayNoChanceReason.REST, VillagerDayNoChanceReason.of(false, true));
    }

    @Test
    void of_neitherAsleepNorResting_isNotNow() {
        // Act & Assert
        Assertions.assertEquals(VillagerDayNoChanceReason.NOT_NOW, VillagerDayNoChanceReason.of(false, false));
    }

}
