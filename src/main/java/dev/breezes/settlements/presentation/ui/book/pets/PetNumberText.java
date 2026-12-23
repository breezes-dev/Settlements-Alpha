package dev.breezes.settlements.presentation.ui.book.pets;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Writes the Pets chapter's counts and health short enough for their lines, whatever their size.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PetNumberText {

    private static final long THOUSAND = 1_000;
    private static final long MILLION = 1_000_000;
    private static final long LARGEST_PRINTED_MILLIONS = 999;

    /**
     * The smallest count that is written shortened.
     */
    private static final long FIRST_SHORTENED_COUNT = 10_000;

    /**
     * A count in at most four characters: exact up to 9999, then in thousands or millions, rounded down, and never
     * above 999M.
     *
     * @param count a count of zero or more
     */
    static String compactCount(long count) {
        if (count < FIRST_SHORTENED_COUNT) {
            return Long.toString(count);
        }
        if (count < MILLION) {
            return count / THOUSAND + "k";
        }
        if (count < 10 * MILLION) {
            return millionsToOneDecimal(count);
        }
        return Math.min(LARGEST_PRINTED_MILLIONS, count / MILLION) + "M";
    }

    private static String millionsToOneDecimal(long number) {
        long tenths = number / (MILLION / 10);
        String decimal = tenths % 10 == 0 ? "" : "." + tenths % 10;
        return tenths / 10 + decimal + "M";
    }

}
