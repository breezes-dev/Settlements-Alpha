package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A code-owned rule with configurable admission, cadence, and request.
 */
public final class FakeSituationalRule implements CodeOwnedSituationalRule {

    private final SituationalTier tier;
    private final SituationalAdmissionMode admissionMode;
    private final ClockTicks probeInterval;
    private final boolean admitsActivities;
    private SituationalCadence cadence = SituationalCadence.NONE;
    @Nullable
    private SituationalRequest request;

    public FakeSituationalRule(SituationalTier tier, SituationalAdmissionMode admissionMode, ClockTicks probeInterval) {
        this(tier, admissionMode, probeInterval, true);
    }

    public FakeSituationalRule(SituationalTier tier, boolean admitsActivities) {
        this(tier, SituationalAdmissionMode.MAY_INTERRUPT, ClockTicks.of(5), admitsActivities);
    }

    private FakeSituationalRule(SituationalTier tier,
                                SituationalAdmissionMode admissionMode,
                                ClockTicks probeInterval,
                                boolean admitsActivities) {
        this.tier = tier;
        this.admissionMode = admissionMode;
        this.probeInterval = probeInterval;
        this.admitsActivities = admitsActivities;
    }

    public FakeSituationalRule(SituationalTier tier) {
        this(tier, SituationalAdmissionMode.MAY_INTERRUPT, ClockTicks.of(5));
    }

    @Override
    public SituationalTier tier() {
        return this.tier;
    }

    @Override
    public SituationalAdmissionMode admissionMode() {
        return this.admissionMode;
    }

    @Override
    public ClockTicks probeInterval() {
        return this.probeInterval;
    }

    /**
     * Gives the rule the cadence it declares, and returns the rule.
     */
    public FakeSituationalRule withCadence(SituationalCadence cadence) {
        this.cadence = cadence;
        return this;
    }

    FakeSituationalRule withRequest(BehaviorKey key) {
        this.request = new SituationalRequest.CatalogBehavior(key);
        return this;
    }

    @Override
    public SituationalCadence cadence() {
        return this.cadence;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return this.admitsActivities;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        return this.request;
    }

}
