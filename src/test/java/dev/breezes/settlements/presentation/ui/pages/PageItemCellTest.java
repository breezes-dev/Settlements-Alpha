package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageItemCellTest {

    @ParameterizedTest
    @CsvSource({"2,2", "999,999", "1000,999", "2147483647,999"})
    void countTextOf_printsTheCount_upTo999(int count, String expected) {
        // Act
        String text = PageItemCell.countTextOf(count);

        // Assert
        assertEquals(expected, text);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "-1", "123456789", "-123456789", "9223372036854775807", "-9223372036854775808"})
    void itemIndexAt_isAlwaysTheOnlyItem_forAGroupOfOne(long cycleStep) {
        // Act
        int index = PageItemCell.itemIndexAt(cycleStep, 1);

        // Assert
        assertEquals(0, index);
    }

    @ParameterizedTest
    @CsvSource({"0,3,0", "1,3,1", "2,3,2", "3,3,0", "4,3,1", "7,4,3", "8,4,0"})
    void itemIndexAt_showsEachItemInTurnAndWraps_forAGroupOfSeveral(long cycleStep, int itemCount, int expected) {
        // Act
        int index = PageItemCell.itemIndexAt(cycleStep, itemCount);

        // Assert
        assertEquals(expected, index);
    }

    @ParameterizedTest
    @CsvSource({"-1,4,3", "-4,4,0", "-5,4,3", "-9223372036854775808,5,2"})
    void itemIndexAt_mapsANegativeStepIntoRange(long cycleStep, int itemCount, int expected) {
        // Act
        int index = PageItemCell.itemIndexAt(cycleStep, itemCount);

        // Assert
        assertEquals(expected, index);
    }

}
