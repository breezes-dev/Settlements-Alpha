package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.situational.RepairIronGolemOpportunity.IronDemandAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RepairIronGolemOpportunityTest {

    @Test
    void removesSignal_whenIronIsAvailableAndSignalIsPresent() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(true, true, true);

        // Assert
        assertEquals(IronDemandAction.REMOVE, action);
    }

    @Test
    void removesSignal_whenIronIsAvailableAndNoGolemIsFound() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(true, false, true);

        // Assert
        assertEquals(IronDemandAction.REMOVE, action);
    }

    @Test
    void writesNothing_whenIronIsAvailableAndNoSignalIsPresent() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(true, true, false);

        // Assert
        assertEquals(IronDemandAction.NONE, action);
    }

    @Test
    void postsSignal_whenGolemIsFoundWithoutIronAndWithoutSignal() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(false, true, false);

        // Assert
        assertEquals(IronDemandAction.POST, action);
    }

    @Test
    void writesNothing_whenGolemIsFoundWithoutIronAndSignalIsPresent() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(false, true, true);

        // Assert
        assertEquals(IronDemandAction.NONE, action);
    }

    @Test
    void writesNothing_whenNoGolemIsFoundWithoutIronAndWithoutSignal() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(false, false, false);

        // Assert
        assertEquals(IronDemandAction.NONE, action);
    }

    @Test
    void writesNothing_whenNoGolemIsFoundWithoutIronAndSignalIsPresent() {
        // Act
        IronDemandAction action = RepairIronGolemOpportunity.decideIronDemandAction(false, false, true);

        // Assert
        assertEquals(IronDemandAction.NONE, action);
    }

}
