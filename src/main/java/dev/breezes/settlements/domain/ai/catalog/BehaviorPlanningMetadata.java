package dev.breezes.settlements.domain.ai.catalog;

import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;
import net.minecraft.tags.TagKey;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;

/**
 * Describes a catalog behavior: what it is, what it costs, and where a plan may use it.
 * <p>
 * Which professions can use a behavior is declared in {@link ProfessionBehaviorPool}, not here.
 * <p>
 * Behavior {@link #key}s must be stable: they are persisted inside serialized plans, and renaming a key breaks saved
 * plans.
 */
@Builder
@Getter
public class BehaviorPlanningMetadata {

    private final BehaviorKey key;
    private final String displayName;
    private final String description;
    private final BehaviorCategory category;
    private final WorkIntensity intensity;

    @Singular
    private final Set<BehaviorChannel> requiredChannels;

    @Singular
    private final Set<String> relevantMemoryHints;

    @Singular
    private final Set<String> producedObservationHints;

    private final GameTicks estimatedDuration;

    /**
     * Where a plan may name this behavior; empty means no plan names it. Uses say nothing about whether the mod also
     * starts the behavior on its own.
     */
    @Singular
    private final Set<InvocationUse> planUses;

    /**
     * A tag whose members, in the tag's registry (entity types, blocks, or items), are the target types a plan
     * may name in a target filter for this behavior. Null means the behavior accepts no target filter.
     */
    @Nullable
    private final TagKey<?> targetEligibilityTag;

    /**
     * Per-behavior ceiling on real elapsed run time. When a run of the behavior reaches this duration
     * the foreground executor force-stops it, so the villager's remaining day can continue. Expressed in {@link ClockTicks} (real
     * elapsed time) rather than {@link GameTicks} (in-game time) because the ceiling is
     * anchored to wall-clock feel, not to how fast the Minecraft day advances.
     * <p>
     * Long-running behaviors should override this with a generous value.
     * The default is appropriate for most navigation and interaction behaviors.
     */
    @Builder.Default
    private final ClockTicks maxRunDuration = ClockTicks.minutes(2);

    private final String preconditionSummary;
    private final boolean interruptible;

    /**
     * Returns {@code true} if this behavior and {@code other} could run concurrently —
     * i.e. their required {@link BehaviorChannel} sets are disjoint.
     */
    public boolean isChannelCompatibleWith(BehaviorPlanningMetadata other) {
        return Collections.disjoint(this.requiredChannels, other.requiredChannels);
    }

    /**
     * TODO: [agent] tune this
     * Formats this descriptor as a single-line string for the SIS planner's
     * available-actions section.
     * <p>
     * Format: {@code [INTENSITY_TAG] key — description (~N minutes)}
     */
    public String toPromptLine() {
        return "[%s] %s — %s (~%d minutes)"
                .formatted(this.intensityTag(), this.key.id(), this.description, this.estimatedDuration.getAsGameMinutes());
    }

    private String intensityTag() {
        return switch (this.intensity) {
            case HEAVY -> "HEAVY WORK";
            case LIGHT -> "LIGHT WORK";
            case NONE -> this.category.name().replace('_', ' ');
        };
    }

}
