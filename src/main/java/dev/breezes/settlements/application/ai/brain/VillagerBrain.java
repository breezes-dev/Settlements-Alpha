package dev.breezes.settlements.application.ai.brain;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.planning.DailyPlanningState;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionState;
import dev.breezes.settlements.application.ai.situational.SituationalProbeClocks;
import dev.breezes.settlements.application.ai.threat.IThreatResponse;
import dev.breezes.settlements.application.ai.threat.ThreatAssessmentState;
import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.domain.ai.execution.ExecutionFeedbackLog;
import dev.breezes.settlements.domain.ai.execution.VillagerDayRecord;
import dev.breezes.settlements.domain.ai.memory.MemoryAccess;
import dev.breezes.settlements.domain.ai.memory.MemoryType;
import dev.breezes.settlements.domain.ai.memory.SensedSiteReport;
import dev.breezes.settlements.domain.ai.memory.SettlementsMemoryStore;
import dev.breezes.settlements.domain.ai.sensors.ISensor;
import dev.breezes.settlements.domain.ai.threat.ThreatVerdict;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.util.RandomUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class VillagerBrain implements IVillagerBrain {

    private final BaseVillager villager;
    private final MemoryAccess access;
    private final ThreatAssessmentState threats;
    private final BehaviorCadenceFacts cadenceFacts;
    private final ForegroundActionExecutionState foregroundExecution;
    private final AgendaExecutionState agendaExecution;
    private final DailyPlanningState dailyPlanning;
    private final SituationalIntentionState situationalIntentions;
    private final SituationalProbeClocks situationalProbeClocks;
    private final ExecutionFeedbackLog executionFeedback;
    private final VillagerDayRecord dayRecord;
    private final ActivityArbiter activityArbiter;

    private List<ISensor<BaseVillager>> sensors;

    public VillagerBrain(@Nonnull BaseVillager villager) {
        this.villager = villager;
        this.access = new VillagerMemoryAccess(villager);
        this.threats = new ThreatAssessmentState();
        this.cadenceFacts = new BehaviorCadenceFacts(RandomUtil.RANDOM);
        this.foregroundExecution = new ForegroundActionExecutionState(this.cadenceFacts);
        this.agendaExecution = new AgendaExecutionState(RandomUtil.RANDOM);
        this.dailyPlanning = new DailyPlanningState();
        this.situationalIntentions = new SituationalIntentionState();
        this.situationalProbeClocks = new SituationalProbeClocks(RandomUtil.RANDOM);
        this.executionFeedback = new ExecutionFeedbackLog();
        this.dayRecord = new VillagerDayRecord();
        this.activityArbiter = new ActivityArbiter(villager);
        this.sensors = List.of();
    }

    /**
     * Builds this villager's sensors from the server graph and starts day record coverage at the current civil time.
     *
     * @throws IllegalStateException if the server component is unavailable
     */
    @Override
    public void initialize() {
        this.sensors = SettlementsDagger.serverOrThrow()
                .villagerSensorFactories()
                .stream()
                .map(factory -> factory.create(this.villager))
                .toList();
        this.dayRecord.startCoverageAt(new CivilDateTime(this.villager.level().getDayTime()));
    }

    @Override
    public void preVanillaAiStep() {
        ServerComponent server = SettlementsDagger.serverOrThrow();
        server.threatAssessor().tick(this.villager, this.threats);
        if (!this.villager.isBaby()) {
            // Before the activity is derived, so it reads the bundle adopted this tick
            Level level = this.villager.level();
            server.dailyPlanningLifecycle().tick(this.villager, level.getGameTime(), level.getDayTime());
        }
        // After the assessment, so the activity answers this tick's verdict
        this.activityArbiter.tick(Objects.requireNonNullElse(this.threats.verdict(), ThreatVerdict.HOLD));
    }

    @Override
    public void postVanillaAiStep() {
        Level level = this.villager.level();
        for (ISensor<BaseVillager> sensor : this.sensors) {
            // One call per server tick, so each sensor advances by exactly one
            sensor.tick(1, level, this.villager);
        }
    }

    @Override
    public IThreatResponse threats() {
        return this.threats;
    }

    @Override
    public ForegroundActionExecutionState foregroundExecution() {
        return this.foregroundExecution;
    }

    @Override
    public ActivityArbiter activity() {
        return this.activityArbiter;
    }

    @Override
    public AgendaExecutionState agendaExecution() {
        return this.agendaExecution;
    }

    @Override
    public DailyPlanningState dailyPlanning() {
        return this.dailyPlanning;
    }

    @Override
    public BehaviorCadenceFacts cadenceFacts() {
        return this.cadenceFacts;
    }

    @Override
    public SituationalIntentionState situationalIntentions() {
        return this.situationalIntentions;
    }

    @Override
    public SituationalProbeClocks situationalProbeClocks() {
        return this.situationalProbeClocks;
    }

    @Override
    public ExecutionFeedbackLog executionFeedback() {
        return this.executionFeedback;
    }

    @Override
    public VillagerDayRecord dayRecord() {
        return this.dayRecord;
    }

    @Override
    public <T> Optional<T> getMemory(@Nonnull MemoryType<T> type) {
        return type.read(this.access);
    }

    @Override
    public <T> void setMemory(@Nonnull MemoryType<T> type, @Nonnull T value) {
        type.write(this.access, value);
    }

    @Override
    public <T> void setMemory(@Nonnull MemoryType<T> type, @Nonnull T value, @Nonnull ClockTicks expiration) {
        type.write(this.access, value, expiration.getTicks());
    }

    @Override
    public void clearMemory(@Nonnull MemoryType<?> type) {
        type.clear(this.access);
    }

    @Override
    public void updateSites(@Nonnull MemoryType.DecayingSpatialMemoryType type,
                            @Nonnull SensedSiteReport report,
                            long nowTick) {
        this.access.decayingStore().updateSpatialSites(type, report, nowTick);
    }

    /**
     * Exposes a villager's memory stores and current world context through {@link MemoryAccess}.
     * World context queries reflect the villager's current level.
     */
    private static final class VillagerMemoryAccess implements MemoryAccess {

        private final BaseVillager villager;

        private VillagerMemoryAccess(BaseVillager villager) {
            this.villager = villager;
        }

        @Override
        public <T> Optional<T> vanillaGet(MemoryModuleType<T> module) {
            return this.villager.getBrain().getMemory(module);
        }

        @Override
        public <T> void vanillaSet(MemoryModuleType<T> module, T value) {
            this.villager.getBrain().setMemory(module, value);
        }

        @Override
        public <T> void vanillaSet(MemoryModuleType<T> module, T value, long expirationTicks) {
            this.villager.getBrain().setMemoryWithExpiry(module, value, expirationTicks);
        }

        @Override
        public void vanillaErase(MemoryModuleType<?> module) {
            this.villager.getBrain().eraseMemory(module);
        }

        @Override
        public SettlementsMemoryStore decayingStore() {
            return this.villager.getData(AttachmentRegistry.SETTLEMENTS_MEMORY_STORE);
        }

        @Override
        @Nullable
        public ResourceKey<Level> serverDimensionOrNull() {
            Level level = this.villager.level();
            if (!(level instanceof ServerLevel serverLevel)) {
                return null;
            }

            return serverLevel.dimension();
        }

        @Override
        public long nowTick() {
            return this.villager.level().getGameTime();
        }

    }

}
