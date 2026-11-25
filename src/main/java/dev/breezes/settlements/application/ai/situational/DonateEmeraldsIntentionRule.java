package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.donation.DonationScanner;
import dev.breezes.settlements.application.ai.execution.InteractionCategory;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Lets a solvent villager act on an adopted intention to give emeralds to the neediest unclaimed neighbor it senses
 * during free time.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class DonateEmeraldsIntentionRule implements IntentionSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(10);
    private static final ClockTicksRange SPACING_FROM_EFFECT = ClockTicksRange.between(ClockTicks.minutes(5), ClockTicks.minutes(10));
    private static final ClockTicksRange FAILED_ATTEMPT_THROTTLE = ClockTicksRange.between(ClockTicks.minutes(1), ClockTicks.minutes(2));

    private static final SituationalCadence CADENCE = SituationalCadence.spacedFromEffect(BehaviorKey.DONATE_EMERALDS, SPACING_FROM_EFFECT)
            .withFailedAttemptThrottle(FAILED_ATTEMPT_THROTTLE);

    private final DonationScanner scanner;

    @Override
    public BehaviorKey behaviorKey() {
        return BehaviorKey.DONATE_EMERALDS;
    }

    @Override
    public SituationalTier tier() {
        return SituationalTier.OPPORTUNISTIC;
    }

    @Override
    public SituationalAdmissionMode admissionMode() {
        return SituationalAdmissionMode.WHEN_FREE;
    }

    @Override
    public ClockTicks probeInterval() {
        return PROBE_INTERVAL;
    }

    @Override
    public SituationalCadence cadence() {
        return CADENCE;
    }

    @Override
    public Optional<InteractionCategory> claimCategory() {
        return Optional.of(InteractionCategory.DONATION);
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity == Activity.WORK || activity == Activity.MEET || activity == Activity.IDLE;
    }

    @Override
    @Nullable
    public SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level,
                                                       @Nonnull BaseVillager villager,
                                                       @Nonnull BehaviorInvocation invocation) {
        BaseVillager recipient = this.scanner.findNeediestUnclaimedRecipient(villager, level.getGameTime(),
                new CivilDateTime(level.getDayTime()));
        if (recipient == null) {
            return null;
        }
        return new SituationalRequest.CatalogBehavior(invocation.behaviorKey(), recipient);
    }

}
