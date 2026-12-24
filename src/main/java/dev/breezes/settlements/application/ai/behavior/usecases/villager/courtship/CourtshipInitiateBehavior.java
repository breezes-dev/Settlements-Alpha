package dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.teardown.ReleaseHomePoiObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.TemporaryArtifactHandle;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.TargetState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.Targetable;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StageKey;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StepResult;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.NavigateToTargetStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.StayCloseStep;
import dev.breezes.settlements.application.ai.courtship.BedReservationService;
import dev.breezes.settlements.application.ai.courtship.ChoreographyTimeline;
import dev.breezes.settlements.application.ai.courtship.CourtshipChoreographyLibrary;
import dev.breezes.settlements.application.ai.courtship.CourtshipCloseReason;
import dev.breezes.settlements.application.ai.courtship.CourtshipConstants;
import dev.breezes.settlements.application.ai.courtship.CourtshipPhase;
import dev.breezes.settlements.application.ai.courtship.CourtshipSelfMemoryRecorder;
import dev.breezes.settlements.application.ai.courtship.CourtshipSession;
import dev.breezes.settlements.application.ai.courtship.CourtshipSessionRegistry;
import dev.breezes.settlements.application.settlement.membership.SettlementMembershipService;
import dev.breezes.settlements.bootstrap.registry.memory.MemoryModuleTypeRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.EventOutcome;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@CustomLog(topic = "behavior")
public final class CourtshipInitiateBehavior extends VillagerStateMachineBehavior {

    public enum Stage implements StageKey {
        SCAN_AND_INVITE,
        WAIT_FOR_ACCEPT,
        APPROACH,
        COURTSHIP,
        BIRTH,
        CLOSED,
    }

    private final CourtshipInitiateConfig config;
    private final CourtshipSessionRegistry sessionRegistry;
    private final BedReservationService bedReservationService;
    private final CourtshipPresenter courtshipPresenter;
    private final CourtshipChoreographyLibrary choreographyLibrary;
    private final CourtshipSelfMemoryRecorder selfMemoryRecorder;
    private final SettlementMembershipService membershipService;

    @Nullable
    private UUID activeSessionId;

    public CourtshipInitiateBehavior(@Nonnull CourtshipInitiateConfig config,
                                     @Nonnull BehaviorSupport support,
                                     @Nonnull CourtshipSessionRegistry sessionRegistry,
                                     @Nonnull BedReservationService bedReservationService,
                                     @Nonnull CourtshipPresenter courtshipPresenter,
                                     @Nonnull CourtshipChoreographyLibrary choreographyLibrary,
                                     @Nonnull CourtshipSelfMemoryRecorder selfMemoryRecorder,
                                     @Nonnull SettlementMembershipService membershipService) {
        super(log, support);
        this.config = config;
        this.sessionRegistry = sessionRegistry;
        this.bedReservationService = bedReservationService;
        this.courtshipPresenter = courtshipPresenter;
        this.choreographyLibrary = choreographyLibrary;
        this.selfMemoryRecorder = selfMemoryRecorder;
        this.membershipService = membershipService;

        this.preconditions.add(this.canInitiateCourtship());
        // A resting partner stops answering, so continuing the approach would lead the initiator to the bed
        this.continueConditions.add(ICondition.named("ReceiverStillUpBeforeCourtship", this::isReceiverStillAvailable));
        this.initializeStateMachine(this.createControlStep(), Stage.CLOSED);
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        context.declarePrimaryDeed(BehaviorOutcome.silent());
        this.activeSessionId = null;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();

        if (this.activeSessionId != null) {
            courtshipPresenter.presentEnd(villager, this.activeSessionId, world.getGameTime());

            this.sessionRegistry.getActiveSession(villager.getUUID()).ifPresent(session -> {
                CourtshipPhase phase = session.getPhase();
                if (phase != CourtshipPhase.COMPLETED && phase != CourtshipPhase.ABORTED) {
                    this.sessionRegistry.closeSession(session.getSessionId(), CourtshipCloseReason.EXTERNAL_CANCEL);
                }
            });
        }

        this.activeSessionId = null;
    }

    private ICondition<BaseVillager> canInitiateCourtship() {
        return ICondition.named("can initiate courtship", villager -> selectCandidate(villager).isPresent());
    }

    /**
     * Returns whether the approach may continue. Only a resting receiver during the invitation, acceptance, or
     * approach blocks it. A missing session or receiver passes this check.
     */
    private boolean isReceiverStillAvailable(@Nonnull BaseVillager presenter) {
        CourtshipSession session = this.currentSession(presenter).orElse(null);
        if (session == null) {
            return true;
        }

        return switch (session.getPhase()) {
            case INVITE_SENT, ACCEPTED, APPROACH -> resolveParticipant(presenter.level(), session.getReceiverId())
                    .filter(BaseVillager::isResting)
                    .isEmpty();
            // The dance checks both villagers itself on every tick
            case COURTSHIP, BIRTH, COMPLETED, ABORTED -> true;
        };
    }

    /**
     * The first eligible partner's UUID, or empty if none qualifies. The same eligibility rules apply when checking
     * for a partner and when choosing one to invite.
     */
    private Optional<UUID> selectCandidate(@Nonnull BaseVillager villager) {
        if (this.sessionRegistry.getActiveSession(villager.getUUID()).isPresent()) {
            return Optional.empty();
        }
        if (!villager.canBreed()) {
            return Optional.empty();
        }

        List<UUID> candidates = villager.getBrain()
                .getMemory(MemoryModuleTypeRegistry.WILLING_COURTSHIP_PARTNERS.get())
                .orElse(List.of());

        return candidates.stream()
                // Only the villager with the lower UUID can initiate, so the pair cannot send competing invitations
                .filter(candidateId -> villager.getUUID().compareTo(candidateId) < 0)
                .filter(candidateId -> this.sessionRegistry.getActiveSession(candidateId).isEmpty())
                .filter(candidateId -> !this.sessionRegistry.hasInviteFor(candidateId))
                .filter(candidateId -> {
                    // The sensor snapshot may be stale, so check the live entity before inviting
                    if (!(villager.level() instanceof ServerLevel serverLevel)) {
                        return false;
                    }
                    BaseVillager candidate = resolveParticipant(serverLevel, candidateId).orElse(null);
                    return candidate != null && candidate.canBreed();
                })
                .findFirst();
    }

    private StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("CourtshipInitiateBehavior")
                .initialStage(Stage.SCAN_AND_INVITE)
                .stageStepMap(Map.of(
                        Stage.SCAN_AND_INVITE, this::scanAndInvite,
                        Stage.WAIT_FOR_ACCEPT, this::waitForAccept,
                        Stage.APPROACH, StayCloseStep.<BaseVillager>builder()
                                .closeEnoughDistance(CourtshipConstants.CLOSE_ENOUGH_DISTANCE)
                                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 2))
                                .actionStep(this::onWithinApproachRange)
                                .build(),
                        Stage.COURTSHIP, StayCloseStep.<BaseVillager>builder()
                                .closeEnoughDistance(CourtshipConstants.DRIFT_DISTANCE)
                                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 2))
                                .actionStep(this::tickCourtship)
                                .build(),
                        Stage.BIRTH, this::birth
                ))
                .nextStage(Stage.CLOSED)
                .build();
    }

    private StepResult scanAndInvite(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager self = context.getInitiator().getMinecraftEntity();
        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return StepResult.fail("not-server-level");
        }

        UUID partnerId = selectCandidate(self).orElse(null);
        if (partnerId == null) {
            return StepResult.complete();
        }

        BaseVillager partner = resolveParticipant(serverLevel, partnerId).orElse(null);
        if (partner == null) {
            return StepResult.complete();
        }

        // The duration is provisional until the dance is chosen at the start of courtship
        int placeholderDuration = 300;
        CourtshipSession session = this.sessionRegistry.sendInvite(self, partner, placeholderDuration, self.level().getGameTime());
        this.activeSessionId = session.getSessionId();

        return StepResult.transition(Stage.WAIT_FOR_ACCEPT);
    }

    private StepResult waitForAccept(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager self = context.getInitiator().getMinecraftEntity();
        CourtshipSession session = currentSession(self).orElse(null);
        if (session == null) {
            return StepResult.complete();
        }

        CourtshipPhase phase = session.getPhase();
        if (phase != CourtshipPhase.ACCEPTED) {
            // Without a timeout, an unanswered invitation could keep the initiator waiting forever
            long now = self.level().getGameTime();
            long inviteTimeoutTicks = ClockTicks.seconds(CourtshipSessionRegistry.INVITE_TIMEOUT_SECONDS).getTicks();
            if ((now - session.getPhaseEnteredGameTime()) > inviteTimeoutTicks) {
                return doAbort(self, session, CourtshipCloseReason.TIMEOUT);
            }
            return StepResult.noOp();
        }

        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return doAbort(self, session, CourtshipCloseReason.EXTERNAL_CANCEL);
        }

        BaseVillager partner = resolveParticipant(serverLevel, session.getReceiverId()).orElse(null);
        if (partner == null) {
            return doAbort(self, session, CourtshipCloseReason.ABORTED_PARTNER_GONE);
        }

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(partner)));
        session.transitionTo(CourtshipPhase.APPROACH, self.level().getGameTime());
        return StepResult.transition(Stage.APPROACH);
    }

    private StepResult onWithinApproachRange(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager self = context.getInitiator().getMinecraftEntity();
        CourtshipSession session = currentSession(self).orElse(null);
        if (session == null) {
            return StepResult.complete();
        }

        // Store the selected choreography so both villagers can use the same routine
        int choreographyId = this.choreographyLibrary.selectRandom(self.getRandom());
        session.setChoreographyId(choreographyId);

        ChoreographyTimeline timeline = this.choreographyLibrary.get(choreographyId);
        long now = self.level().getGameTime();
        session.beginCourtship(now, (int) timeline.totalDurationTicks());

        courtshipPresenter.presentApproach(session, self);
        return StepResult.transition(Stage.COURTSHIP);
    }

    private StepResult tickCourtship(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager self = context.getInitiator().getMinecraftEntity();
        CourtshipSession session = currentSession(self).orElse(null);
        if (session == null) {
            return StepResult.complete();
        }

        if (!self.canBreed()) {
            return doAbort(self, session, CourtshipCloseReason.ABORTED_WILLINGNESS);
        }

        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return doAbort(self, session, CourtshipCloseReason.EXTERNAL_CANCEL);
        }

        BaseVillager partner = resolveParticipant(serverLevel, session.getReceiverId()).orElse(null);
        if (partner == null || !partner.canBreed()) {
            return doAbort(self, session, CourtshipCloseReason.ABORTED_PARTNER_GONE);
        }

        ChoreographyTimeline timeline = this.choreographyLibrary.get(session.getChoreographyId());
        long elapsed = self.level().getGameTime() - session.getCourtshipStartGameTime();

        // The current beat is the last one that has started, even if several boundaries passed between ticks
        int targetBeat = 0;
        for (int i = timeline.beatCount() - 1; i >= 0; i--) {
            if (timeline.beatStartTick(i, 0) <= elapsed) {
                targetBeat = i;
                break;
            }
        }

        if (targetBeat > session.getCurrentBeatIndex()) {
            session.advanceBeat(targetBeat);
            courtshipPresenter.presentBeat(session, self, targetBeat);
        }

        if (elapsed >= timeline.totalDurationTicks()) {
            session.transitionTo(CourtshipPhase.BIRTH, self.level().getGameTime());
            return StepResult.transition(Stage.BIRTH);
        }

        return StepResult.noOp();
    }

    private StepResult birth(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager self = context.getInitiator().getMinecraftEntity();
        CourtshipSession session = currentSession(self).orElse(null);
        if (session == null) {
            return StepResult.complete();
        }

        if (session.isResolved()) {
            return StepResult.complete();
        }

        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return doAbort(self, session, CourtshipCloseReason.EXTERNAL_CANCEL);
        }

        BaseVillager partner = resolveParticipant(serverLevel, session.getReceiverId()).orElse(null);
        if (partner == null) {
            return doAbort(self, session, CourtshipCloseReason.ABORTED_PARTNER_GONE);
        }

        // Roll before reserving beds so a failed conception cannot hold one
        boolean conceived = self.getRandom().nextFloat() < config.conceptionChancePercent() / 100.0F;
        if (!conceived) {
            return resolveChildlessDate(context, session, self, partner);
        }

        BlockPos primaryBed = this.bedReservationService.tryClaimVacantHome(serverLevel, self).orElse(null);
        if (primaryBed == null) {
            // A lack of beds must not let the pair try again immediately
            applyBreedCooldown(self, partner);
            return doAbort(self, session, CourtshipCloseReason.ABORTED_NO_BED);
        }

        // The reservation must be released if the child never takes ownership
        TemporaryArtifactHandle primaryHandle = context.getTeardownScope().track(serverLevel, new ReleaseHomePoiObligation(primaryBed));

        // Twins need a separate roll and a different bed because the first bed has no tickets left
        @Nullable BlockPos secondaryBed = null;
        @Nullable TemporaryArtifactHandle secondaryHandle = null;
        if (self.getRandom().nextFloat() < config.twinsChancePercent() / 100.0F) {
            secondaryBed = this.bedReservationService.tryClaimVacantHome(serverLevel, self).orElse(null);
            if (secondaryBed != null) {
                secondaryHandle = context.getTeardownScope().track(serverLevel, new ReleaseHomePoiObligation(secondaryBed));
            }
        }

        BaseVillager primaryChild = spawnChild(serverLevel, self, partner, primaryBed);
        if (primaryChild == null) {
            // Both beds must remain eligible for release if the first birth fails
            return doAbort(self, session, CourtshipCloseReason.ABORTED_SPAWN_FAILED);
        }

        // Once the child owns the bed, releasing its ticket would make the bed available to another villager
        this.bedReservationService.assignHome(primaryChild, serverLevel, primaryBed);
        primaryHandle.cancel(serverLevel);
        this.membershipService.inheritAtBirth(primaryChild, self, partner);

        if (secondaryBed != null) {
            BaseVillager secondaryChild = spawnChild(serverLevel, self, partner, secondaryBed);
            if (secondaryChild != null) {
                this.bedReservationService.assignHome(secondaryChild, serverLevel, secondaryBed);
                secondaryHandle.cancel(serverLevel);
                this.membershipService.inheritAtBirth(secondaryChild, self, partner);
            }
            // A failed secondary spawn leaves the reservation tracked for teardown
        }

        applyBreedCooldown(self, partner);

        session.markResolved();
        this.courtshipPresenter.presentBirth(session, self, partner);
        this.sessionRegistry.closeSession(session.getSessionId(), CourtshipCloseReason.COMPLETED);

        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.COURTSHIP_CHILD_BIRTH, null);
        outcome.recordSocialOutcome(session.getReceiverId(), session.getSessionId(), EventOutcome.SUCCESS, null, null);
        context.declarePrimaryDeed(outcome);

        return StepResult.complete();
    }

    /**
     * Completes the date and applies a breeding cooldown to both villagers. A failed conception still counts as a
     * successful courtship.
     */
    private StepResult resolveChildlessDate(@Nonnull BehaviorContext<BaseVillager> context,
                                            @Nonnull CourtshipSession session,
                                            @Nonnull BaseVillager self,
                                            @Nonnull BaseVillager partner) {
        // Immediate retries every cycle would defeat the limit on births set by the conception chance
        applyBreedCooldown(self, partner);

        session.markResolved();
        this.courtshipPresenter.presentDate(session, self, partner);
        this.sessionRegistry.closeSession(session.getSessionId(), CourtshipCloseReason.COMPLETED);

        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.COURTSHIP_DATE_COMPLETED, null);
        outcome.recordSocialOutcome(session.getReceiverId(), session.getSessionId(), EventOutcome.SUCCESS, null, null);
        context.declarePrimaryDeed(outcome);

        return StepResult.complete();
    }

    private void applyBreedCooldown(@Nonnull BaseVillager self, @Nonnull BaseVillager partner) {
        int breedCooldownTicks = ClockTicks.seconds(config.breedCooldownSeconds()).getTicksAsInt();
        self.setAge(breedCooldownTicks);
        partner.setAge(breedCooldownTicks);
    }

    /**
     * Spawns a child at the parent's position. Returns null if creation fails or the level refuses the child.
     */
    @Nullable
    private BaseVillager spawnChild(@Nonnull ServerLevel level,
                                    @Nonnull BaseVillager parent,
                                    @Nonnull AgeableMob other,
                                    @Nonnull BlockPos bed) {
        BaseVillager child = parent.getBreedOffspring(level, other);
        if (child == null) {
            return null;
        }
        child.moveTo(parent.getX(), parent.getY(), parent.getZ(), 0.0F, 0.0F);
        child.setAge(-24000);

        // A newborn has no passengers, and adding it with passengers would hide a refused spawn
        if (!level.addFreshEntity(child)) {
            return null;
        }
        return child;
    }

    private StepResult doAbort(@Nonnull BaseVillager self,
                               @Nonnull CourtshipSession session,
                               @Nonnull CourtshipCloseReason reason) {
        this.courtshipPresenter.presentAbort(session, self, reason);
        this.sessionRegistry.closeSession(session.getSessionId(), reason);

        if (reason == CourtshipCloseReason.TIMEOUT) {
            // Only the initiator can remember the silent wait because no bystander saw a response
            this.selfMemoryRecorder.recordPrivateFailure(self, session.getReceiverId(), "no one answered");
        }

        return StepResult.complete();
    }

    private Optional<CourtshipSession> currentSession(@Nonnull BaseVillager villager) {
        return this.sessionRegistry.getActiveSession(villager.getUUID())
                .filter(s -> this.activeSessionId == null || this.activeSessionId.equals(s.getSessionId()));
    }

    private static Optional<BaseVillager> resolveParticipant(@Nonnull Level level, @Nonnull UUID id) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return Optional.empty();
        }
        return Optional.ofNullable(serverLevel.getEntity(id))
                .filter(BaseVillager.class::isInstance)
                .map(BaseVillager.class::cast);
    }

}
