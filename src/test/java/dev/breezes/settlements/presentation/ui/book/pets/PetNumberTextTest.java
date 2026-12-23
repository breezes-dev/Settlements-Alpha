package dev.breezes.settlements.presentation.ui.book.pets;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PetNumberTextTest {

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "9999, 9999",
            "10000, 10k",
            "45999, 45k",
            "999999, 999k",
            "1000000, 1M",
            "1299999, 1.2M",
            "2500000, 2.5M",
            "9999999, 9.9M",
            "10000000, 10M",
            "123456789, 123M",
            "999999999, 999M",
            "1000000000, 999M",
            "9223372036854775807, 999M"
    })
    void compactCount_isExactUpTo9999_thenRoundsDownInThousandsAndMillions_upTo999M(long count, String expected) {
        assertEquals(expected, PetNumberText.compactCount(count));
    }

}
