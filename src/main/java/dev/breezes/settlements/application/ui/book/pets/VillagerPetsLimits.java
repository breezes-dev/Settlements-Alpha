package dev.breezes.settlements.application.ui.book.pets;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The wire limits for Pets snapshots.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerPetsLimits {

    /**
     * The maximum number of pets in one snapshot.
     * This bounds packet size and capture work however many pets a server allows.
     */
    public static final int MAX_PETS = 48;

    /**
     * The maximum number of kinds of pet whose count and limit one snapshot reports.
     */
    public static final int MAX_COUNT_LIMITS = 16;

    /**
     * The wire limit for entity type ids and item ids, in chars.
     */
    public static final int MAX_ID_LENGTH = 128;

}
