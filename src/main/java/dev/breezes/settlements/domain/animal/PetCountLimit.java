package dev.breezes.settlements.domain.animal;

import dev.breezes.settlements.domain.entities.Expertise;
import lombok.Builder;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.ToIntFunction;

/**
 * How many pets of one kind an owner keeps and may keep, today and at the next expertise that raises the limit.
 * <p>
 * The kept count can exceed the limit. With no later raise, the next raise expertise is null and the added amount is 0.
 */
@Builder
public record PetCountLimit(int keptCount,
                            int limit,
                            @Nullable Expertise nextRaiseExpertise,
                            int addedAtNextRaise) {

    /**
     * The count and limit of an owner at today's expertise. The next raise is the first later expertise whose limit is
     * above today's, and it adds the difference between the two limits.
     */
    public static PetCountLimit at(@Nonnull Expertise today,
                                   int keptCount,
                                   @Nonnull ToIntFunction<Expertise> limitAt) {
        int limit = limitAt.applyAsInt(today);
        PetCountLimitBuilder countLimit = PetCountLimit.builder()
                .keptCount(keptCount)
                .limit(limit);

        for (Expertise expertise : Expertise.values()) {
            if (expertise.getLevel() > today.getLevel() && limitAt.applyAsInt(expertise) > limit) {
                return countLimit.nextRaiseExpertise(expertise)
                        .addedAtNextRaise(limitAt.applyAsInt(expertise) - limit)
                        .build();
            }
        }

        return countLimit.build();
    }

}
