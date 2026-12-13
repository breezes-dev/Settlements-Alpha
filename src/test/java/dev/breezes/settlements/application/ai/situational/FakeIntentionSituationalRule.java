package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * An intention rule that tests the adopted invocation without Minecraft state.
 */
public final class FakeIntentionSituationalRule implements IntentionSituationalRule {

    private final BehaviorKey behaviorKey;
    private final SituationalTier tier;
    private final ClockTicks probeInterval;
    private Predicate<BehaviorInvocation> trigger = invocation -> true;
    private SituationalCadence cadence = SituationalCadence.NONE;
    private boolean admitsActivity = true;

    public FakeIntentionSituationalRule(BehaviorKey behaviorKey, SituationalTier tier, ClockTicks probeInterval) {
        this.behaviorKey = behaviorKey;
        this.tier = tier;
        this.probeInterval = probeInterval;
    }

    FakeIntentionSituationalRule withTrigger(Predicate<BehaviorInvocation> trigger) {
        this.trigger = trigger;
        return this;
    }

    FakeIntentionSituationalRule refusingEveryActivity() {
        this.admitsActivity = false;
        return this;
    }

    FakeIntentionSituationalRule withCadence(SituationalCadence cadence) {
        this.cadence = cadence;
        return this;
    }

    @Override
    public BehaviorKey behaviorKey() {
        return this.behaviorKey;
    }

    @Override
    public SituationalTier tier() {
        return this.tier;
    }

    @Override
    public SituationalAdmissionMode admissionMode() {
        return SituationalAdmissionMode.WHEN_FREE;
    }

    @Override
    public ClockTicks probeInterval() {
        return this.probeInterval;
    }

    @Override
    public SituationalCadence cadence() {
        return this.cadence;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return this.admitsActivity;
    }

    @Override
    @Nullable
    public SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level,
                                                       @Nonnull BaseVillager villager,
                                                       @Nonnull BehaviorInvocation invocation) {
        return this.trigger.test(invocation) ? new SituationalRequest.CatalogBehavior(this.behaviorKey) : null;
    }

}
