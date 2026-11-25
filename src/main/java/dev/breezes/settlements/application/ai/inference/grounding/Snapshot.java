package dev.breezes.settlements.application.ai.inference.grounding;

import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import java.util.List;
import java.util.Map;

/**
 * Spatial grounding for an inference request: the sites a villager has sensed, by site token. An empty snapshot is
 * valid and still serializes its sites member.
 */
@Builder
@Getter
public final class Snapshot {

    @Singular("site")
    private final Map<String, List<int[]>> sites;

}
