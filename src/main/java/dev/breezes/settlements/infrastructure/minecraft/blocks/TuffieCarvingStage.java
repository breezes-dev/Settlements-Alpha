package dev.breezes.settlements.infrastructure.minecraft.blocks;

import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.util.StringRepresentable;

import java.util.Optional;

/**
 * How far along a Tuffie carving is, from a rough block to a finished figure.
 */
@Getter
@AllArgsConstructor
public enum TuffieCarvingStage implements StringRepresentable {

    ROUGH("rough"),
    ROUGH_FIGURE("rough_figure"),
    FIGURE("figure");

    private final String serializedName;

    /**
     * The stage after one cut, or empty for the finished figure.
     */
    public Optional<TuffieCarvingStage> nextStage() {
        return switch (this) {
            case ROUGH -> Optional.of(ROUGH_FIGURE);
            case ROUGH_FIGURE -> Optional.of(FIGURE);
            case FIGURE -> Optional.empty();
        };
    }

}
