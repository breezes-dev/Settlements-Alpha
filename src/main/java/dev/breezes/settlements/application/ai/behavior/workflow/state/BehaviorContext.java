package dev.breezes.settlements.application.ai.behavior.workflow.state;

import dev.breezes.settlements.application.ai.behavior.teardown.TeardownScope;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorDeedLedger;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.domain.ai.brain.ISettlementsBrainEntity;
import lombok.Getter;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Represents the context of a behavior, including:
 * - the initiator (entity) of the behavior
 * - the states (facts) for the behavior
 * - the teardown scope for tracking world artifacts
 * - the channel for reporting timing facts to the runtime
 */
public class BehaviorContext<T extends ISettlementsBrainEntity> {

    @Getter
    private final T initiator;

    private final Map<BehaviorStateType, BehaviorState> states;

    @Getter
    private final TeardownScope teardownScope;

    private final BehaviorCadenceReports cadenceReports;

    public BehaviorContext(@Nonnull T initiator, @Nonnull BehaviorCadenceReports cadenceReports) {
        this.initiator = initiator;
        this.cadenceReports = cadenceReports;
        this.states = new EnumMap<>(BehaviorStateType.class);
        this.teardownScope = new TeardownScope();
    }

    public <S extends BehaviorState> Optional<S> getState(@Nonnull BehaviorStateType type, @Nonnull Class<S> castTo) {
        if (type.getClazz() != castTo) {
            throw new IllegalArgumentException("The type of the state does not match the cast type");
        }
        return Optional.ofNullable(castTo.cast(this.states.get(type)));
    }

    public void setState(@Nonnull BehaviorStateType type, @Nonnull BehaviorState state) {
        this.states.put(type, state);
    }

    public void clearState(@Nonnull BehaviorStateType type) {
        this.states.remove(type);
    }

    /**
     * Reports that the behavior committed its effect. Call when the effect takes hold, not when its presentation ends.
     */
    public void reportEffectCommitted() {
        this.cadenceReports.reportEffectCommitted();
    }

    /**
     * Reports that the behavior could not do its work.
     */
    public void reportAttemptFailed() {
        this.cadenceReports.reportAttemptFailed();
    }

    public BehaviorOutcome declarePrimaryDeed(@Nonnull BehaviorOutcome primary) {
        return this.ledger().declarePrimary(primary);
    }

    public BehaviorOutcome addSecondaryDeed(@Nonnull BehaviorOutcome secondary) {
        return this.ledger().addSecondary(secondary);
    }

    public Optional<BehaviorOutcome> primaryDeed() {
        return this.deedLedger().flatMap(BehaviorDeedLedger::primary);
    }

    public Optional<BehaviorDeedLedger> deedLedger() {
        return this.getState(BehaviorStateType.BEHAVIOR_OUTCOME, BehaviorDeedLedger.class);
    }

    private BehaviorDeedLedger ledger() {
        return this.deedLedger().orElseGet(() -> {
            BehaviorDeedLedger newLedger = new BehaviorDeedLedger();
            this.setState(BehaviorStateType.BEHAVIOR_OUTCOME, newLedger);
            return newLedger;
        });
    }

    public ServerLevel getLevel() {
        return (ServerLevel) this.initiator.getMinecraftEntity().level();
    }

}
