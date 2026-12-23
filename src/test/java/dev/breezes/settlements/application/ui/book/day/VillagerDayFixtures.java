package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Day snapshot fixtures with optional fields present or absent. Maximum-size variants use three-byte UTF-8
 * characters where allowed.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerDayFixtures {

    private static final char THREE_BYTE_CHAR = '\u4e2d';
    private static final int UNIQUE_KEY_RADIX = 1_000;
    private static final CivilDateTime TEN_BYTE_TIME = new CivilDateTime(-1L);

    /**
     * The calendar day the small fixtures are dated on.
     */
    public static final long DAY = 11L;

    // Keep ticks negative for maximum VarLong width while leaving room for civil offsets without overflow
    private static final long NEGATIVE_DAY = -300_000_000_000_000L;

    /**
     * The moment at the civil tick (ticks since midnight) of {@link #DAY}.
     */
    public static CivilDateTime at(int civilTick) {
        return atCivilTickOnDay(DAY, civilTick);
    }

    public static CivilDateTime atCivilTickOnDay(long calendarDay, int civilTick) {
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(calendarDay, civilTick));
    }

    public static VillagerDayBehavior behavior(String name) {
        return behaviorWithKeyAndLabel(name, name);
    }

    /**
     * A behavior with the supplied key and with display identifiers derived from the label.
     *
     * @param label a valid resource path that fits the wire limits with the display identifiers' prefixes
     */
    public static VillagerDayBehavior behaviorWithKeyAndLabel(String key, String label) {
        return VillagerDayBehavior.builder()
                .behaviorKey(BehaviorKey.of(key))
                .display(BehaviorDisplayMetadata.builder()
                        .displayNameKey("ui.settlements.behavior." + label)
                        .iconItemId(ResourceLocation.parse("minecraft:" + label))
                        .build())
                .build();
    }

    public static ActionRecipient recipient() {
        return ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.untranslated("Bram"))
                .build();
    }

    /**
     * Behaviors with distinct keys and display identifiers, valid at any count.
     */
    public static List<VillagerDayBehavior> distinctBehaviors(int count) {
        List<VillagerDayBehavior> behaviors = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            behaviors.add(behavior("behavior_" + i));
        }
        return behaviors;
    }

    public static VillagerDayPlan.VillagerDayPlanBuilder planBuilder() {
        return VillagerDayPlan.builder()
                .calendarDay(DAY)
                .dayType(PlanDayType.WORK_DAY)
                .author(PlanAuthor.SIS)
                .wake(at(6000))
                .bedtime(at(18000))
                .installedAt(at(6500))
                .blocks(List.of())
                .chances(List.of())
                .behaviors(List.of());
    }

    /**
     * An installed plan with each filler mode and entry kind, and with actions and intentions present on some blocks
     * and absent on others.
     */
    public static VillagerDayPlan fullPlan() {
        VillagerDayPlanBlock actionBlock = VillagerDayPlanBlock.builder()
                .anchor(at(7000))
                .action(VillagerDayIntendedBehavior.builder()
                        .behaviorIndex(0)
                        .reason("The shears are sharp today")
                        .build())
                .filler(new VillagerDayFiller(AgendaGapFillingMode.WEIGHTED_RANDOM,
                        List.of(VillagerDayFillerEntry.ofBehavior(1), VillagerDayFillerEntry.ofBreak())))
                .intention(BackgroundActivity.WORK)
                .build();
        VillagerDayPlanBlock fillerOnlyBlock = VillagerDayPlanBlock.builder()
                .anchor(at(9000))
                .action(null)
                .filler(new VillagerDayFiller(AgendaGapFillingMode.REPEAT_SEQUENCE,
                        List.of(VillagerDayFillerEntry.ofBreak(), VillagerDayFillerEntry.ofBehavior(1))))
                .intention(null)
                .build();
        VillagerDayPlanBlock ambientOnlyBlock = VillagerDayPlanBlock.builder()
                .anchor(at(11000))
                .action(null)
                .filler(VillagerDayFiller.ambientOnly())
                .intention(BackgroundActivity.REST)
                .build();
        return planBuilder()
                .author(PlanAuthor.HEURISTIC)
                .blocks(List.of(actionBlock, fillerOnlyBlock, ambientOnlyBlock))
                .chances(List.of(VillagerDayIntendedBehavior.builder().behaviorIndex(1).reason("").build()))
                .behaviors(List.of(behavior("shear_sheep"), behavior("fishing")))
                .build();
    }

    public static VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder progressBuilder() {
        return VillagerDayProgressSnapshot.builder()
                .planSerial(3)
                .standings(List.of())
                .now(null)
                .openChances(List.of())
                .noChanceReason(null);
    }

    public static VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder recordBuilder() {
        return VillagerDayRecordSnapshot.builder()
                .planSerial(3)
                .calendarDay(DAY)
                .epoch(1)
                .coverageStartedAt(null)
                .droppedEarlierEntries(false)
                .firstSequence(0)
                .entries(List.of())
                .behaviors(List.of());
    }

    /**
     * An ended action's standing, with a start exactly when the outcome implies it.
     */
    public static VillagerDayBlockStanding endedStanding(VillagerDayOutcome outcome) {
        return VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.RESOLVED)
                .actionStanding(AgendaActionStanding.ENDED)
                .actionStartedAt(outcome.impliesActionStarted() ? at(7000) : null)
                .outcome(outcome)
                .actionEndedAt(at(7500))
                .build();
    }

    public static VillagerDayDeed.VillagerDayDeedBuilder deedBuilder() {
        return VillagerDayDeed.builder()
                .behaviorIndex(0)
                .origin(ExecutionOrigin.PLANNED_GAP_FILLING)
                .outcome(VillagerDayOutcome.FINISHED)
                .startedAt(at(7000))
                .endedAt(at(7500))
                .recipient(null)
                .belongsToTodaysPlan(false)
                .reason("");
    }

    public static VillagerDayPlan planAtEveryCap() {
        String reason = longestReason();
        List<VillagerDayBehavior> behaviors = behaviorsAtCap(VillagerDayLimits.MAX_PLAN_BEHAVIORS);
        List<VillagerDayPlanBlock> blocks = new ArrayList<>();
        int nextBehaviorIndex = 0;
        for (int i = 0; i < VillagerDayLimits.MAX_BLOCKS; i++) {
            VillagerDayIntendedBehavior action = VillagerDayIntendedBehavior.builder()
                    .behaviorIndex(nextBehaviorIndex++)
                    .reason(reason)
                    .build();
            List<VillagerDayFillerEntry> entries = new ArrayList<>();
            for (int entry = 0; entry < VillagerDayLimits.MAX_FILLER_ENTRIES; entry++) {
                entries.add(VillagerDayFillerEntry.ofBehavior(nextBehaviorIndex++));
            }
            blocks.add(VillagerDayPlanBlock.builder()
                    .anchor(atCivilTickOnDay(NEGATIVE_DAY, 1_000 * (i + 1)))
                    .action(action)
                    .filler(new VillagerDayFiller(AgendaGapFillingMode.WEIGHTED_RANDOM, entries))
                    .intention(BackgroundActivity.WORK)
                    .build());
        }
        List<VillagerDayIntendedBehavior> chances = new ArrayList<>();
        for (int i = 0; i < VillagerDayLimits.MAX_CHANCES; i++) {
            chances.add(VillagerDayIntendedBehavior.builder()
                    .behaviorIndex(nextBehaviorIndex++)
                    .reason(reason)
                    .build());
        }
        return planBuilder()
                .calendarDay(NEGATIVE_DAY)
                .wake(atCivilTickOnDay(NEGATIVE_DAY, 0))
                .bedtime(atCivilTickOnDay(NEGATIVE_DAY, 23_000))
                .installedAt(TEN_BYTE_TIME)
                .blocks(blocks)
                .chances(chances)
                .behaviors(behaviors)
                .build();
    }

    public static VillagerDayProgressSnapshot progressAtEveryCap() {
        List<VillagerDayBlockStanding> standings = new ArrayList<>();
        for (int i = 0; i < VillagerDayLimits.MAX_BLOCKS; i++) {
            standings.add(VillagerDayBlockStanding.builder()
                    .position(AgendaBlockPosition.RESOLVED)
                    .actionStanding(AgendaActionStanding.ENDED)
                    .actionStartedAt(TEN_BYTE_TIME)
                    .outcome(VillagerDayOutcome.FINISHED)
                    .actionEndedAt(TEN_BYTE_TIME)
                    .build());
        }
        List<Boolean> closedChances = new ArrayList<>();
        for (int i = 0; i < VillagerDayLimits.MAX_CHANCES; i++) {
            closedChances.add(false);
        }
        VillagerDayNowRun run = VillagerDayNowRun.builder()
                .display(longestDisplay())
                .startedAt(TEN_BYTE_TIME)
                .origin(ExecutionOrigin.SITUATIONAL)
                .recipient(recipientAtCap())
                .reason(longestReason())
                .build();
        return progressBuilder()
                .planSerial(Integer.MAX_VALUE)
                .standings(standings)
                .now(run)
                .openChances(closedChances)
                .noChanceReason(VillagerDayNoChanceReason.NOT_NOW)
                .build();
    }

    public static VillagerDayRecordSnapshot recordAtEveryCap() {
        List<VillagerDayRecordEntry> entries = new ArrayList<>();
        for (int i = 0; i < VillagerDayLimits.MAX_RECORD_ENTRIES; i++) {
            entries.add(deedBuilder()
                    .behaviorIndex(i)
                    .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                    .startedAt(TEN_BYTE_TIME)
                    .endedAt(atCivilTickOnDay(NEGATIVE_DAY, 200))
                    .recipient(recipientAtCap())
                    .reason(longestReason())
                    .build());
        }
        return recordBuilder()
                .planSerial(Integer.MAX_VALUE)
                .calendarDay(NEGATIVE_DAY)
                .epoch(Integer.MAX_VALUE)
                .coverageStartedAt(atCivilTickOnDay(NEGATIVE_DAY, 100))
                .droppedEarlierEntries(true)
                .firstSequence(Integer.MAX_VALUE - (VillagerDayLimits.MAX_RECORD_ENTRIES - 1))
                .entries(entries)
                .behaviors(behaviorsAtCap(VillagerDayLimits.MAX_RECORD_BEHAVIORS))
                .build();
    }

    private static List<VillagerDayBehavior> behaviorsAtCap(int count) {
        List<VillagerDayBehavior> behaviors = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            behaviors.add(VillagerDayBehavior.builder()
                    .behaviorKey(BehaviorKey.of(longestUniqueKey(i)))
                    .display(longestDisplay())
                    .build());
        }
        return behaviors;
    }

    private static ActionRecipient recipientAtCap() {
        return ActionRecipient.builder()
                .entityTypeId(longestKey())
                .name(TranslatableName.builder()
                        .text(String.valueOf(THREE_BYTE_CHAR).repeat(VillagerDayLimits.MAX_RECIPIENT_NAME_LENGTH))
                        .translationKey(String.valueOf(THREE_BYTE_CHAR).repeat(TranslatableName.MAX_LENGTH))
                        .build())
                .build();
    }

    public static String longestReason() {
        return String.valueOf(THREE_BYTE_CHAR).repeat(VillagerDayLimits.MAX_REASON_LENGTH);
    }

    /**
     * A key of three-byte UTF-8 characters at the length cap, unique to its index through its first two characters.
     */
    private static String longestUniqueKey(int index) {
        String prefix = String.valueOf((char) (THREE_BYTE_CHAR + index / UNIQUE_KEY_RADIX))
                + (char) (THREE_BYTE_CHAR + index % UNIQUE_KEY_RADIX);
        String filler = String.valueOf(THREE_BYTE_CHAR)
                .repeat(VillagerDayLimits.MAX_BEHAVIOR_KEY_LENGTH - prefix.length());
        return prefix + filler;
    }

    /**
     * Display metadata whose name key and icon id are both at the wire length cap.
     */
    public static BehaviorDisplayMetadata longestDisplay() {
        return BehaviorDisplayMetadata.builder()
                .displayNameKey(longestKey())
                .iconItemId(longestResourceId())
                .build();
    }

    public static String longestKey() {
        return String.valueOf(THREE_BYTE_CHAR).repeat(VillagerDayLimits.MAX_KEY_LENGTH);
    }

    /**
     * A resource id at the Day wire length cap, using ASCII as resource ids require.
     */
    public static ResourceLocation longestResourceId() {
        String namespace = "settlements";
        String path = "x".repeat(VillagerDayLimits.MAX_KEY_LENGTH - namespace.length() - 1);
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

}
