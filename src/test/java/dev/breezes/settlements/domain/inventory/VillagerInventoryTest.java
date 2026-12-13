package dev.breezes.settlements.domain.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillagerInventoryTest {

    @Test
    void setEquipped_leavesBackpackVersion_whenHandSlotChanges() {
        // Arrange
        VillagerInventory inventory = new VillagerInventory(() -> false);
        int backpackVersionBefore = inventory.getBackpackVersion();

        // Act
        inventory.setEquipped(EquipmentSlot.MAIN_HAND, null);

        // Assert
        assertEquals(backpackVersionBefore, inventory.getBackpackVersion());
    }

}
