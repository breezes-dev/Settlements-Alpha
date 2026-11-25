package dev.breezes.settlements.application.ai.inference.persona;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.breezes.settlements.application.ai.inference.HttpInferenceTransport;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceConfig;
import dev.breezes.settlements.application.ai.inference.InferenceFailureReasonCode;
import dev.breezes.settlements.domain.genetics.GeneSignal;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.personality.OriginType;
import dev.breezes.settlements.domain.personality.ParentPersona;
import dev.breezes.settlements.domain.personality.PersonaLineageSnapshot;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import dev.harrel.jsonschema.Validator;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.assertEverySchemaIsAValid2020_12Schema;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.closedValuesBySchemaMemberName;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.constantNames;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.discoverFixturePaths;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.readFixture;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.stringsByMemberName;
import static dev.breezes.settlements.application.ai.inference.InferenceContractTestSupport.validateAgainstSchema;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/**
 * Verifies PERSONA request serialization and response decoding against the contract fixtures, and the fixtures against
 * the contract schemas.
 */
class PersonaWireContractTest {

    private static final Gson GSON = new Gson();

    private static final String CAPABILITY_FOLDER = "persona";
    private static final List<String> SCHEMA_PATHS = List.of("definitions.schema.json", "envelope.schema.json",
            "failure-line.schema.json", "persona/request.schema.json", "persona/response-line.schema.json");
    private static final String REQUEST_DIRECTORY = "request/";
    private static final String CONFORMING_REQUEST_DIRECTORY = "request/conforming/";
    private static final String WHOLE_REFUSAL_DIRECTORY = "request/nonconforming/";
    private static final String VILLAGER_REFUSAL_DIRECTORY = "request/villager-nonconforming/";
    private static final String CONFORMING_RESPONSE_DIRECTORY = "response/conforming/";
    private static final String NONCONFORMING_RESPONSE_DIRECTORY = "response/nonconforming/";
    private static final List<String> VOCABULARY_DIRECTORIES = List.of(CONFORMING_REQUEST_DIRECTORY, CONFORMING_RESPONSE_DIRECTORY);

    private static final UUID RESPONSE_VILLAGER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-000000000001");
    private static final Set<UUID> WAITING_VILLAGERS = Set.of(RESPONSE_VILLAGER_ID);

    private static final String MARA = "Mara has spent her whole life tending the terraced wheat fields on the eastern slope, "
            + "rising before the roosters to check the irrigation channels and mend the low stone walls. She is patient "
            + "with children and short with traders who haggle too long, and she keeps a small, well-worn notebook of "
            + "every harvest since her first.";
    private static final String TOMAS = "Tomas wanders the village edge at dusk, trading rumors for apples.";
    private static final String NO_SKETCH = "";
    // Text that normalizes to nothing, and text with the marks normalization would remove: the lineage is sent as stored
    private static final String INVISIBLE_ONLY_SKETCH = "​ ";
    private static final String UNNORMALIZED_SKETCH = "  Old Wren never left\nthe well.​";
    private static final String SUPPLEMENTARY_CHARACTER = "💧";
    private static final String REPEATED_UNIT = "Keeps to the river path.";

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
                    ? "persona/request.schema.json"
                    : "persona/response-line.schema.json";

            // Act
            Validator.Result result = validateAgainstSchema(schemaPath, readFixture(CAPABILITY_FOLDER, fixturePath));

            // Assert
            if (fixtureCase.mustPassTheSchema()) {
                assertTrue(result.isValid(), () -> "The schema rejects " + fixturePath + ": " + result.getErrors());
            } else if (fixtureCase.beyondTheSchema()) {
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
        PersonaVillagerRequest villager = villager(1, OriginType.WORLDGEN, false, genes(0.5, 0.5, 0.5, 0.5, 0.5, 0.5), PersonaLineageSnapshot.empty());

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new PersonaBatchRequest(List.of(villager, villager)));
    }

    @Test
    void batchRequest_acceptsTheMostVillagersSisAcceptsAndRejectsOneMore() {
        // Arrange
        List<PersonaVillagerRequest> atTheLimit = new ArrayList<>();
        for (int villagerNumber = 1; villagerNumber <= PersonaBatchRequest.MAX_VILLAGERS; villagerNumber++) {
            atTheLimit.add(villager(villagerNumber, OriginType.UNKNOWN, false, genes(0.5, 0.5, 0.5, 0.5, 0.5, 0.5), PersonaLineageSnapshot.empty()));
        }
        List<PersonaVillagerRequest> overTheLimit = new ArrayList<>(atTheLimit);
        overTheLimit.add(villager(PersonaBatchRequest.MAX_VILLAGERS + 1, OriginType.UNKNOWN, false,
                genes(0.5, 0.5, 0.5, 0.5, 0.5, 0.5), PersonaLineageSnapshot.empty()));

        // Act, Assert
        assertDoesNotThrow(() -> new PersonaBatchRequest(atTheLimit));
        assertThrows(IllegalArgumentException.class, () -> new PersonaBatchRequest(overTheLimit));
    }

    @Test
    void personaPost_rendersTheProtocolFourEnvelopeWithTheCanonicalPayload() {
        // Arrange
        String locale = "es_mx";
        UUID requestId = new UUID(0L, 42L);
        Duration deadline = Duration.ofSeconds(300);
        JsonElement expectedPayload = JsonParser.parseString(readFixture(CAPABILITY_FOLDER, "request/conforming/every-origin.json"));
        PersonaBatchRequest request = ((ConformingRequestCase) CASES.get("request/conforming/every-origin.json")).request();

        // Act
        String body;
        try (HttpInferenceTransport transport = new HttpInferenceTransport(new InferenceConfig(true, "http://127.0.0.1:1", "", locale))) {
            body = transport.renderEnvelope(InferenceCapability.PERSONA, requestId, request, deadline);
        }

        // Assert
        JsonObject envelope = JsonParser.parseString(body).getAsJsonObject();
        assertEquals(Set.of("protocolVersion", "requestId", "capability", "locale", "deadlineMillis", "payload"), envelope.keySet());
        assertEquals(4, envelope.get("protocolVersion").getAsInt());
        assertEquals(requestId.toString(), envelope.get("requestId").getAsString());
        assertEquals("PERSONA", envelope.get("capability").getAsString());
        assertEquals(locale, envelope.get("locale").getAsString());
        assertEquals(deadline.toMillis(), envelope.get("deadlineMillis").getAsLong());
        assertEquals(expectedPayload, envelope.get("payload"));
        Validator.Result envelopeResult = validateAgainstSchema("envelope.schema.json", body);
        assertTrue(envelopeResult.isValid(), () -> "The envelope breaks its schema: " + envelopeResult.getErrors());
    }

    /**
     * The closed vocabularies of the PERSONA payload and its lines, by the wire member that holds them.
     */
    private static Map<String, Set<String>> closedVocabularies() {
        return Map.of(
                "spawnType", constantNames(OriginType.class),
                "dimension", constantNames(GeneType.class),
                "reasonCode", constantNames(InferenceFailureReasonCode.class));
    }

    private static void assertFixtureMatchesCase(String fixturePath) {
        // Arrange
        FixtureCase fixtureCase = CASES.get(fixturePath);
        assertNotNull(fixtureCase, () -> "No registered case for " + fixturePath);
        String fixture = readFixture(CAPABILITY_FOLDER, fixturePath);

        switch (fixtureCase) {
            case ConformingRequestCase requestCase -> {
                // Act
                JsonElement serialized = JsonParser.parseString(GSON.toJson(requestCase.request()));

                // Assert
                assertEquals(JsonParser.parseString(fixture), serialized);
            }
            case RefusedRequestCase ignored -> {
                // The mod never sends a request like this, so there is nothing to serialize; the schema test judges the file.
            }
            case ResponseCase responseCase -> {
                if (fixturePath.startsWith(NONCONFORMING_RESPONSE_DIRECTORY)) {
                    assertFalse(responseCase.expected() instanceof AcceptedMeaning,
                            "A line that breaks a rule must not decode as a persona accepted");
                }

                // Act
                LineMeaning decoded = meaningOf(PersonaResponseDecoder.decodeLine(fixture, WAITING_VILLAGERS));

                // Assert
                assertEquals(responseCase.expected(), decoded);
            }
        }
    }

    private static Map<String, FixtureCase> registeredCases() {
        Map<String, FixtureCase> cases = new HashMap<>();
        registerConformingRequestCases(cases);
        registerRefusedRequestCases(cases);
        registerConformingResponseCases(cases);
        registerNonconformingResponseCases(cases);
        return cases;
    }

    private static void registerConformingRequestCases(Map<String, FixtureCase> cases) {
        cases.put("request/conforming/every-origin.json", new ConformingRequestCase(batch(
                villager(1, OriginType.BRED, false, genes(0.62, 0.48, 0.71, 0.35, 0.55, 0.4), lineage(MARA, TOMAS)),
                villager(2, OriginType.WORLDGEN, false, genes(0.12, 0.88, 0.45, 0.67, 0.23, 0.51), PersonaLineageSnapshot.empty()),
                villager(3, OriginType.ZOMBIE_CONVERTED, false, genes(0.39, 0.27, 0.93, 0.08, 0.76, 0.64), PersonaLineageSnapshot.empty()),
                villager(4, OriginType.UNKNOWN, false, genes(0.5, 0.5, 0.5, 0.5, 0.5, 0.5), PersonaLineageSnapshot.empty()))));
        cases.put("request/conforming/gene-extremes-and-nitwit.json", new ConformingRequestCase(batch(
                villager(10, OriginType.WORLDGEN, true, genes(0.0, 1.0, 0.003, 0.997, 0.01, 0.99), PersonaLineageSnapshot.empty()),
                villager(11, OriginType.WORLDGEN, false, genes(1.0, 0.0, 0.995, 0.005, 0.985, 0.015), PersonaLineageSnapshot.empty()),
                villager(12, OriginType.ZOMBIE_CONVERTED, true, genes(0.07, 0.93, 0.5, 0.5, 0.02, 0.98), PersonaLineageSnapshot.empty()))));
        cases.put("request/conforming/lineage-shapes.json", new ConformingRequestCase(batch(
                villager(5, OriginType.BRED, false, genes(0.44, 0.58, 0.31, 0.72, 0.66, 0.29), lineage(MARA, TOMAS)),
                villager(6, OriginType.BRED, false, genes(0.52, 0.41, 0.6, 0.37, 0.49, 0.83), lineage(MARA, NO_SKETCH)),
                villager(7, OriginType.BRED, true, genes(0.21, 0.34, 0.18, 0.09, 0.3, 0.57), lineage(NO_SKETCH, TOMAS)),
                villager(8, OriginType.BRED, false, genes(0.73, 0.65, 0.47, 0.54, 0.38, 0.42), lineage(INVISIBLE_ONLY_SKETCH, UNNORMALIZED_SKETCH)),
                villager(9, OriginType.BRED, false, genes(0.6, 0.6, 0.25, 0.8, 0.15, 0.7), PersonaLineageSnapshot.empty()))));
        cases.put("request/conforming/lineage-sketches-at-their-longest.json", new ConformingRequestCase(batch(
                villager(13, OriginType.BRED, false, genes(0.44, 0.58, 0.31, 0.72, 0.66, 0.29),
                        lineage(textOfLength(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS),
                                SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS))))));
    }

    private static void registerRefusedRequestCases(Map<String, FixtureCase> cases) {
        for (String fileName : List.of(
                "defective-item-without-an-id", "empty-batch", "item-is-an-array", "item-is-not-an-object",
                "payload-is-a-string", "payload-is-an-array", "payload-is-null", "unknown-top-level-key",
                "villager-id-given-twice-in-one-item", "villager-id-in-braces", "villager-id-missing", "villager-id-not-a-string", "villager-id-not-a-uuid",
                "villager-id-null", "villager-id-without-hyphens", "villagers-is-a-string", "villagers-is-an-object",
                "villagers-is-null", "villagers-key-missing")) {
            cases.put(WHOLE_REFUSAL_DIRECTORY + fileName + ".json", new RefusedRequestCase(false));
        }
        // A schema cannot see an id repeated across items, or a repeated key whose last value is a valid one
        for (String fileName : List.of(
                "villager-id-repeated",
                "villager-id-repeated-in-another-letter-case", "villagers-key-given-twice")) {
            cases.put(WHOLE_REFUSAL_DIRECTORY + fileName + ".json", new RefusedRequestCase(true));
        }

        for (String fileName : List.of(
                "gene-dimension-as-an-object", "gene-dimension-in-another-letter-case", "gene-dimension-unknown",
                "gene-signal-unknown-key", "gene-signals-missing", "gene-value-a-string", "gene-value-above-one",
                "gene-value-below-zero", "gene-value-missing", "genes-duplicate-replacing-another-dimension",
                "genes-duplicated-dimension", "genes-empty", "genes-incomplete", "genes-not-an-array", "is-nitwit-missing",
                "is-nitwit-not-a-boolean", "item-unknown-key", "lineage-both-parents-empty",
                "lineage-character-sketch-missing", "lineage-character-sketch-not-a-string", "lineage-character-sketch-null",
                "lineage-character-sketch-over-1000-code-points-in-astral-characters",
                "lineage-character-sketch-over-1000-code-points", "lineage-null", "lineage-parent-missing",
                "lineage-side-unknown-key", "lineage-unknown-key", "spawn-type-as-an-object",
                "spawn-type-in-another-letter-case", "spawn-type-missing", "spawn-type-unknown")) {
            cases.put(VILLAGER_REFUSAL_DIRECTORY + fileName + ".json", new RefusedRequestCase(false));
        }
        // A schema cannot see a repeated key
        cases.put(VILLAGER_REFUSAL_DIRECTORY + "item-key-given-twice.json", new RefusedRequestCase(true));
    }

    private static void registerConformingResponseCases(Map<String, FixtureCase> cases) {
        cases.put("response/conforming/failure-deadline-exceeded.json", conforming(failed(InferenceFailureReasonCode.DEADLINE_EXCEEDED)));
        cases.put("response/conforming/failure-input-invalid.json", conforming(failed(InferenceFailureReasonCode.INPUT_INVALID)));
        cases.put("response/conforming/failure-internal-error.json", conforming(failed(InferenceFailureReasonCode.INTERNAL_ERROR)));
        cases.put("response/conforming/failure-output-invalid.json", conforming(failed(InferenceFailureReasonCode.OUTPUT_INVALID)));
        cases.put("response/conforming/failure-upstream-failed.json", conforming(failed(InferenceFailureReasonCode.UPSTREAM_FAILED)));

        cases.put("response/conforming/result-with-plain-text.json", conforming(accepted(
                "They mend fences along the river path and hum while they work.",
                "They say what they saw, then what to do about it.",
                "They speak slowly, with a pause before the last word.")));
        cases.put("response/conforming/result-with-non-ascii-text.json", conforming(accepted(
                "Zoë repairs the village bells and says little about it.",
                "They call a finished job gemütlich and leave it at that.",
                "They speak softly, with an old accent and a naïve lilt.")));
        cases.put("response/conforming/result-with-chinese-text.json", conforming(accepted(
                "你好世界。 这个村民住在河边。",
                "话不多，只说要紧的。",
                "轻声细语。")));
        cases.put("response/conforming/result-with-strings-at-their-longest.json", conforming(accepted(
                textOfLength(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS),
                textOfLength(VillagerPersonality.PHRASING_MAX_CODE_POINTS),
                textOfLength(VillagerPersonality.DELIVERY_MAX_CODE_POINTS))));
        cases.put("response/conforming/result-with-strings-at-their-longest-in-astral-characters.json", conforming(accepted(
                SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS),
                SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.PHRASING_MAX_CODE_POINTS),
                SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.DELIVERY_MAX_CODE_POINTS))));
    }

    private static void registerNonconformingResponseCases(Map<String, FixtureCase> cases) {
        String directory = NONCONFORMING_RESPONSE_DIRECTORY;

        // A line that cannot be held to a waiting villager affects no villager. A schema cannot see a repeated key.
        for (String fileName : List.of("line-is-a-string", "line-is-an-array", "line-is-null", "villager-id-missing",
                "villager-id-not-a-string", "villager-id-not-a-uuid")) {
            cases.put(directory + fileName + ".json", nonconforming(ignored()));
        }
        cases.put(directory + "line-key-given-twice.json", nonconforming(ignored()).markedBeyondTheSchema());
        cases.put(directory + "persona-key-given-twice.json", nonconforming(ignored()).markedBeyondTheSchema());

        for (String fileName : List.of("neither-persona-nor-failure", "persona-and-failure-both-null", "persona-and-failure-both-present",
                "persona-null-beside-failure")) {
            cases.put(directory + fileName + ".json", nonconforming(rejected("")));
        }
        cases.put(directory + "line-unknown-key.json", nonconforming(rejected("/attempt")));

        cases.put(directory + "failure-is-an-array.json", nonconforming(rejected("/failure")));
        cases.put(directory + "failure-is-not-an-object.json", nonconforming(rejected("/failure")));
        cases.put(directory + "failure-unknown-key.json", nonconforming(rejected("/failure/detail")));
        for (String fileName : List.of("failure-reason-code-in-another-letter-case", "failure-reason-code-missing",
                "failure-reason-code-not-a-string", "failure-reason-code-null", "failure-reason-code-unknown")) {
            cases.put(directory + fileName + ".json", nonconforming(rejected("/failure/reasonCode")));
        }

        cases.put(directory + "persona-is-an-array.json", nonconforming(rejected("/persona")));
        cases.put(directory + "persona-is-not-an-object.json", nonconforming(rejected("/persona")));
        cases.put(directory + "persona-unknown-key.json", nonconforming(rejected("/persona/adjectives")));

        for (TextField field : TextField.values()) {
            for (String defect : List.of("missing", "not-a-string", "null")) {
                cases.put(directory + "persona-" + field.fileNamePrefix + "-" + defect + ".json",
                        nonconforming(rejected(field.pointer)));
            }
            cases.put(directory + field.fileNamePrefix + "-empty.json", nonconforming(rejected(field.pointer)));
            for (String suffix : List.of("", "-in-astral-characters")) {
                cases.put(directory + field.fileNamePrefix + "-over-" + field.maxCodePoints + "-code-points" + suffix + ".json",
                        nonconforming(rejected(field.pointer)));
            }

            // A schema states bounds, not which characters a string may hold
            for (String defect : List.of("bidirectional-control", "byte-order-mark", "control-character", "double-space",
                    "hangul-filler", "ideographic-space", "leading-space", "line-break", "no-break-space", "noncharacter",
                    "private-use-character", "soft-hyphen", "tab", "variation-selector", "zero-width-space",
                    field == TextField.CHARACTER_SKETCH ? "trailing-line-break" : "trailing-space")) {
                cases.put(directory + field.fileNamePrefix + "-with-" + defect + ".json",
                        nonconforming(rejected(field.pointer)).markedBeyondTheSchema());
            }
        }
    }

    private static PersonaBatchRequest batch(PersonaVillagerRequest... villagers) {
        return new PersonaBatchRequest(List.of(villagers));
    }

    private static PersonaVillagerRequest villager(int villagerNumber,
                                                   OriginType spawnType,
                                                   boolean isNitwit,
                                                   List<GeneSignal> geneSignals,
                                                   PersonaLineageSnapshot lineage) {
        UUID villagerId = UUID.fromString(String.format("00000000-0000-4000-8000-%012d", villagerNumber));
        return PersonaVillagerRequest.fromDomain(villagerId, spawnType, isNitwit, geneSignals, lineage);
    }

    /**
     * Signals in {@link GeneType} declaration order.
     */
    private static List<GeneSignal> genes(double... valuesInDeclarationOrder) {
        assertEquals(GeneType.VALUES.length, valuesInDeclarationOrder.length);
        List<GeneSignal> signals = new ArrayList<>();
        for (GeneType type : GeneType.VALUES) {
            signals.add(GeneSignal.builder().dimension(type).value(valuesInDeclarationOrder[type.ordinal()]).build());
        }
        return signals;
    }

    private static PersonaLineageSnapshot lineage(String parentASketch, String parentBSketch) {
        return new PersonaLineageSnapshot(new ParentPersona(parentASketch), new ParentPersona(parentBSketch));
    }

    /**
     * Returns text of exactly the given length in code points, made of one sentence repeated.
     */
    private static String textOfLength(int length) {
        StringBuilder text = new StringBuilder(REPEATED_UNIT);
        while (text.length() + 1 + REPEATED_UNIT.length() < length) {
            text.append(' ').append(REPEATED_UNIT);
        }
        return text.append("K".repeat(length - text.length())).toString();
    }

    private static ResponseCase conforming(LineMeaning expected) {
        return new ResponseCase(expected, false, true);
    }

    private static ResponseCase nonconforming(LineMeaning expected) {
        return new ResponseCase(expected, false, false);
    }

    private static LineMeaning accepted(String characterSketch, String phrasing, String delivery) {
        return new AcceptedMeaning(RESPONSE_VILLAGER_ID, VillagerPersonality.builder()
                .status(PersonalityStatus.READY)
                .characterSketch(characterSketch)
                .phrasing(phrasing)
                .delivery(delivery)
                .build());
    }

    private static LineMeaning rejected(String jsonPointer) {
        return new RejectedMeaning(RESPONSE_VILLAGER_ID, jsonPointer);
    }

    private static LineMeaning ignored() {
        return new IgnoredMeaning();
    }

    private static LineMeaning failed(InferenceFailureReasonCode reasonCode) {
        return new FailedMeaning(RESPONSE_VILLAGER_ID, reasonCode);
    }

    private static LineMeaning meaningOf(PersonaLineDecoding decoding) {
        return switch (decoding) {
            case PersonaLineDecoding.Ignored ignored -> new IgnoredMeaning();
            case PersonaLineDecoding.Accepted accepted -> new AcceptedMeaning(accepted.villagerId(), accepted.personality());
            case PersonaLineDecoding.Rejected rejected -> new RejectedMeaning(rejected.villagerId(), rejected.jsonPointer());
            case PersonaLineDecoding.Failed failed -> new FailedMeaning(failed.villagerId(), failed.reasonCode());
        };
    }

    /**
     * The persona's texts, with the fixture file name prefix, the JSON Pointer of the member, and the bound in code points.
     */
    private enum TextField {

        CHARACTER_SKETCH("character-sketch", "/persona/characterSketch", VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS),
        PHRASING("phrasing", "/persona/phrasing", VillagerPersonality.PHRASING_MAX_CODE_POINTS),
        DELIVERY("delivery", "/persona/delivery", VillagerPersonality.DELIVERY_MAX_CODE_POINTS);

        private final String fileNamePrefix;
        private final String pointer;
        private final int maxCodePoints;

        TextField(String fileNamePrefix, String pointer, int maxCodePoints) {
            this.fileNamePrefix = fileNamePrefix;
            this.pointer = pointer;
            this.maxCodePoints = maxCodePoints;
        }

    }

    private sealed interface FixtureCase {

        /**
         * Whether the fixture must satisfy its schema.
         */
        boolean mustPassTheSchema();

        /**
         * Whether the fixture is nonconforming only in a way no JSON Schema can express, so the schema accepts it.
         */
        boolean beyondTheSchema();

    }

    private record ConformingRequestCase(PersonaBatchRequest request) implements FixtureCase {

        @Override
        public boolean mustPassTheSchema() {
            return true;
        }

        @Override
        public boolean beyondTheSchema() {
            return false;
        }

    }

    /**
     * A request the mod never sends and SIS refuses.
     */
    private record RefusedRequestCase(boolean beyondTheSchema) implements FixtureCase {

        @Override
        public boolean mustPassTheSchema() {
            return false;
        }

    }

    private record ResponseCase(LineMeaning expected, boolean beyondTheSchema, boolean mustPassTheSchema) implements FixtureCase {

        ResponseCase markedBeyondTheSchema() {
            return new ResponseCase(this.expected, true, false);
        }

    }

    private sealed interface LineMeaning {
    }

    private record IgnoredMeaning() implements LineMeaning {
    }

    private record AcceptedMeaning(UUID villagerId, VillagerPersonality personality) implements LineMeaning {
    }

    private record RejectedMeaning(UUID villagerId, String jsonPointer) implements LineMeaning {
    }

    private record FailedMeaning(UUID villagerId, InferenceFailureReasonCode reasonCode) implements LineMeaning {
    }

}
