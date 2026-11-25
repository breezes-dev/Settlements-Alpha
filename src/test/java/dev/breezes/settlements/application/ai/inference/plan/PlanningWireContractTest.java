package dev.breezes.settlements.application.ai.inference.plan;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import dev.breezes.settlements.application.ai.dialogue.DialogueFacet;
import dev.breezes.settlements.application.ai.inference.HttpInferenceTransport;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceFailureReasonCode;
import dev.breezes.settlements.application.ai.inference.InferenceConfig;
import dev.breezes.settlements.application.ai.inference.InferenceStreamHandle;
import dev.breezes.settlements.application.ai.inference.grounding.Anchors;
import dev.breezes.settlements.application.ai.inference.grounding.PersonaBundle;
import dev.breezes.settlements.application.ai.inference.grounding.Snapshot;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseRecovery.Kind;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseRejection.Reason;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.harrel.jsonschema.Validator;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.WorkIntensity;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.AmbientFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.RepeatSequenceFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.DayPlanActivityContext;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationParameterSchema;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.planning.invocation.TargetTypeFilter;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.genetics.GeneSignal;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.Builder;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import javax.annotation.Nullable;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.assertEverySchemaIsAValid2020_12Schema;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.closedValuesBySchemaMemberName;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.constantNames;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.discoverFixturePaths;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.readFixture;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.stringsByMemberName;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.validateAgainstSchema;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/**
 * Verifies PLAN request serialization and response decoding against the contract fixtures, and the fixtures against
 * the contract schemas.
 */
class PlanningWireContractTest {

    private static final Gson GSON = new Gson();

    private static final String CAPABILITY_FOLDER = "plan";
    private static final List<String> SCHEMA_PATHS = List.of("definitions.schema.json", "envelope.schema.json",
            "failure-line.schema.json", "plan/request.schema.json", "plan/response-line.schema.json");
    private static final String CONFORMING_DIRECTORY = "response/conforming/";
    private static final String REQUEST_DIRECTORY = "request/";
    private static final String NONCONFORMING_DIRECTORY = "response/nonconforming/";
    private static final String REST_DAY_REQUEST_FIXTURE = "request/during-rest-day.json";
    private static final List<String> VOCABULARY_DIRECTORIES = List.of("request/", "response/conforming/");

    private static final UUID FARMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID NITWIT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static final long FARMER_PLANNED_DAY = 40;
    private static final long NITWIT_PLANNED_DAY = 41;

    private static final ResourceLocation CAT = ResourceLocation.fromNamespaceAndPath("example", "cat");
    private static final ResourceLocation DOG = ResourceLocation.fromNamespaceAndPath("example", "dog");
    private static final ResourceLocation PARROT = ResourceLocation.fromNamespaceAndPath("example", "parrot");

    private static final Map<BehaviorKey, BehaviorOption> FARMER_MENU = Map.of(
            BehaviorKey.CHART_RAIDERS, option(BehaviorKey.CHART_RAIDERS, InvocationParameterSchema.NONE,
                    InvocationUse.AGENDA),
            BehaviorKey.DONATE_EMERALDS, option(BehaviorKey.DONATE_EMERALDS, InvocationParameterSchema.NONE,
                    InvocationUse.SITUATIONAL),
            BehaviorKey.EAT_FOOD, option(BehaviorKey.EAT_FOOD, InvocationParameterSchema.NONE,
                    InvocationUse.AGENDA),
            BehaviorKey.FISHING, option(BehaviorKey.FISHING, InvocationParameterSchema.NONE,
                    InvocationUse.AGENDA),
            BehaviorKey.PET_ANIMAL, option(BehaviorKey.PET_ANIMAL, new InvocationParameterSchema(Set.of(PARROT, CAT, DOG)),
                    InvocationUse.SITUATIONAL));

    private static final Map<BehaviorKey, BehaviorPlanningMetadata> FARMER_MENU_METADATA = Map.of(
            BehaviorKey.CHART_RAIDERS, metadata(BehaviorKey.CHART_RAIDERS, "Chart the raiders camped near the village.",
                    BehaviorCategory.COMBAT, WorkIntensity.HEAVY, 30),
            BehaviorKey.DONATE_EMERALDS, metadata(BehaviorKey.DONATE_EMERALDS, "Give emeralds to a neighbor in need.",
                    BehaviorCategory.SOCIAL, WorkIntensity.NONE, 5),
            BehaviorKey.EAT_FOOD, metadata(BehaviorKey.EAT_FOOD, "Eat a meal.",
                    BehaviorCategory.LEISURE, WorkIntensity.NONE, 10),
            BehaviorKey.FISHING, metadata(BehaviorKey.FISHING, "Fish at the nearest water.",
                    BehaviorCategory.WORK, WorkIntensity.LIGHT, 45),
            BehaviorKey.PET_ANIMAL, metadata(BehaviorKey.PET_ANIMAL, "Pet a nearby animal.",
                    BehaviorCategory.LEISURE, WorkIntensity.NONE, 3));

    private static final PlanningRequestCapture FARMER_CAPTURE = PlanningRequestCapture.builder()
            .generation(new PlanningGeneration(7))
            .calendarDay(FARMER_PLANNED_DAY)
            .nominalWake(TimeOfDay.AT_07_00)
            .wakeSleepOffset(GameTicks.minutes(-12))
            .menu(FARMER_MENU)
            .build();

    private static final PlanningRequestCapture NITWIT_CAPTURE = PlanningRequestCapture.builder()
            .generation(new PlanningGeneration(3))
            .calendarDay(NITWIT_PLANNED_DAY)
            .nominalWake(TimeOfDay.AT_00_00)
            .wakeSleepOffset(GameTicks.minutes(25))
            .menu(Map.of())
            .build();

    private static final Map<UUID, PlanningRequestCapture> CAPTURES =
            Map.of(FARMER_ID, FARMER_CAPTURE, NITWIT_ID, NITWIT_CAPTURE);

    // Example protocol bounds kept independent of the mod's tuning.
    private static final PlanningConstraintsDTO EXAMPLE_CONSTRAINTS = PlanningConstraintsDTO.builder()
            .maxAgendaBlocks(12)
            .maxRepeatSequenceLength(6)
            .maxWeightedChoices(6)
            .maxChoiceWeight(50)
            .maxSituationalIntentions(12)
            .maxReasonCodePoints(200)
            .longestLatenessMinutes(90)
            .shortestAmbientMinutes(15)
            .longestAmbientMinutes(600)
            .latestBedtime("23:30")
            .latestWakeTomorrow("23:00")
            .sleepOffsetRangeMinutes(40)
            .breakMinutes(2)
            .build();

    private static final DaySleepSchedule FARMER_SLEEP = DaySleepSchedule.builder()
            .nominalWake(TimeOfDay.AT_07_00)
            .nominalBedtime(TimeOfDay.AT_21_00)
            .nominalNextWake(TimeOfDay.AT_07_00)
            .wakeSleepOffset(FARMER_CAPTURE.wakeSleepOffset())
            .build();

    private static final Map<String, FixtureCase> CASES = registeredCases();

    @TestFactory
    Stream<DynamicTest> everyFixtureMatchesItsRegisteredCase() {
        return discoverFixturePaths(CAPABILITY_FOLDER).stream()
                .map(fixturePath -> dynamicTest(fixturePath, () -> assertFixtureMatchesCase(fixturePath)));
    }

    @TestFactory
    Stream<DynamicTest> everyFixtureAgreesWithItsSchema() {
        return discoverFixturePaths(CAPABILITY_FOLDER).stream().map(fixturePath -> dynamicTest(fixturePath, () -> {
            // Arrange
            FixtureCase fixtureCase = CASES.get(fixturePath);
            assertNotNull(fixtureCase, () -> "No registered case for " + fixturePath);
            String schemaPath = fixturePath.startsWith(REQUEST_DIRECTORY)
                    ? "plan/request.schema.json"
                    : "plan/response-line.schema.json";

            // Act
            Validator.Result result = validateAgainstSchema(schemaPath, readFixture(CAPABILITY_FOLDER, fixturePath));

            // Assert
            if (fixturePath.startsWith(REQUEST_DIRECTORY) || fixturePath.startsWith(CONFORMING_DIRECTORY)) {
                assertTrue(result.isValid(), () -> "The schema rejects " + fixturePath + ": " + result.getErrors());
            } else if (((ResponseCase) fixtureCase).beyondTheSchema()) {
                assertTrue(result.isValid(), () -> fixturePath
                        + " is registered as beyond the schema, yet the schema rejects it: " + result.getErrors());
            } else {
                assertFalse(result.isValid(), () -> "The schema accepts the nonconforming " + fixturePath);
            }
        }));
    }

    @Test
    void everySchemaIsAValid2020_12Schema() {
        assertEverySchemaIsAValid2020_12Schema(SCHEMA_PATHS);
    }

    @Test
    void schemaEnumsEqualTheModEnums() {
        // Arrange
        Map<String, Set<String>> inSchemas = closedValuesBySchemaMemberName(SCHEMA_PATHS);

        // Act
        Map<String, String> differences = new TreeMap<>();
        Map<String, Set<String>> modVocabularies = new HashMap<>(closedVocabularies());
        modVocabularies.put("capability", constantNames(InferenceCapability.class));
        modVocabularies.forEach((memberName, modValues) -> {
            Set<String> schemaValues = inSchemas.getOrDefault(memberName, Set.of());
            if (!schemaValues.equals(modValues)) {
                differences.put(memberName,
                        "mod " + new TreeSet<>(modValues) + " but schema " + new TreeSet<>(schemaValues));
            }
        });

        // Assert
        assertTrue(differences.isEmpty(), () -> "Schema vocabularies differ from the mod's: " + differences);
    }

    @Test
    void everyFixtureHasARegisteredCase_andEveryCaseAFixture() {
        // Arrange
        Set<String> fixturePaths = discoverFixturePaths(CAPABILITY_FOLDER);

        // Act
        Set<String> unregisteredFixtures = new TreeSet<>(fixturePaths);
        unregisteredFixtures.removeAll(CASES.keySet());
        Set<String> casesWithoutFixture = new TreeSet<>(CASES.keySet());
        casesWithoutFixture.removeAll(fixturePaths);

        // Assert
        assertTrue(unregisteredFixtures.isEmpty() && casesWithoutFixture.isEmpty(),
                () -> "Fixtures and registered cases differ"
                        + "\n  fixtures with no case: " + unregisteredFixtures
                        + "\n  cases with no fixture: " + casesWithoutFixture);
    }

    @Test
    void everyClosedVocabularyValueAppearsInTheCorpus() {
        // Arrange
        Map<String, Set<String>> vocabularies = closedVocabularies();

        // Act
        Map<String, Set<String>> stringsByMemberName = stringsByMemberName(CAPABILITY_FOLDER, VOCABULARY_DIRECTORIES);

        // Assert
        Map<String, Set<String>> missingValues = new TreeMap<>();
        vocabularies.forEach((memberName, values) -> {
            Set<String> missing = new TreeSet<>(values);
            missing.removeAll(stringsByMemberName.getOrDefault(memberName, Set.of()));
            if (!missing.isEmpty()) {
                missingValues.put(memberName, missing);
            }
        });
        assertTrue(missingValues.isEmpty(), () -> "Vocabulary values no fixture uses: " + missingValues);
    }

    @Test
    void batchRequest_rejectsAVillagerNamedTwice() {
        // Arrange
        PlanningVillagerRequest nitwitRequest = duringRestDayRequest().villagers().getFirst();

        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> new PlanningBatchRequest(EXAMPLE_CONSTRAINTS, List.of(nitwitRequest, nitwitRequest)));
    }

    @Test
    void planPost_sendsTheProtocolFourEnvelopeWithTheCanonicalPayload() throws Exception {
        // Arrange
        String locale = "es_mx";
        UUID requestId = new UUID(0L, 42L);
        Duration deadline = Duration.ofSeconds(30);
        JsonElement expectedPayload = JsonParser.parseString(readFixture(CAPABILITY_FOLDER, REST_DAY_REQUEST_FIXTURE));
        CompletableFuture<CapturedPlanPost> captured = new CompletableFuture<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                CapturedPlanPost post = CapturedPlanPost.builder()
                        .method(exchange.getRequestMethod())
                        .path(exchange.getRequestURI().getPath())
                        .protocolHeader(exchange.getRequestHeaders().getFirst("X-Settlements-Inference-Protocol"))
                        .envelope(JsonParser.parseString(body).getAsJsonObject())
                        .build();
                exchange.getResponseHeaders().set("X-Settlements-Inference-Protocol", "4");
                exchange.sendResponseHeaders(204, -1);
                captured.complete(post);
            } catch (IOException | RuntimeException exception) {
                captured.completeExceptionally(exception);
            }
        });
        server.start();
        String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
        String apiKey = "";
        InferenceConfig config = new InferenceConfig(true, endpoint, apiKey, locale);

        try (HttpInferenceTransport transport = new HttpInferenceTransport(config)) {
            // Act
            InferenceStreamHandle handle = transport.postStreaming(InferenceCapability.PLAN, requestId,
                    duringRestDayRequest(), deadline, ignored -> {});
            CapturedPlanPost post = captured.get(5, TimeUnit.SECONDS);
            handle.completion().get(5, TimeUnit.SECONDS);

            // Assert
            assertEquals("POST", post.method());
            assertEquals("/v1/plan", post.path());
            assertEquals("4", post.protocolHeader());
            JsonObject envelope = post.envelope();
            assertEquals(Set.of("protocolVersion", "requestId", "capability", "locale", "deadlineMillis", "payload"),
                    envelope.keySet());
            assertEquals(4, envelope.get("protocolVersion").getAsInt());
            assertEquals(requestId.toString(), envelope.get("requestId").getAsString());
            assertEquals("PLAN", envelope.get("capability").getAsString());
            assertEquals(locale, envelope.get("locale").getAsString());
            assertEquals(deadline.toMillis(), envelope.get("deadlineMillis").getAsLong());
            assertEquals(expectedPayload, envelope.get("payload"));
            Validator.Result envelopeResult = validateAgainstSchema("envelope.schema.json", envelope.toString());
            assertTrue(envelopeResult.isValid(), () -> "The envelope breaks its schema: " + envelopeResult.getErrors());
        } finally {
            server.stop(0);
        }
    }

    /**
     * The closed vocabularies of the PLAN payload and its lines, by the wire member that holds them.
     */
    private static Map<String, Set<String>> closedVocabularies() {
        return Map.ofEntries(
                Map.entry("dayType", constantNames(PlanDayType.class)),
                Map.entry("category", constantNames(BehaviorCategory.class)),
                Map.entry("intensity", constantNames(WorkIntensity.class)),
                Map.entry("uses", constantNames(InvocationUse.class)),
                Map.entry("dimension", constantNames(GeneType.class)),
                Map.entry("facets", constantNames(DialogueFacet.class)),
                Map.entry("origin", constantNames(ExecutionOrigin.class)),
                Map.entry("situationalTier", constantNames(SituationalTier.class)),
                Map.entry("result", constantNames(PlanningOutcomeResult.class)),
                Map.entry("mode", Set.of("AMBIENT", "REPEAT_SEQUENCE", "WEIGHTED_RANDOM")),
                Map.entry("intention", constantNames(DayPlanActivityContext.class)),
                Map.entry("reasonCode", constantNames(InferenceFailureReasonCode.class)));
    }

    private static void assertFixtureMatchesCase(String fixturePath) {
        // Arrange
        FixtureCase fixtureCase = CASES.get(fixturePath);
        assertNotNull(fixtureCase, () -> "No registered case for " + fixturePath);
        String fixture = readFixture(CAPABILITY_FOLDER, fixturePath);

        switch (fixtureCase) {
            case RequestCase requestCase -> {
                // Act
                JsonElement serialized = JsonParser.parseString(GSON.toJson(requestCase.request()));

                // Assert
                assertEquals(JsonParser.parseString(fixture), serialized);
            }
            case ResponseCase responseCase -> {
                if (fixturePath.startsWith(NONCONFORMING_DIRECTORY)) {
                    assertFalse(responseCase.expected() instanceof AcceptedMeaning accepted && accepted.recoveries().isEmpty(),
                            "A line that breaks a line-local rule must not decode as a plan accepted without recovery");
                }

                // Act
                LineMeaning decoded = meaningOf(PlanningResponseDecoder.decodeLine(fixture, CAPTURES));

                // Assert
                assertEquals(responseCase.expected(), decoded);
            }
        }
    }

    private static Map<String, FixtureCase> registeredCases() {
        Map<String, FixtureCase> cases = new HashMap<>();

        cases.put("request/day-end-work-day.json", new RequestCase(dayEndWorkDayRequest()));
        cases.put(REST_DAY_REQUEST_FIXTURE, new RequestCase(duringRestDayRequest()));

        registerConformingCases(cases);
        registerNonconformingCases(cases);
        return cases;
    }

    private static void registerConformingCases(Map<String, FixtureCase> cases) {
        String directory = "response/conforming/";

        cases.put(directory + "accepted-plan.json", accepted(farmerBundle(
                List.of(
                        blockAt(TimeOfDay.AT_07_00)
                                .action(behavior(BehaviorKey.EAT_FOOD, "Breakfast before work."))
                                .gapFilling(new WeightedRandomFilling(List.of(
                                        new WeightedFillingChoice(40, behavior(BehaviorKey.FISHING)),
                                        new WeightedFillingChoice(10, ambient(60)))))
                                .maxLatenessMinutes(45)
                                .backgroundIntention(DayPlanActivityContext.WORK)
                                .build(),
                        blockAt(TimeOfDay.AT_12_00)
                                .action(behavior(BehaviorKey.EAT_FOOD))
                                .gapFilling(new RepeatSequenceFilling(List.of(behavior(BehaviorKey.FISHING), ambient(30))))
                                .backgroundIntention(DayPlanActivityContext.REST)
                                .build(),
                        blockAt(TimeOfDay.AT_17_00)
                                .action(behavior(BehaviorKey.CHART_RAIDERS, "Raiders were seen nearby."))
                                .backgroundIntention(DayPlanActivityContext.MEET)
                                .build(),
                        blockAt(TimeOfDay.AT_19_30)
                                .backgroundIntention(DayPlanActivityContext.IDLE)
                                .build()),
                List.of(
                        new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "Cats and dogs are good company.",
                                targetTypes(Set.of(CAT, DOG), Set.of(PARROT))),
                        behavior(BehaviorKey.DONATE_EMERALDS),
                        behavior(BehaviorKey.PET_ANIMAL)))));
        cases.put(directory + "accepted-empty-plan.json", accepted(farmerBundle(List.of(), List.of())));
        // The fixture omits lateness; its decoded value must match the protocol's 30-minute default.
        cases.put(directory + "lateness-omitted-is-default.json", accepted(farmerBundle(
                List.of(blockAt(TimeOfDay.AT_08_00)
                        .action(behavior(BehaviorKey.FISHING))
                        .maxLatenessMinutes(30)
                        .build()),
                List.of())));
        cases.put(directory + "lateness-explicit-zero-is-strict.json", accepted(farmerBundle(
                List.of(blockAt(TimeOfDay.AT_08_00)
                        .action(behavior(BehaviorKey.FISHING))
                        .maxLatenessMinutes(0)
                        .build()),
                List.of())));
        cases.put(directory + "lateness-written-with-a-zero-fraction.json", accepted(farmerBundle(
                List.of(blockAt(TimeOfDay.AT_08_00)
                        .action(behavior(BehaviorKey.FISHING))
                        .maxLatenessMinutes(30)
                        .build()),
                List.of())));
        cases.put(directory + "optional-null-means-omitted.json", accepted(farmerBundle(
                List.of(blockAt(TimeOfDay.AT_08_00)
                        .action(behavior(BehaviorKey.FISHING))
                        .gapFilling(new AmbientFilling())
                        .maxLatenessMinutes(30)
                        .backgroundIntention(null)
                        .build()),
                List.of(behavior(BehaviorKey.DONATE_EMERALDS)))));

        cases.put(directory + "failure-deadline-exceeded.json",
                new ResponseCase(new FailedMeaning(FARMER_ID, InferenceFailureReasonCode.DEADLINE_EXCEEDED)));
        cases.put(directory + "failure-input-invalid.json",
                new ResponseCase(new FailedMeaning(FARMER_ID, InferenceFailureReasonCode.INPUT_INVALID)));
        cases.put(directory + "failure-upstream-failed.json",
                new ResponseCase(new FailedMeaning(FARMER_ID, InferenceFailureReasonCode.UPSTREAM_FAILED)));
        cases.put(directory + "failure-output-invalid.json",
                new ResponseCase(new FailedMeaning(NITWIT_ID, InferenceFailureReasonCode.OUTPUT_INVALID)));
        cases.put(directory + "failure-internal-error.json",
                new ResponseCase(new FailedMeaning(NITWIT_ID, InferenceFailureReasonCode.INTERNAL_ERROR)));
        cases.put(directory + "ignored-unrequested-villager.json", ignored());

        cases.put(directory + "rejected-bedtime-not-after-nominal-wake.json",
                rejected(FARMER_ID, Reason.DOMAIN_INVARIANT_VIOLATED, "/plan/sleep"));
        cases.put(directory + "rejected-too-many-blocks.json",
                rejected(NITWIT_ID, Reason.DOMAIN_INVARIANT_VIOLATED, "/plan"));
        cases.put(directory + "rejected-anchors-not-increasing.json",
                rejected(FARMER_ID, Reason.DOMAIN_INVARIANT_VIOLATED, "/plan"));
        cases.put(directory + "rejected-anchor-before-nominal-wake.json",
                rejected(FARMER_ID, Reason.ANCHOR_OUTSIDE_NOMINAL_WINDOW, "/plan/agenda/0/at"));
        cases.put(directory + "rejected-anchor-at-bedtime.json",
                rejected(FARMER_ID, Reason.ANCHOR_OUTSIDE_NOMINAL_WINDOW, "/plan/agenda/1/at"));
        cases.put(directory + "rejected-lateness-out-of-domain.json",
                rejected(FARMER_ID, Reason.DOMAIN_INVARIANT_VIOLATED, "/plan/agenda/0"));
        cases.put(directory + "rejected-too-many-situational.json",
                rejected(FARMER_ID, Reason.TOO_MANY_SITUATIONAL_INTENTIONS, "/plan/situational"));

        cases.put(directory + "action-invalid-behavior-dropped.json", accepted(
                farmerBundle(
                        List.of(
                                blockAt(TimeOfDay.AT_08_00).gapFilling(fishingRepeated()).build(),
                                blockAt(TimeOfDay.AT_10_00).gapFilling(fishingRepeated()).build(),
                                blockAt(TimeOfDay.AT_12_00).gapFilling(fishingRepeated()).build()),
                        List.of()),
                dropped("/plan/agenda/0/action"),
                dropped("/plan/agenda/1/action"),
                dropped("/plan/agenda/2/action")));
        cases.put(directory + "action-ambient-replaced-with-ambient-filling.json", actionReplacedAt0800());
        cases.put(directory + "action-invalid-ambient-replaced-with-ambient-filling.json", actionReplacedAt0800());

        cases.put(directory + "gap-filling-entry-dropped.json", accepted(
                farmerBundle(
                        List.of(blockAt(TimeOfDay.AT_08_00)
                                .gapFilling(new WeightedRandomFilling(List.of(
                                        new WeightedFillingChoice(40, behavior(BehaviorKey.FISHING)))))
                                .build()),
                        List.of()),
                dropped("/plan/agenda/0/gapFilling/choices/1"),
                dropped("/plan/agenda/0/gapFilling/choices/2")));
        cases.put(directory + "gap-filling-every-entry-dropped-replaced.json", accepted(
                fishingOnlyAt0800(),
                dropped("/plan/agenda/0/gapFilling/sequence/0"),
                dropped("/plan/agenda/0/gapFilling/sequence/1"),
                recovery(Kind.GAP_FILLING_REPLACED_WITH_AMBIENT, "/plan/agenda/0/gapFilling")));
        cases.put(directory + "gap-filling-invalid-ambient-replaced.json", fillingReplacedAt0800());
        cases.put(directory + "gap-filling-empty-choices-replaced.json", fillingReplacedAt0800());
        cases.put(directory + "gap-filling-weight-out-of-domain-replaced.json", fillingReplacedAt0800());
        cases.put(directory + "gap-filling-repeat-sequence-too-long-replaced.json", fillingReplacedAt0800());

        cases.put(directory + "situational-entries-dropped.json", accepted(
                farmerBundle(
                        List.of(),
                        List.of(
                                new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "Not today.", targetTypes(Set.of(), Set.of())),
                                new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "", targetTypes(null, Set.of(DOG))))),
                dropped("/plan/situational/0"),
                dropped("/plan/situational/1"),
                dropped("/plan/situational/2"),
                dropped("/plan/situational/3"),
                dropped("/plan/situational/4"),
                dropped("/plan/situational/5")));
    }

    private static void registerNonconformingCases(Map<String, FixtureCase> cases) {
        String directory = NONCONFORMING_DIRECTORY;

        cases.put(directory + "ignored-not-an-object.json", ignored());
        cases.put(directory + "ignored-villager-id-missing.json", ignored());
        cases.put(directory + "ignored-villager-id-not-a-uuid.json", ignored());
        cases.put(directory + "ignored-repeated-key.json", ignored().markedBeyondTheSchema());

        cases.put(directory + "rejected-line-unknown-key.json", rejected(FARMER_ID, Reason.MALFORMED_LINE, "/confidence"));
        cases.put(directory + "rejected-plan-and-failure.json", rejected(FARMER_ID, Reason.MALFORMED_LINE, ""));
        cases.put(directory + "rejected-plan-null-beside-failure.json", rejected(FARMER_ID, Reason.MALFORMED_LINE, ""));
        cases.put(directory + "rejected-neither-plan-nor-failure.json", rejected(FARMER_ID, Reason.MALFORMED_LINE, ""));
        cases.put(directory + "rejected-failure-unknown-reason-code.json",
                rejected(FARMER_ID, Reason.MALFORMED_LINE, "/failure/reasonCode"));
        cases.put(directory + "rejected-plan-unknown-key.json", rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/mood"));
        cases.put(directory + "rejected-situational-missing.json",
                rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/situational"));
        cases.put(directory + "rejected-agenda-null.json", rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/agenda"));
        cases.put(directory + "rejected-sleep-not-half-hour.json",
                rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/sleep/bedtime"));
        cases.put(directory + "rejected-block-not-an-object.json",
                rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/agenda/1"));
        cases.put(directory + "rejected-lateness-not-a-whole-number.json",
                rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/agenda/0/maxLatenessMinutes"));
        cases.put(directory + "rejected-lateness-beyond-32-bits.json",
                rejected(FARMER_ID, Reason.MALFORMED_PLAN, "/plan/agenda/0/maxLatenessMinutes"));
        cases.put(directory + "rejected-unknown-intention.json",
                rejected(FARMER_ID, Reason.UNSUPPORTED_INTENTION, "/plan/agenda/0/intention"));

        cases.put(directory + "block-unknown-key-keeps-timing.json", accepted(
                farmerBundle(
                        List.of(blockAt(TimeOfDay.AT_08_00)
                                .maxLatenessMinutes(30)
                                .backgroundIntention(DayPlanActivityContext.WORK)
                                .build()),
                        List.of()),
                recovery(Kind.BLOCK_CONTENTS_REPLACED_WITH_AMBIENT, "/plan/agenda/0")));
        cases.put(directory + "action-not-an-object-keeps-timing.json", accepted(
                farmerBundle(
                        List.of(blockAt(TimeOfDay.AT_08_00)
                                .maxLatenessMinutes(45)
                                .backgroundIntention(DayPlanActivityContext.WORK)
                                .build()),
                        List.of()),
                recovery(Kind.BLOCK_CONTENTS_REPLACED_WITH_AMBIENT, "/plan/agenda/0")));
        cases.put(directory + "action-ambient-minutes-not-integer-replaced-with-ambient-filling.json", actionReplacedAt0800());
        cases.put(directory + "action-unclassifiable-replaced-with-ambient-filling.json", actionReplacedAt0800());
        cases.put(directory + "action-invocation-malformed-dropped.json", accepted(
                farmerBundle(
                        List.of(
                                blockAt(TimeOfDay.AT_08_00).build(),
                                blockAt(TimeOfDay.AT_10_00).build(),
                                blockAt(TimeOfDay.AT_12_00).build()),
                        List.of()),
                dropped("/plan/agenda/0/action"),
                dropped("/plan/agenda/1/action"),
                dropped("/plan/agenda/2/action")));
        cases.put(directory + "gap-filling-unknown-mode-replaced.json", fillingReplacedAt0800());
        cases.put(directory + "gap-filling-key-from-another-mode-replaced.json", fillingReplacedAt0800());

        cases.put(directory + "situational-null-under-args-dropped.json", accepted(
                farmerBundle(List.of(), List.of(behavior(BehaviorKey.DONATE_EMERALDS))),
                dropped("/plan/situational/0"),
                dropped("/plan/situational/1"),
                dropped("/plan/situational/2"),
                dropped("/plan/situational/3")));
        cases.put(directory + "situational-unknown-argument-dropped.json", accepted(
                farmerBundle(List.of(), List.of(new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "", targetTypes(null, Set.of(DOG))))),
                dropped("/plan/situational/0"),
                dropped("/plan/situational/1"),
                dropped("/plan/situational/2")));
        cases.put(directory + "situational-unclassifiable-dropped.json", accepted(
                farmerBundle(List.of(), List.of(behavior(BehaviorKey.DONATE_EMERALDS))),
                dropped("/plan/situational/0"),
                dropped("/plan/situational/1")));
    }

    private static PlanningBatchRequest dayEndWorkDayRequest() {
        PersonaBundle persona = PersonaBundle.builder()
                .name("Fixture Farmer")
                .profession("farmer")
                .geneSignals(List.of(
                        GeneSignal.builder()
                                .dimension(GeneType.STRENGTH)
                                .value(0.75)
                                .build(),
                        GeneSignal.builder()
                                .dimension(GeneType.CONSTITUTION)
                                .value(0.5)
                                .build(),
                        GeneSignal.builder()
                                .dimension(GeneType.AGILITY)
                                .value(0.25)
                                .build(),
                        GeneSignal.builder()
                                .dimension(GeneType.INTELLIGENCE)
                                .value(0.125)
                                .build(),
                        GeneSignal.builder()
                                .dimension(GeneType.WILL)
                                .value(0.625)
                                .build(),
                        GeneSignal.builder()
                                .dimension(GeneType.CHARISMA)
                                .value(0.875)
                                .build()))
                .characterSketch("A patient farmer who likes animals.")
                .facet(DialogueFacet.WAS_CURED)
                .anchors(Anchors.builder()
                        .body(new int[]{10, 64, -20})
                        .jobSite(new int[]{12, 64, -18})
                        .home(new int[]{8, 65, -25})
                        .build())
                .build();
        PlanningVillagerRequest farmer = PlanningVillagerRequest.fromDomain()
                .villagerId(FARMER_ID)
                .capture(FARMER_CAPTURE)
                .menuMetadata(FARMER_MENU_METADATA)
                .persona(persona)
                .snapshot(Snapshot.builder()
                        .site("RIPE_MELON", List.of(new int[]{14, 64, -16}, new int[]{15, 64, -16}))
                        .build())
                .dayType(PlanDayType.WORK_DAY)
                .observationCutoff(moment(FARMER_PLANNED_DAY - 1, 21_170))
                .recentOutcomes(farmerRecentOutcomes())
                .demands(List.of(
                        demand("minecraft:wheat", 12, 2),
                        demand("c:foods", 4, 5),
                        demand("minecraft:bread", 2, 5)))
                .surplus(List.of(
                        surplus("minecraft:pumpkin", 6, 0),
                        surplus("minecraft:melon_slice", 10, 3)))
                .build();
        return new PlanningBatchRequest(EXAMPLE_CONSTRAINTS, List.of(farmer));
    }

    private static List<ExecutionOutcome> farmerRecentOutcomes() {
        long twoDaysBefore = FARMER_PLANNED_DAY - 2;
        long dayBefore = FARMER_PLANNED_DAY - 1;
        return List.of(
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .startedAt(moment(twoDaysBefore, 8_000))
                        .endedAt(moment(twoDaysBefore, 9_750))
                        .endingReason(ExecutionEndingReason.COMPLETED)
                        .build(),
                planned(BehaviorKey.SMOKE_MEAT, ExecutionOrigin.PLANNED_GAP_FILLING)
                        .endedAt(moment(twoDaysBefore, 10_000))
                        .endingReason(ExecutionEndingReason.MISSING_FROM_CATALOG)
                        .build(),
                situational(BehaviorKey.PET_ANIMAL, SituationalTier.OPPORTUNISTIC)
                        .endedAt(moment(twoDaysBefore, 10_337))
                        .endingReason(ExecutionEndingReason.PRECONDITIONS_FAILED)
                        .build(),
                planned(BehaviorKey.EAT_FOOD, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .endedAt(moment(twoDaysBefore, 12_000))
                        .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                        .startWindowExpiryCause(StartWindowExpiryCause.EARLIER_PLANNED_WORK)
                        .build(),
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_GAP_FILLING)
                        .endedAt(moment(twoDaysBefore, 14_000))
                        .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                        .startWindowExpiryCause(StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION)
                        .build(),
                planned(BehaviorKey.CHART_RAIDERS, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .endedAt(moment(twoDaysBefore, 17_000))
                        .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                        .startWindowExpiryCause(StartWindowExpiryCause.ACTIVITY_EXCLUDED_PLANNED_WORK)
                        .build(),
                planned(BehaviorKey.EAT_FOOD, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .endedAt(moment(twoDaysBefore, 17_500))
                        .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                        .startWindowExpiryCause(StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW)
                        .build(),
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .endedAt(moment(twoDaysBefore, 18_000))
                        .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                        .startWindowExpiryCause(StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK)
                        .build(),
                situational(BehaviorKey.THROW_POTIONS, SituationalTier.REACTIVE)
                        .endedAt(moment(twoDaysBefore, 18_500))
                        .endingReason(ExecutionEndingReason.EXCEPTION_BEFORE_START)
                        .build(),
                situational(BehaviorKey.REPAIR_IRON_GOLEM, SituationalTier.DUTY)
                        .startedAt(moment(twoDaysBefore, 19_000))
                        .endedAt(moment(twoDaysBefore, 19_100))
                        .endingReason(ExecutionEndingReason.EXCEPTION_WHILE_RUNNING)
                        .build(),
                situational(BehaviorKey.THROW_POTIONS, SituationalTier.EMERGENCY)
                        .startedAt(moment(dayBefore, 7_000))
                        .endedAt(moment(dayBefore, 7_500))
                        .endingReason(ExecutionEndingReason.RUN_CEILING_REACHED)
                        .build(),
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .startedAt(moment(dayBefore, 8_000))
                        .endedAt(moment(dayBefore, 12_500))
                        .endingReason(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED)
                        .build(),
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_GAP_FILLING)
                        .startedAt(moment(dayBefore, 13_000))
                        .endedAt(moment(dayBefore, 13_200))
                        .endingReason(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION)
                        .displacingBehaviorKey(BehaviorKey.REPAIR_IRON_GOLEM)
                        .build(),
                planned(BehaviorKey.EAT_FOOD, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .startedAt(moment(dayBefore, 14_000))
                        .endedAt(moment(dayBefore, 14_050))
                        .endingReason(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION)
                        .build(),
                planned(BehaviorKey.CHART_RAIDERS, ExecutionOrigin.PLANNED_BLOCK_ACTION)
                        .startedAt(moment(dayBefore, 15_000))
                        .endedAt(moment(dayBefore, 15_400))
                        .endingReason(ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS)
                        .build(),
                situational(BehaviorKey.PET_ANIMAL, SituationalTier.OPPORTUNISTIC)
                        .startedAt(moment(dayBefore, 16_000))
                        .endedAt(moment(dayBefore, 15_000))
                        .endingReason(ExecutionEndingReason.CLOCK_JUMP_DETECTED)
                        .build(),
                planned(BehaviorKey.FISHING, ExecutionOrigin.PLANNED_GAP_FILLING)
                        .startedAt(moment(dayBefore, 18_000))
                        .endedAt(moment(dayBefore, 18_900))
                        .endingReason(ExecutionEndingReason.RUNTIME_RETIRED)
                        .build());
    }

    private static PlanningBatchRequest duringRestDayRequest() {
        GeneSignal[] evenGenes = Arrays.stream(GeneType.VALUES)
                .map(dimension -> GeneSignal.builder()
                        .dimension(dimension)
                        .value(0.5)
                        .build())
                .toArray(GeneSignal[]::new);
        PersonaBundle persona = PersonaBundle.builder()
                .name("Fixture Nitwit")
                .profession("nitwit")
                .geneSignals(List.of(evenGenes))
                .anchors(Anchors.builder().body(new int[]{0, 70, 0}).build())
                .build();
        PlanningVillagerRequest nitwit = PlanningVillagerRequest.fromDomain()
                .villagerId(NITWIT_ID)
                .capture(NITWIT_CAPTURE)
                .menuMetadata(Map.of())
                .persona(persona)
                .snapshot(Snapshot.builder().build())
                .dayType(PlanDayType.REST_DAY)
                .observationCutoff(moment(NITWIT_PLANNED_DAY, 333))
                .recentOutcomes(List.of())
                .demands(List.of())
                .surplus(List.of())
                .build();
        return new PlanningBatchRequest(EXAMPLE_CONSTRAINTS, List.of(nitwit));
    }

    private static PlanningBundle farmerBundle(List<AgendaBlock> agenda, List<BehaviorInvocation> situationalIntentions) {
        return PlanningBundle.builder()
                .generation(FARMER_CAPTURE.generation())
                .author(PlanAuthor.SIS)
                .calendarDay(FARMER_PLANNED_DAY)
                .sleepSchedule(FARMER_SLEEP)
                .agenda(agenda)
                .situationalIntentions(situationalIntentions)
                .build();
    }

    private static PlanningBundle fishingOnlyAt0800() {
        return farmerBundle(
                List.of(blockAt(TimeOfDay.AT_08_00).action(behavior(BehaviorKey.FISHING)).build()),
                List.of());
    }

    private static RepeatSequenceFilling fishingRepeated() {
        return new RepeatSequenceFilling(List.of(behavior(BehaviorKey.FISHING)));
    }

    private static ResponseCase actionReplacedAt0800() {
        return accepted(
                farmerBundle(
                        List.of(blockAt(TimeOfDay.AT_08_00)
                                .maxLatenessMinutes(45)
                                .backgroundIntention(DayPlanActivityContext.WORK)
                                .build()),
                        List.of()),
                recovery(Kind.BLOCK_CONTENTS_REPLACED_WITH_AMBIENT, "/plan/agenda/0"));
    }

    private static ResponseCase fillingReplacedAt0800() {
        return accepted(fishingOnlyAt0800(), recovery(Kind.GAP_FILLING_REPLACED_WITH_AMBIENT, "/plan/agenda/0/gapFilling"));
    }

    private static AgendaBlock.AgendaBlockBuilder blockAt(TimeOfDay anchor) {
        return AgendaBlock.builder()
                .at(CivilTimeOfDay.of(anchor))
                .gapFilling(new AmbientFilling());
    }

    private static BehaviorInvocation behavior(BehaviorKey behaviorKey) {
        return new BehaviorInvocation(behaviorKey, "", InvocationArguments.NONE);
    }

    private static BehaviorInvocation behavior(BehaviorKey behaviorKey, String reason) {
        return new BehaviorInvocation(behaviorKey, reason, InvocationArguments.NONE);
    }

    private static AmbientInvocation ambient(int minimumGameMinutes) {
        return new AmbientInvocation("", minimumGameMinutes);
    }

    private static InvocationArguments targetTypes(@Nullable Set<ResourceLocation> includedTypeIds, Set<ResourceLocation> excludedTypeIds) {
        return new InvocationArguments(new TargetTypeFilter(includedTypeIds, excludedTypeIds));
    }

    private static BehaviorOption option(BehaviorKey behaviorKey, InvocationParameterSchema schema, InvocationUse... uses) {
        return new BehaviorOption(behaviorKey, Set.of(uses), schema);
    }

    private static BehaviorPlanningMetadata metadata(BehaviorKey behaviorKey,
                                                     String description,
                                                     BehaviorCategory category,
                                                     WorkIntensity intensity,
                                                     int estimatedGameMinutes) {
        return BehaviorPlanningMetadata.builder()
                .key(behaviorKey)
                .displayName(behaviorKey.id())
                .description(description)
                .category(category)
                .intensity(intensity)
                .estimatedDuration(GameTicks.minutes(estimatedGameMinutes))
                .build();
    }

    private static ExecutionOutcome.ExecutionOutcomeBuilder planned(BehaviorKey behaviorKey, ExecutionOrigin origin) {
        return ExecutionOutcome.builder().behaviorKey(behaviorKey).origin(origin);
    }

    private static ExecutionOutcome.ExecutionOutcomeBuilder situational(BehaviorKey behaviorKey, SituationalTier tier) {
        return ExecutionOutcome.builder().behaviorKey(behaviorKey).origin(ExecutionOrigin.SITUATIONAL).situationalTier(tier);
    }

    private static CivilDateTime moment(long calendarDay, int civilTick) {
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(calendarDay, civilTick));
    }

    private static DemandDTO demand(String token, int shortfall, int priority) {
        return DemandDTO.builder().token(token).shortfall(shortfall).priority(priority).build();
    }

    private static SurplusDTO surplus(String token, int sellable, int dumpable) {
        return SurplusDTO.builder().token(token).sellable(sellable).dumpable(dumpable).build();
    }

    private static ResponseCase accepted(PlanningBundle farmerBundle, RecoveryMeaning... recoveries) {
        return new ResponseCase(new AcceptedMeaning(FARMER_ID, farmerBundle, List.of(recoveries)));
    }

    private static ResponseCase rejected(UUID villagerId, Reason reason, String jsonPointer) {
        return new ResponseCase(new RejectedMeaning(villagerId, reason, jsonPointer));
    }

    private static ResponseCase ignored() {
        return new ResponseCase(new IgnoredMeaning());
    }

    private static RecoveryMeaning dropped(String jsonPointer) {
        return new RecoveryMeaning(Kind.INVOCATION_DROPPED, jsonPointer);
    }

    private static RecoveryMeaning recovery(Kind kind, String jsonPointer) {
        return new RecoveryMeaning(kind, jsonPointer);
    }

    private static LineMeaning meaningOf(PlanningLineDecoding decoding) {
        return switch (decoding) {
            case PlanningLineDecoding.Ignored ignored -> new IgnoredMeaning();
            case PlanningLineDecoding.Accepted accepted -> new AcceptedMeaning(accepted.villagerId(), accepted.bundle(),
                    accepted.recoveries().stream()
                            .map(recovery -> new RecoveryMeaning(recovery.kind(), recovery.jsonPointer()))
                            .toList());
            case PlanningLineDecoding.Rejected rejected -> new RejectedMeaning(rejected.villagerId(),
                    rejected.rejection().reason(), rejected.rejection().jsonPointer());
            case PlanningLineDecoding.Failed failed -> new FailedMeaning(failed.villagerId(), failed.reasonCode());
        };
    }

    @Builder
    private record CapturedPlanPost(String method, String path, @Nullable String protocolHeader, JsonObject envelope) {
    }

    private sealed interface FixtureCase {
    }

    private record RequestCase(PlanningBatchRequest request) implements FixtureCase {
    }

    /**
     * @param beyondTheSchema true for a nonconforming line whose only defect no JSON Schema can express, so the
     *                        schema accepts it
     */
    private record ResponseCase(LineMeaning expected, boolean beyondTheSchema) implements FixtureCase {

        ResponseCase(LineMeaning expected) {
            this(expected, false);
        }

        ResponseCase markedBeyondTheSchema() {
            return new ResponseCase(this.expected, true);
        }

    }

    private sealed interface LineMeaning {
    }

    private record IgnoredMeaning() implements LineMeaning {
    }

    private record AcceptedMeaning(UUID villagerId, PlanningBundle bundle, List<RecoveryMeaning> recoveries)
            implements LineMeaning {
    }

    private record RejectedMeaning(UUID villagerId, Reason reason, String jsonPointer) implements LineMeaning {
    }

    private record FailedMeaning(UUID villagerId, InferenceFailureReasonCode reasonCode) implements LineMeaning {
    }

    private record RecoveryMeaning(Kind kind, String jsonPointer) {
    }

}
