package dev.breezes.settlements.infrastructure.network.features.arrival.packet;

import dev.breezes.settlements.infrastructure.minecraft.event.settlement.SettlementRegionCause;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettlementAnnouncementTypeTest {

    @Test
    void ofEntry_isDiscovery_forASettlementNotDiscoveredBefore() {
        // Act
        SettlementAnnouncementType moment = SettlementAnnouncementType.ofEntry(false);

        // Assert
        assertEquals(SettlementAnnouncementType.DISCOVERY, moment);
    }

    @Test
    void ofEntry_isEntry_forASettlementDiscoveredBefore() {
        // Act
        SettlementAnnouncementType moment = SettlementAnnouncementType.ofEntry(true);

        // Assert
        assertEquals(SettlementAnnouncementType.ENTRY, moment);
    }

    @Test
    void ofExit_isDisbanded_whenTheSettlementDisbanded() {
        // Act
        SettlementAnnouncementType moment = SettlementAnnouncementType.ofExit(SettlementRegionCause.DISBANDED);

        // Assert
        assertEquals(SettlementAnnouncementType.DISBANDED, moment);
    }

    @Test
    void ofExit_isExit_whenThePlayerMovedOut() {
        // Act
        SettlementAnnouncementType moment = SettlementAnnouncementType.ofExit(SettlementRegionCause.MOVED);

        // Assert
        assertEquals(SettlementAnnouncementType.EXIT, moment);
    }

}
