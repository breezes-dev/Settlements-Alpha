package dev.breezes.settlements.infrastructure.minecraft.blocks;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TuffieCarvingStageTest {

    @Test
    void cutsFromRough_visitEveryStageOnce_andEndAtTheFigure() {
        // Arrange
        List<TuffieCarvingStage> visited = new ArrayList<>();
        Optional<TuffieCarvingStage> stage = Optional.of(TuffieCarvingStage.ROUGH);

        // Act
        // Allow one extra visit so a cycle fails the count check without hanging the test
        while (stage.isPresent() && visited.size() <= TuffieCarvingStage.values().length) {
            visited.add(stage.get());
            stage = stage.get().nextStage();
        }

        // Assert
        assertEquals(TuffieCarvingStage.values().length, visited.size(), "stages visited: " + visited);
        assertEquals(EnumSet.allOf(TuffieCarvingStage.class), EnumSet.copyOf(visited));
        assertEquals(TuffieCarvingStage.FIGURE, visited.getLast());
    }

}
