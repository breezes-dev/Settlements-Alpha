package dev.breezes.settlements.application.ai.inference;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class InferenceLineClassifierTest {

    private static final UUID VILLAGER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-000000000001");
    private static final String ID_MEMBER = "\"villagerId\":\"" + VILLAGER_ID + "\"";
    private static final String FAILURE_MEMBER = "\"failure\":{\"reasonCode\":\"OUTPUT_INVALID\"}";

    @Test
    void classify_rejectsAFailureBesideANullResultKeyForEveryCapability() {
        for (String resultKey : new String[]{"persona", "plan"}) {
            // Arrange
            String line = "{" + ID_MEMBER + ",\"" + resultKey + "\":null," + FAILURE_MEMBER + "}";

            // Act
            InferenceLineClassification classification = InferenceLineClassifier.classify(line, VILLAGER_ID::equals, resultKey);

            // Assert
            assertInstanceOf(InferenceLineClassification.Rejected.class, classification, resultKey);
        }
    }

    @Test
    void classify_rejectsAFailureBesideAResult() {
        // Arrange
        String line = "{" + ID_MEMBER + ",\"persona\":{}," + FAILURE_MEMBER + "}";

        // Act
        InferenceLineClassification classification = InferenceLineClassifier.classify(line, VILLAGER_ID::equals, "persona");

        // Assert
        assertInstanceOf(InferenceLineClassification.Rejected.class, classification);
    }

    @Test
    void classify_keepsAResultLineWhoseFailureIsNull() {
        // Arrange
        String line = "{" + ID_MEMBER + ",\"persona\":{},\"failure\":null}";

        // Act
        InferenceLineClassification classification = InferenceLineClassifier.classify(line, VILLAGER_ID::equals, "persona");

        // Assert
        assertInstanceOf(InferenceLineClassification.Result.class, classification);
    }

    @Test
    void classify_rejectsALineWithNeitherAResultNorAFailure() {
        // Arrange
        String omitted = "{" + ID_MEMBER + "}";
        String bothNull = "{" + ID_MEMBER + ",\"persona\":null,\"failure\":null}";

        // Act, Assert
        assertInstanceOf(InferenceLineClassification.Rejected.class,
                InferenceLineClassifier.classify(omitted, VILLAGER_ID::equals, "persona"));
        assertInstanceOf(InferenceLineClassification.Rejected.class,
                InferenceLineClassifier.classify(bothNull, VILLAGER_ID::equals, "persona"));
    }

    @Test
    void classify_keepsAFailureLineWithoutTheResultKey() {
        // Arrange
        String line = "{" + ID_MEMBER + "," + FAILURE_MEMBER + "}";

        // Act
        InferenceLineClassification classification = InferenceLineClassifier.classify(line, VILLAGER_ID::equals, "plan");

        // Assert
        assertInstanceOf(InferenceLineClassification.Failed.class, classification);
    }

}
