package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.ForegroundAction;
import dev.breezes.settlements.application.ai.threat.CombatOption;
import dev.breezes.settlements.application.ai.threat.CombatSelection;
import dev.breezes.settlements.application.ai.threat.IThreatResponse;
import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.behavior.model.BehaviorStatus;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.perception.SensedEntity;
import dev.breezes.settlements.domain.ai.threat.ThreatVerdict;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;
import java.util.UUID;

/**
 * A villager's fight as a foreground action: successive combat actions, one at a time, each launched from the
 * villager's current combat selection.
 * <p>
 * The action remains in progress between combat actions, keeping movement and interaction reserved so ordinary
 * behavior cannot resume mid-fight. It finishes once the threat verdict leaves COMBAT or a combat action throws.
 */
@CustomLog(topic = "planning")
final class CombatForegroundAction implements ForegroundAction {

    /**
     * Bounds one combat action, so a wedged action is replaced instead of holding the fight.
     */
    private static final ClockTicks ACTION_MAX_DURATION = ClockTicks.seconds(60);

    // Villagers can keep talking while they fight, so SOCIAL and COGNITION stay free
    private static final Set<BehaviorChannel> OCCUPIED_CHANNELS =
            Set.of(BehaviorChannel.MOVEMENT, BehaviorChannel.INTERACTION);

    /**
     * Shown while no combat action runs, since the fight continues between actions.
     */
    private static final BehaviorDisplayMetadata FIGHTING_DISPLAY_INFO = BehaviorDisplayMetadata.builder()
            .displayNameKey("ui.settlements.behavior.combat.fighting")
            .iconItemId(ResourceLocation.withDefaultNamespace("iron_sword"))
            .build();

    private final BaseVillager villager;

    @Nullable
    private IBehavior<BaseVillager> action;

    /**
     * The option that created the running action; null exactly when no action runs.
     */
    @Nullable
    private CombatOption actionOption;

    /**
     * The target the running action was launched against; null exactly when no action runs.
     */
    @Nullable
    private UUID actionTargetId;

    private int actionElapsedTicks;

    /**
     * The hostile this action last pointed the villager's look target at; null when it set none.
     */
    @Nullable
    private LivingEntity facedHostile;

    private boolean ended;

    CombatForegroundAction(@Nonnull BaseVillager villager) {
        this.villager = villager;
    }

    @Override
    public boolean checkPreconditions() {
        return true;
    }

    @Override
    public void start() {
        // Do nothing
    }

    /**
     * Ends the fight once the verdict leaves COMBAT or an action throws.
     * An action past its time ceiling is replaced, not ended.
     */
    @Override
    public void advanceOneTick() {
        if (this.ended) {
            return;
        }

        IThreatResponse threats = this.villager.getSettlementsBrain().threats();
        CombatSelection selection = threats.selection();
        if (selection == null) {
            if (threats.verdict() == ThreatVerdict.COMBAT) {
                // A revoked selection, whose replacement is already due; relaunching it would only be refused again
                this.lookAtNearestAwareHostile();
            } else {
                this.ended = true;
            }
            return;
        }

        if (this.action != null) {
            if (!this.shouldReplaceAction(selection)) {
                this.tickAction();
                return;
            }
            // Discharged in full before anything replaces it, so two actions never hold the villager at once
            this.stopAction();
        }

        LivingEntity target = this.resolveTarget(selection);
        if (target == null) {
            this.lookAtNearestAwareHostile();
            return;
        }

        this.launchAction(selection.option(), target);
    }

    @Override
    public void stop() {
        if (this.action != null) {
            this.stopAction();
        }

        if (this.facedHostile != null) {
            // The facing is this action's own, so it must not outlive the fight
            this.villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
            this.facedHostile = null;
        }
    }

    @Override
    public boolean hasFinished() {
        return this.ended;
    }

    @Override
    public Set<BehaviorChannel> occupiedChannels() {
        return OCCUPIED_CHANNELS;
    }

    @Override
    public BehaviorDisplayMetadata displayInfo() {
        return this.actionOption != null ? this.actionOption.displayInfo() : FIGHTING_DISPLAY_INFO;
    }

    @Override
    public BehaviorCategory category() {
        return BehaviorCategory.COMBAT;
    }

    @Override
    public boolean isInterruptible() {
        return false;
    }

    @Override
    public String diagnosticId() {
        return "combat";
    }

    private ServerLevel level() {
        return (ServerLevel) this.villager.level();
    }

    private boolean shouldReplaceAction(@Nonnull CombatSelection selection) {
        if (this.action.getStatus() == BehaviorStatus.STOPPED) {
            return true;
        }

        // Only the assessment's approved option may act against its approved target, so a changed selection retires the
        // running action
        if (selection.option() != this.actionOption
                || (selection.targetId() != null && !selection.targetId().equals(this.actionTargetId))) {
            return true;
        }

        if (this.actionElapsedTicks >= ACTION_MAX_DURATION.getTicksAsInt()) {
            log.warn("Combat action exceeded max duration ({} ticks) for villager {}; replacing it",
                    ACTION_MAX_DURATION.getTicksAsInt(), this.villager.getUUID());
            return true;
        }

        return false;
    }

    private void tickAction() {
        this.actionElapsedTicks += 1;
        try {
            this.action.tick(1, this.level(), this.villager);
        } catch (Exception e) {
            log.error("Combat action threw during tick for villager {}; ending combat execution", this.villager.getUUID(), e);
            // Signal completion so a failed tick still follows the normal stop() cleanup contract.
            this.ended = true;
        }
    }

    private void launchAction(@Nonnull CombatOption option, @Nonnull LivingEntity target) {
        IBehavior<BaseVillager> next;
        try {
            next = option.createBehavior(target);
            if (!next.checkPreconditions(this.level(), this.villager)) {
                // The action could not take what it needs, such as a shared weapon, so the choice is stale
                this.villager.getSettlementsBrain().threats().revokeSelection();
                return;
            }
            next.start(this.level(), this.villager);
        } catch (Exception e) {
            log.error("Combat action threw during start for villager {}; ending combat execution", this.villager.getUUID(), e);
            this.ended = true;
            return;
        }

        // The action now directs the villager's gaze itself
        this.facedHostile = null;
        this.action = next;
        this.actionOption = option;
        this.actionTargetId = target.getUUID();
        this.actionElapsedTicks = 0;
    }

    private void stopAction() {
        // Avoid repeating teardown after natural completion
        if (this.action.getStatus() != BehaviorStatus.STOPPED) {
            this.action.stop(this.level(), this.villager);
        }
        this.action = null;
        this.actionOption = null;
        this.actionTargetId = null;
    }

    /**
     * Get the selection's target if it is alive and within reach; otherwise null.
     */
    @Nullable
    private LivingEntity resolveTarget(@Nonnull CombatSelection selection) {
        UUID targetId = selection.targetId();
        if (targetId == null) {
            return null;
        }

        // The selection is only as fresh as the last assessment, so its target may have died or moved off since
        if (!(this.level().getEntity(targetId) instanceof LivingEntity target) || !target.isAlive()) {
            return null;
        }

        double reach = selection.option().reachBlocks();
        return this.villager.distanceToSqr(target) <= reach * reach ? target : null;
    }

    private void lookAtNearestAwareHostile() {
        PerceivedEntities hostiles = this.villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_HOSTILES)
                .orElse(PerceivedEntities.empty());
        // Nearest first, so the first live entry is the nearest live hostile
        for (SensedEntity sensed : hostiles.entities()) {
            LivingEntity hostile = sensed.entity();
            if (!hostile.isAlive()) {
                continue;
            }

            Brain<Villager> brain = this.villager.getBrain();
            // Set only when the hostile changes or the look target is gone, so holding a facing allocates nothing
            if (hostile != this.facedHostile || !brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)) {
                brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(hostile, true));
                this.facedHostile = hostile;
            }
            return;
        }
    }

}
