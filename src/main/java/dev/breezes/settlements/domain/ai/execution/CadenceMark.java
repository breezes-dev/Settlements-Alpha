package dev.breezes.settlements.domain.ai.execution;

import org.apache.commons.lang3.Validate;

/**
 * When a cadence fact was recorded, plus the random draw that fixes the length of any variable wait counted from it.
 * <p>
 * The draw is made once, at recording. Every check of a wait counted from this mark therefore sees the same length,
 * and a mark recorded later never changes the length of a wait counted from an earlier one.
 *
 * @param gameTime  simulation time the fact was recorded at, in ticks
 * @param variation uniform draw in [0, 1)
 */
public record CadenceMark(long gameTime, double variation) {

    public CadenceMark {
        Validate.isTrue(variation >= 0.0 && variation < 1.0, "Cadence mark variation must be in [0, 1) but was %s", variation);
    }

}
