package dev.breezes.settlements.application.ai.inference.plan;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassifier;
import dev.breezes.settlements.application.ai.inference.plan.PlanningLineDecoding.Accepted;
import dev.breezes.settlements.application.ai.inference.plan.PlanningLineDecoding.Failed;
import dev.breezes.settlements.application.ai.inference.plan.PlanningLineDecoding.Ignored;
import dev.breezes.settlements.application.ai.inference.plan.PlanningLineDecoding.Rejected;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseRecovery.Kind;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseRejection.Reason;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.AmbientFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.RepeatSequenceFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.DayPlanActivityContext;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.planning.invocation.TargetTypeFilter;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

import static dev.breezes.settlements.application.ai.inference.WireJson.childPointer;
import static dev.breezes.settlements.application.ai.inference.WireJson.findUnknownKey;
import static dev.breezes.settlements.application.ai.inference.WireJson.isString;
import static dev.breezes.settlements.application.ai.inference.WireJson.presentMember;

/**
 * Decodes PLAN response lines into planning bundles under the PLAN contract's validation and recovery rules.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PlanningResponseDecoder {

    private static final int MAX_INT_DIGITS = String.valueOf(Integer.MAX_VALUE).length();

    private static final String AMBIENT_MODE = "AMBIENT";
    private static final String REPEAT_SEQUENCE_MODE = "REPEAT_SEQUENCE";
    private static final String WEIGHTED_RANDOM_MODE = "WEIGHTED_RANDOM";

    private static final Set<String> PLAN_KEYS = Set.of("sleep", "agenda", "situational");
    private static final Set<String> SLEEP_KEYS = Set.of("bedtime", "wakeTomorrow");
    private static final Set<String> BLOCK_KEYS = Set.of("at", "action", "gapFilling", "maxLatenessMinutes", "intention");
    private static final Set<String> AMBIENT_FILLING_KEYS = Set.of("mode");
    private static final Set<String> REPEAT_SEQUENCE_FILLING_KEYS = Set.of("mode", "sequence");
    private static final Set<String> WEIGHTED_RANDOM_FILLING_KEYS = Set.of("mode", "choices");
    private static final Set<String> CHOICE_KEYS = Set.of("weight", "action");
    private static final Set<String> INVOCATION_KEYS = Set.of("id", "reason", "args");
    private static final Set<String> AMBIENT_ARGUMENT_KEYS = Set.of("minutes");
    private static final Set<String> BEHAVIOR_ARGUMENT_KEYS = Set.of("targetTypes");
    private static final Set<String> TARGET_TYPE_KEYS = Set.of("include", "exclude");

    /**
     * Decodes one response line against the request capture for the villager it names. Returns Ignored
     * when the line is not one JSON object with unique keys, has no villagerId in canonical UUID form, or names a
     * villager with no capture. Otherwise returns an accepted plan with any local recoveries, a reported planning
     * failure, or a rejection. Thread-safe; does not log.
     */
    public static PlanningLineDecoding decodeLine(@Nonnull String line,
                                                  @Nonnull Map<UUID, PlanningRequestCapture> capturesByVillagerId) {
        InferenceLineClassification classification = InferenceLineClassifier.classify(line, capturesByVillagerId::containsKey, "plan");
        return switch (classification) {
            case InferenceLineClassification.Ignored ignored -> new Ignored(ignored.detail());
            case InferenceLineClassification.Rejected rejected -> new Rejected(rejected.villagerId(),
                    new PlanningResponseRejection(Reason.MALFORMED_LINE, rejected.jsonPointer(), rejected.detail()));
            case InferenceLineClassification.Failed failed -> new Failed(failed.villagerId(), failed.reasonCode());
            case InferenceLineClassification.Result result -> {
                PlanningRequestCapture capture = capturesByVillagerId.get(result.villagerId());
                try {
                    yield new VillagerLineDecoder(result.villagerId(), capture).decode(result.result());
                } catch (LineRejectedException rejected) {
                    yield new Rejected(result.villagerId(), rejected.rejection);
                }
            }
        };
    }

    private static int decodeMaxLateness(@Nonnull JsonObject block, @Nonnull String blockPointer) {
        JsonElement maxLateness = presentMember(block, "maxLatenessMinutes");
        if (maxLateness == null) {
            return AgendaBlock.DEFAULT_MAX_LATENESS_MINUTES;
        }

        return integerValue(maxLateness).orElseThrow(() -> rejection(Reason.MALFORMED_PLAN,
                blockPointer + "/maxLatenessMinutes", "The maxLatenessMinutes is not an integer"));
    }

    @Nullable
    private static DayPlanActivityContext decodeIntention(@Nonnull JsonObject block, @Nonnull String blockPointer) {
        JsonElement intention = presentMember(block, "intention");
        if (intention == null) {
            return null;
        }

        Optional<DayPlanActivityContext> backgroundIntention = isString(intention)
                ? constantNamed(DayPlanActivityContext.class, intention.getAsString())
                : Optional.empty();
        return backgroundIntention.orElseThrow(() -> rejection(Reason.UNSUPPORTED_INTENTION,
                blockPointer + "/intention", "The intention is not a defined background activity"));
    }

    private static Optional<String> findBlockContentsDefect(@Nonnull JsonObject block, @Nullable JsonElement action) {
        Optional<String> unknownKey = findUnknownKey(block, BLOCK_KEYS);
        if (unknownKey.isPresent()) {
            return Optional.of("The block holds the unknown key " + unknownKey.get());
        }
        if (action != null && !action.isJsonObject()) {
            return Optional.of("The action is not an object");
        }

        return Optional.empty();
    }

    private static EntryDecoding decodeAmbient(@Nonnull JsonObject invocation) {
        if (findUnknownKey(invocation, INVOCATION_KEYS).isPresent()) {
            return new PossiblePauseDefect("The ambient invocation holds an unknown key");
        }
        Optional<String> reason = decodeReason(invocation);
        if (reason.isEmpty()) {
            return new PossiblePauseDefect("The ambient reason is not a string within the length limit");
        }
        JsonElement arguments = invocation.get("args");
        if (arguments == null || !arguments.isJsonObject()
                || findUnknownKey(arguments.getAsJsonObject(), AMBIENT_ARGUMENT_KEYS).isPresent()) {
            return new PossiblePauseDefect("The ambient args are missing or malformed");
        }
        JsonElement minutes = arguments.getAsJsonObject().get("minutes");
        OptionalInt minimumGameMinutes = minutes == null ? OptionalInt.empty() : integerValue(minutes);
        if (minimumGameMinutes.isEmpty()
                || !AmbientInvocation.isMinimumGameMinutesWithinBounds(minimumGameMinutes.getAsInt())) {
            return new PossiblePauseDefect("The ambient minutes are missing, not an integer, or out of bounds");
        }

        return new Decoded(new AmbientInvocation(reason.get(), minimumGameMinutes.getAsInt()));
    }

    private static Optional<InvocationArguments> decodeBehaviorArguments(@Nullable JsonElement arguments) {
        if (arguments == null) {
            return Optional.of(InvocationArguments.NONE);
        }
        // Members under args are read raw, so a null is a present value of the wrong type rather than an omission
        // that could widen a restriction.
        if (!arguments.isJsonObject()) {
            return Optional.empty();
        }
        JsonObject argumentsObject = arguments.getAsJsonObject();
        if (findUnknownKey(argumentsObject, BEHAVIOR_ARGUMENT_KEYS).isPresent()) {
            return Optional.empty();
        }
        JsonElement targetTypes = argumentsObject.get("targetTypes");
        if (targetTypes == null) {
            return Optional.of(InvocationArguments.NONE);
        }

        return decodeTargetTypeFilter(targetTypes).map(InvocationArguments::new);
    }

    private static Optional<TargetTypeFilter> decodeTargetTypeFilter(@Nonnull JsonElement targetTypes) {
        if (!targetTypes.isJsonObject() || findUnknownKey(targetTypes.getAsJsonObject(), TARGET_TYPE_KEYS).isPresent()) {
            return Optional.empty();
        }
        JsonElement include = targetTypes.getAsJsonObject().get("include");
        JsonElement exclude = targetTypes.getAsJsonObject().get("exclude");

        Set<ResourceLocation> includedTypeIds = null;
        if (include != null) {
            Optional<Set<ResourceLocation>> decodedInclusion = decodeEntityTypeSet(include);
            if (decodedInclusion.isEmpty()) {
                return Optional.empty();
            }
            includedTypeIds = decodedInclusion.get();
        }
        Set<ResourceLocation> excludedTypeIds = Set.of();
        if (exclude != null) {
            Optional<Set<ResourceLocation>> decodedExclusion = decodeEntityTypeSet(exclude);
            if (decodedExclusion.isEmpty()) {
                return Optional.empty();
            }
            excludedTypeIds = decodedExclusion.get();
        }

        return Optional.of(new TargetTypeFilter(includedTypeIds, excludedTypeIds));
    }

    private static Optional<Set<ResourceLocation>> decodeEntityTypeSet(@Nonnull JsonElement entityTypeArray) {
        if (!entityTypeArray.isJsonArray()) {
            return Optional.empty();
        }
        Set<ResourceLocation> entityTypes = new HashSet<>();
        for (JsonElement entityType : entityTypeArray.getAsJsonArray()) {
            if (!isString(entityType)) {
                return Optional.empty();
            }
            String entityTypeText = entityType.getAsString();
            ResourceLocation entityTypeId = ResourceLocation.tryParse(entityTypeText);
            // Require an explicit namespace; parsing a bare path would silently supply Minecraft's namespace.
            if (entityTypeId == null || !entityTypeId.toString().equals(entityTypeText)) {
                return Optional.empty();
            }
            entityTypes.add(entityTypeId);
        }

        return Optional.of(entityTypes);
    }

    private static Optional<String> decodeReason(@Nonnull JsonObject invocation) {
        JsonElement reason = presentMember(invocation, "reason");
        if (reason == null) {
            return Optional.of("");
        }
        if (!isString(reason) || !AgendaInvocation.isReasonWithinLimit(reason.getAsString())) {
            return Optional.empty();
        }

        return Optional.of(reason.getAsString());
    }

    private static JsonObject requiredObject(@Nonnull JsonObject object, @Nonnull String key, @Nonnull String memberPointer) {
        JsonElement member = presentMember(object, key);
        if (member == null || !member.isJsonObject()) {
            throw rejection(Reason.MALFORMED_PLAN, memberPointer, "The member is missing or not an object");
        }

        return member.getAsJsonObject();
    }

    private static JsonArray requiredArray(@Nonnull JsonObject object, @Nonnull String key, @Nonnull String memberPointer) {
        JsonElement member = presentMember(object, key);
        if (member == null || !member.isJsonArray()) {
            throw rejection(Reason.MALFORMED_PLAN, memberPointer, "The member is missing or not an array");
        }

        return member.getAsJsonArray();
    }

    private static TimeOfDay requiredHalfHour(@Nonnull JsonObject object, @Nonnull String key, @Nonnull String memberPointer) {
        JsonElement member = presentMember(object, key);
        Optional<TimeOfDay> halfHour = member != null && isString(member)
                ? PlanningWireTime.parseHalfHour(member.getAsString())
                : Optional.empty();
        return halfHour.orElseThrow(() -> rejection(Reason.MALFORMED_PLAN, memberPointer,
                "The member is missing or not a half-hour time"));
    }

    private static void rejectUnknownKey(@Nonnull JsonObject object,
                                         @Nonnull Set<String> knownKeys,
                                         @Nonnull String objectPointer,
                                         @Nonnull Reason reason) {
        Optional<String> unknownKey = findUnknownKey(object, knownKeys);
        if (unknownKey.isPresent()) {
            throw rejection(reason, childPointer(objectPointer, unknownKey.get()), "The key is unknown");
        }
    }

    private static void requireOnlyGapFillingKeys(@Nonnull JsonObject object, @Nonnull Set<String> knownKeys) {
        Optional<String> unknownKey = findUnknownKey(object, knownKeys);
        if (unknownKey.isPresent()) {
            throw new GapFillingInvalidException("The key " + unknownKey.get() + " is unknown");
        }
    }

    /**
     * Reads a wire integer: a JSON number whose value is whole and within the signed 32-bit range, however it is
     * written, so 30, 30.0, and 3e1 all read as 30. Anything else, including a non-number, reads as empty.
     */
    static OptionalInt integerValue(@Nonnull JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return OptionalInt.empty();
        }

        BigDecimal number;
        try {
            // Gson's tree keeps each number's literal text. An exponent beyond the int range fails to parse here.
            number = new BigDecimal(element.getAsString());
        } catch (NumberFormatException unreadableNumber) {
            return OptionalInt.empty();
        }
        if (number.signum() == 0) {
            return OptionalInt.of(0);
        }

        // precision() - scale() is the digit count of the whole part. Deciding on it before any rescaling keeps the
        // work proportional to the literal's length: 1e2147483647 and 1e-2147483647 are never expanded.
        long wholePartDigits = (long) number.precision() - number.scale();
        if (wholePartDigits < 1 || wholePartDigits > MAX_INT_DIGITS) {
            return OptionalInt.empty();
        }

        try {
            return OptionalInt.of(number.intValueExact());
        } catch (ArithmeticException fractionalOrOutsideSigned32BitRange) {
            return OptionalInt.empty();
        }
    }

    private static <E extends Enum<E>> Optional<E> constantNamed(@Nonnull Class<E> enumType, @Nonnull String name) {
        for (E constant : enumType.getEnumConstants()) {
            if (constant.name().equals(name)) {
                return Optional.of(constant);
            }
        }

        return Optional.empty();
    }

    private static LineRejectedException rejection(@Nonnull Reason reason, @Nonnull String pointer, @Nonnull String detail) {
        return new LineRejectedException(new PlanningResponseRejection(reason, pointer, detail));
    }

    private static PlanningResponseRecovery droppedInvocation(@Nonnull String pointer, @Nonnull String detail) {
        return new PlanningResponseRecovery(Kind.INVOCATION_DROPPED, pointer, detail);
    }

    /**
     * Decodes one villager's line against its capture, collecting the local recoveries it applies.
     */
    @RequiredArgsConstructor
    private static final class VillagerLineDecoder {

        private final UUID villagerId;
        private final PlanningRequestCapture capture;
        private final List<PlanningResponseRecovery> recoveries = new ArrayList<>();

        private PlanningLineDecoding decode(@Nonnull JsonElement plan) {
            PlanningBundle bundle = this.decodePlan(plan);
            return new Accepted(this.villagerId, bundle, this.recoveries);
        }

        private PlanningBundle decodePlan(@Nonnull JsonElement plan) {
            if (!plan.isJsonObject()) {
                throw rejection(Reason.MALFORMED_PLAN, "/plan", "The plan is not an object");
            }
            JsonObject planObject = plan.getAsJsonObject();
            rejectUnknownKey(planObject, PLAN_KEYS, "/plan", Reason.MALFORMED_PLAN);
            JsonObject sleep = requiredObject(planObject, "sleep", "/plan/sleep");
            JsonArray agenda = requiredArray(planObject, "agenda", "/plan/agenda");
            JsonArray situational = requiredArray(planObject, "situational", "/plan/situational");

            DaySleepSchedule sleepSchedule = this.decodeSleep(sleep);
            List<AgendaBlock> blocks = this.decodeAgenda(agenda, sleepSchedule.nominalBedtime());
            List<BehaviorInvocation> situationalIntentions = this.decodeSituational(situational);
            try {
                return PlanningBundle.builder()
                        .generation(this.capture.generation())
                        .author(PlanAuthor.SIS)
                        .calendarDay(this.capture.calendarDay())
                        .sleepSchedule(sleepSchedule)
                        .agenda(blocks)
                        .situationalIntentions(situationalIntentions)
                        .build();
            } catch (IllegalArgumentException e) {
                throw rejection(Reason.DOMAIN_INVARIANT_VIOLATED, "/plan", e.getMessage());
            }
        }

        private DaySleepSchedule decodeSleep(@Nonnull JsonObject sleep) {
            rejectUnknownKey(sleep, SLEEP_KEYS, "/plan/sleep", Reason.MALFORMED_PLAN);
            TimeOfDay bedtime = requiredHalfHour(sleep, "bedtime", "/plan/sleep/bedtime");
            TimeOfDay wakeTomorrow = requiredHalfHour(sleep, "wakeTomorrow", "/plan/sleep/wakeTomorrow");
            try {
                // The response never states the planned day's own wake, so the advertised nominal wake is used.
                return DaySleepSchedule.builder()
                        .nominalWake(this.capture.nominalWake())
                        .nominalBedtime(bedtime)
                        .nominalNextWake(wakeTomorrow)
                        .wakeSleepOffset(this.capture.wakeSleepOffset())
                        .build();
            } catch (IllegalArgumentException e) {
                throw rejection(Reason.DOMAIN_INVARIANT_VIOLATED, "/plan/sleep", e.getMessage());
            }
        }

        private List<AgendaBlock> decodeAgenda(@Nonnull JsonArray agenda, @Nonnull TimeOfDay nominalBedtime) {
            CivilTimeOfDay windowStart = CivilTimeOfDay.of(this.capture.nominalWake());
            CivilTimeOfDay windowEnd = CivilTimeOfDay.of(nominalBedtime);
            List<AgendaBlock> blocks = new ArrayList<>(agenda.size());
            for (int blockIndex = 0; blockIndex < agenda.size(); blockIndex++) {
                String blockPointer = "/plan/agenda/" + blockIndex;
                AgendaBlock block = this.decodeBlock(agenda.get(blockIndex), blockPointer);
                // The author plans against nominal sleep times, not the villager's private sleep offset.
                if (windowStart.isAfter(block.at()) || !windowEnd.isAfter(block.at())) {
                    throw rejection(Reason.ANCHOR_OUTSIDE_NOMINAL_WINDOW, blockPointer + "/at",
                            "The anchor is outside the nominal sleep window");
                }
                blocks.add(block);
            }

            return blocks;
        }

        private AgendaBlock decodeBlock(@Nonnull JsonElement element, @Nonnull String blockPointer) {
            if (!element.isJsonObject()) {
                throw rejection(Reason.MALFORMED_PLAN, blockPointer, "The block is not an object");
            }
            JsonObject block = element.getAsJsonObject();
            TimeOfDay at = requiredHalfHour(block, "at", blockPointer + "/at");
            int maxLatenessMinutes = decodeMaxLateness(block, blockPointer);
            DayPlanActivityContext backgroundIntention = decodeIntention(block, blockPointer);
            BlockContents contents = this.decodeBlockContents(block, blockPointer);
            try {
                return AgendaBlock.builder()
                        .at(CivilTimeOfDay.of(at))
                        .action(contents.action())
                        .gapFilling(contents.gapFilling())
                        .maxLatenessMinutes(maxLatenessMinutes)
                        .backgroundIntention(backgroundIntention)
                        .build();
            } catch (IllegalArgumentException e) {
                throw rejection(Reason.DOMAIN_INVARIANT_VIOLATED, blockPointer, e.getMessage());
            }
        }

        private BlockContents decodeBlockContents(@Nonnull JsonObject block, @Nonnull String blockPointer) {
            JsonElement action = presentMember(block, "action");
            Optional<String> contentsDefect = findBlockContentsDefect(block, action);
            if (contentsDefect.isPresent()) {
                return this.blockContentsReplacedWithAmbient(blockPointer, contentsDefect.get());
            }

            BehaviorInvocation blockAction = null;
            if (action != null) {
                switch (this.decodeEntry(action, InvocationUse.AGENDA)) {
                    case Decoded(BehaviorInvocation behavior) -> blockAction = behavior;
                    case Decoded ignored -> {
                        // Ambient time is a wait the author asked for, so filler must not start in its place.
                        return this.blockContentsReplacedWithAmbient(blockPointer, "The action is an ambient request");
                    }
                    case BehaviorDefect defect ->
                            this.recoveries.add(droppedInvocation(blockPointer + "/action", defect.detail()));
                    case PossiblePauseDefect defect -> {
                        // An unclassifiable action may have been an intended wait, so filler must not start in its place.
                        return this.blockContentsReplacedWithAmbient(blockPointer, defect.detail());
                    }
                }
            }

            return new BlockContents(blockAction,
                    this.decodeGapFilling(presentMember(block, "gapFilling"), blockPointer + "/gapFilling"));
        }

        private BlockContents blockContentsReplacedWithAmbient(@Nonnull String blockPointer, @Nonnull String detail) {
            this.recoveries.add(new PlanningResponseRecovery(Kind.BLOCK_CONTENTS_REPLACED_WITH_AMBIENT, blockPointer, detail));
            return new BlockContents(null, new AmbientFilling());
        }

        private AgendaGapFilling decodeGapFilling(@Nullable JsonElement gapFilling, @Nonnull String fillingPointer) {
            if (gapFilling == null) {
                return new AmbientFilling();
            }

            List<PlanningResponseRecovery> entryDrops = new ArrayList<>();
            try {
                Optional<AgendaGapFilling> filling = this.decodeStatedGapFilling(gapFilling, fillingPointer, entryDrops);
                this.recoveries.addAll(entryDrops);
                if (filling.isPresent()) {
                    return filling.get();
                }
                this.recoveries.add(new PlanningResponseRecovery(Kind.GAP_FILLING_REPLACED_WITH_AMBIENT,
                        fillingPointer, "Every entry was dropped"));
            } catch (GapFillingInvalidException invalid) {
                // Replacing the entire filling supersedes any individual entry drops collected before the defect.
                this.recoveries.add(new PlanningResponseRecovery(Kind.GAP_FILLING_REPLACED_WITH_AMBIENT,
                        fillingPointer, invalid.getMessage()));
            }

            return new AmbientFilling();
        }

        /**
         * Returns the decoded filling, or empty when every entry was dropped. Appends individual entry recoveries
         * to entryDrops, which may be partially populated if decoding throws.
         *
         * @throws GapFillingInvalidException if the filling is invalid as a whole
         */
        private Optional<AgendaGapFilling> decodeStatedGapFilling(@Nonnull JsonElement gapFilling,
                                                                  @Nonnull String fillingPointer,
                                                                  @Nonnull List<PlanningResponseRecovery> entryDrops) {
            if (!gapFilling.isJsonObject()) {
                throw new GapFillingInvalidException("The gap filling is not an object");
            }
            JsonObject filling = gapFilling.getAsJsonObject();
            JsonElement mode = presentMember(filling, "mode");
            if (mode == null || !isString(mode)) {
                throw new GapFillingInvalidException("The mode is missing or not a string");
            }

            return switch (mode.getAsString()) {
                case AMBIENT_MODE -> {
                    requireOnlyGapFillingKeys(filling, AMBIENT_FILLING_KEYS);
                    yield Optional.of(new AmbientFilling());
                }
                case REPEAT_SEQUENCE_MODE -> this.decodeRepeatSequence(filling, fillingPointer, entryDrops);
                case WEIGHTED_RANDOM_MODE -> this.decodeWeightedRandom(filling, fillingPointer, entryDrops);
                default -> throw new GapFillingInvalidException("The mode " + mode.getAsString() + " is not defined");
            };
        }

        private Optional<AgendaGapFilling> decodeRepeatSequence(@Nonnull JsonObject filling,
                                                                @Nonnull String fillingPointer,
                                                                @Nonnull List<PlanningResponseRecovery> entryDrops) {
            requireOnlyGapFillingKeys(filling, REPEAT_SEQUENCE_FILLING_KEYS);
            JsonElement sequence = presentMember(filling, "sequence");
            if (sequence == null || !sequence.isJsonArray()) {
                throw new GapFillingInvalidException("The sequence is missing or not an array");
            }
            JsonArray entries = sequence.getAsJsonArray();
            // Counting before drops keeps invalid entries from bringing an over-long sequence within bounds.
            if (!RepeatSequenceFilling.isSequenceLengthWithinBounds(entries.size())) {
                throw new GapFillingInvalidException("The sequence holds " + entries.size() + " entries");
            }

            List<AgendaInvocation> sequenceKept = new ArrayList<>(entries.size());
            for (int entryIndex = 0; entryIndex < entries.size(); entryIndex++) {
                String entryPointer = fillingPointer + "/sequence/" + entryIndex;
                switch (this.decodeEntry(entries.get(entryIndex), InvocationUse.AGENDA)) {
                    case Decoded decoded -> sequenceKept.add(decoded.invocation());
                    case BehaviorDefect defect -> entryDrops.add(droppedInvocation(entryPointer, defect.detail()));
                    case PossiblePauseDefect defect -> throw new GapFillingInvalidException(defect.detail());
                }
            }

            return sequenceKept.isEmpty() ? Optional.empty() : Optional.of(new RepeatSequenceFilling(sequenceKept));
        }

        private Optional<AgendaGapFilling> decodeWeightedRandom(@Nonnull JsonObject filling,
                                                                @Nonnull String fillingPointer,
                                                                @Nonnull List<PlanningResponseRecovery> entryDrops) {
            requireOnlyGapFillingKeys(filling, WEIGHTED_RANDOM_FILLING_KEYS);
            JsonElement choices = presentMember(filling, "choices");
            if (choices == null || !choices.isJsonArray()) {
                throw new GapFillingInvalidException("The choices are missing or not an array");
            }
            JsonArray entries = choices.getAsJsonArray();
            // Counting before drops keeps invalid choices from bringing an over-long list within bounds.
            if (!WeightedRandomFilling.isChoiceCountWithinBounds(entries.size())) {
                throw new GapFillingInvalidException("The choices hold " + entries.size() + " entries");
            }

            List<WeightedFillingChoice> choicesKept = new ArrayList<>(entries.size());
            for (int choiceIndex = 0; choiceIndex < entries.size(); choiceIndex++) {
                String choicePointer = fillingPointer + "/choices/" + choiceIndex;
                if (!entries.get(choiceIndex).isJsonObject()) {
                    throw new GapFillingInvalidException("The choice is not an object");
                }
                JsonObject choice = entries.get(choiceIndex).getAsJsonObject();
                requireOnlyGapFillingKeys(choice, CHOICE_KEYS);
                JsonElement weight = presentMember(choice, "weight");
                OptionalInt weightValue = weight == null ? OptionalInt.empty() : integerValue(weight);
                if (weightValue.isEmpty() || !WeightedFillingChoice.isWeightWithinBounds(weightValue.getAsInt())) {
                    throw new GapFillingInvalidException("The weight is missing, not an integer, or out of bounds");
                }
                JsonElement action = presentMember(choice, "action");
                if (action == null) {
                    throw new GapFillingInvalidException("The choice has no action");
                }
                switch (this.decodeEntry(action, InvocationUse.AGENDA)) {
                    case Decoded decoded ->
                            choicesKept.add(new WeightedFillingChoice(weightValue.getAsInt(), decoded.invocation()));
                    case BehaviorDefect defect -> entryDrops.add(droppedInvocation(choicePointer, defect.detail()));
                    case PossiblePauseDefect defect -> throw new GapFillingInvalidException(defect.detail());
                }
            }

            return choicesKept.isEmpty() ? Optional.empty() : Optional.of(new WeightedRandomFilling(choicesKept));
        }

        private List<BehaviorInvocation> decodeSituational(@Nonnull JsonArray situational) {
            // Counting before drops keeps invalid entries from bringing an over-long list within bounds.
            if (situational.size() > PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT) {
                throw rejection(Reason.TOO_MANY_SITUATIONAL_INTENTIONS, "/plan/situational",
                        "The situational list holds " + situational.size() + " entries");
            }

            List<BehaviorInvocation> intentions = new ArrayList<>(situational.size());
            for (int entryIndex = 0; entryIndex < situational.size(); entryIndex++) {
                String entryPointer = "/plan/situational/" + entryIndex;
                EntryDecoding entry = this.decodeEntry(situational.get(entryIndex), InvocationUse.SITUATIONAL);
                if (entry instanceof Decoded(BehaviorInvocation intention)) {
                    intentions.add(intention);
                } else {
                    this.recoveries.add(droppedInvocation(entryPointer, situationalDropDetail(entry)));
                }
            }

            return intentions;
        }

        private static String situationalDropDetail(@Nonnull EntryDecoding entry) {
            return switch (entry) {
                case Decoded ignored -> "Ambient time is never a situational intention";
                case BehaviorDefect defect -> defect.detail();
                case PossiblePauseDefect defect -> defect.detail();
            };
        }

        private EntryDecoding decodeEntry(@Nonnull JsonElement element, @Nonnull InvocationUse use) {
            if (!element.isJsonObject()) {
                return new PossiblePauseDefect("The entry is not an object");
            }
            JsonObject invocation = element.getAsJsonObject();
            JsonElement id = presentMember(invocation, "id");
            if (id == null || !isString(id)) {
                return new PossiblePauseDefect("The entry has no string id");
            }
            if (AmbientInvocation.ID.equals(id.getAsString())) {
                return decodeAmbient(invocation);
            }

            return this.decodeBehavior(invocation, id.getAsString(), use);
        }

        private EntryDecoding decodeBehavior(@Nonnull JsonObject invocation, @Nonnull String id, @Nonnull InvocationUse use) {
            BehaviorOption option = StringUtils.isBlank(id) ? null : this.capture.menu().get(BehaviorKey.of(id));
            if (option == null) {
                return new BehaviorDefect("The behavior " + id + " is not on the menu");
            }
            if (findUnknownKey(invocation, INVOCATION_KEYS).isPresent()) {
                return new BehaviorDefect("The invocation holds an unknown key");
            }
            Optional<String> reason = decodeReason(invocation);
            if (reason.isEmpty()) {
                return new BehaviorDefect("The reason is not a string within the length limit");
            }
            Optional<InvocationArguments> arguments = decodeBehaviorArguments(invocation.get("args"));
            if (arguments.isEmpty()) {
                return new BehaviorDefect("The args are malformed");
            }

            BehaviorInvocation behaviorInvocation = new BehaviorInvocation(option.behaviorKey(), reason.get(), arguments.get());
            return option.findRejection(behaviorInvocation, use)
                    .<EntryDecoding>map(rejection -> new BehaviorDefect("The option refuses the invocation: " + rejection))
                    .orElseGet(() -> new Decoded(behaviorInvocation));
        }

    }

    private sealed interface EntryDecoding {
    }

    private record Decoded(AgendaInvocation invocation) implements EntryDecoding {
    }

    /**
     * An invalid entry identified as a behavior invocation rather than a possible ambient wait.
     */
    private record BehaviorDefect(String detail) implements EntryDecoding {
    }

    /**
     * An invalid ambient invocation, or an entry that cannot be classified and might represent an ambient wait.
     */
    private record PossiblePauseDefect(String detail) implements EntryDecoding {
    }

    private record BlockContents(@Nullable BehaviorInvocation action, AgendaGapFilling gapFilling) {
    }

    private static final class LineRejectedException extends RuntimeException {

        private final PlanningResponseRejection rejection;

        private LineRejectedException(@Nonnull PlanningResponseRejection rejection) {
            // A rejection is control flow within this class, so no stack trace is captured.
            super(rejection.detail(), null, false, false);
            this.rejection = rejection;
        }

    }

    private static final class GapFillingInvalidException extends RuntimeException {

        private GapFillingInvalidException(@Nonnull String detail) {
            super(detail, null, false, false);
        }

    }

}
