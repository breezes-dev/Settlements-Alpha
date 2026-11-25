package dev.breezes.settlements.application.ai.inference.grounding;

import lombok.Builder;
import lombok.Getter;

import javax.annotation.Nullable;

/**
 * Persona position anchors for an inference request, each a block position serialized as an [x, y, z] array.
 * A null position is omitted from the wire.
 * TODO: suggested to rename to PositionAnchors?
 */
@Builder
@Getter
public final class Anchors {

    /**
     * The villager's current block position. Always present.
     */
    private final int[] body;

    /**
     * The villager's job-site block position. Absent when the villager has no job site.
     */
    @Nullable
    private final int[] jobSite;

    /**
     * The villager's bed/home block position. Absent when the villager has no assigned bed.
     */
    @Nullable
    private final int[] home;

}
