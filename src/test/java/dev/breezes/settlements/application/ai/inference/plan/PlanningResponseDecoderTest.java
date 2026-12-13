package dev.breezes.settlements.application.ai.inference.plan;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.breezes.settlements.application.ai.inference.InferenceFailureReasonCode;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseRejection.Reason;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class PlanningResponseDecoderTest {

    private static final UUID EARLY_RISER_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID LATE_RISER_ID = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static final Map<UUID, PlanningRequestCapture> CAPTURES = Map.of(
            EARLY_RISER_ID, captureWakingAt(TimeOfDay.AT_06_00),
            LATE_RISER_ID, captureWakingAt(TimeOfDay.AT_10_00));

    private static final String EARLY_RISER_FAILURE_LINE =
            "{\"villagerId\":\"00000000-0000-0000-0000-00000000000a\",\"failure\":{\"reasonCode\":\"DEADLINE_EXCEEDED\"}}";

    @Test
    void decodeLine_failsTheVillagerOfAStrictFailureLine() {
        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(EARLY_RISER_FAILURE_LINE, CAPTURES);

        // Assert
        assertEquals(new PlanningLineDecoding.Failed(EARLY_RISER_ID, InferenceFailureReasonCode.DEADLINE_EXCEEDED), decoding);
    }

    @Test
    void decodeLine_dropsAnActionWhoseIdIsLongerThanABehaviorKeyAllows() {
        // Arrange
        String longId = "a".repeat(BehaviorKey.MAX_ID_LENGTH + 1);
        String line = "{\"villagerId\":\"00000000-0000-0000-0000-00000000000a\",\"plan\":{"
                + "\"sleep\":{\"bedtime\":\"21:00\",\"wakeTomorrow\":\"06:00\"},"
                + "\"agenda\":[{\"at\":\"08:00\",\"action\":{\"id\":\"" + longId + "\"}}],"
                + "\"situational\":[]}}";

        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(line, CAPTURES);

        // Assert
        PlanningLineDecoding.Accepted accepted = assertInstanceOf(PlanningLineDecoding.Accepted.class, decoding);
        assertEquals(PlanningResponseRecovery.Kind.INVOCATION_DROPPED, accepted.recoveries().getFirst().kind());
        assertEquals("/plan/agenda/0/action", accepted.recoveries().getFirst().jsonPointer());
        assertNull(accepted.bundle().agenda().getFirst().action());
    }

    @Test
    void decodeLine_ignoresTextThatIsNotJson() {
        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine("deadline exceeded", CAPTURES);

        // Assert
        assertInstanceOf(PlanningLineDecoding.Ignored.class, decoding);
    }

    @Test
    void decodeLine_ignoresJsonThatOnlyALenientParserAccepts() {
        // Arrange
        String unquotedNames = "{villagerId:\"00000000-0000-0000-0000-00000000000a\",failure:{reasonCode:\"DEADLINE_EXCEEDED\"}}";

        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(unquotedNames, CAPTURES);

        // Assert
        assertInstanceOf(PlanningLineDecoding.Ignored.class, decoding);
    }

    @Test
    void decodeLine_ignoresALineHoldingTwoValues() {
        // Arrange
        String twoValues = EARLY_RISER_FAILURE_LINE + " " + EARLY_RISER_FAILURE_LINE;

        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(twoValues, CAPTURES);

        // Assert
        assertInstanceOf(PlanningLineDecoding.Ignored.class, decoding);
    }

    @Test
    void decodeLine_checksAnchorsAgainstTheNamedVillagersNominalWake() {
        // Arrange
        String lateRiserLine = "{\"villagerId\":\"00000000-0000-0000-0000-00000000000b\",\"plan\":{"
                + "\"sleep\":{\"bedtime\":\"21:00\",\"wakeTomorrow\":\"10:00\"},"
                + "\"agenda\":[{\"at\":\"08:00\",\"sequence\":[]}],\"situational\":[]}}";

        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(lateRiserLine, CAPTURES);

        // Assert
        PlanningLineDecoding.Rejected rejected = assertInstanceOf(PlanningLineDecoding.Rejected.class, decoding);
        assertEquals(LATE_RISER_ID, rejected.villagerId());
        assertEquals(Reason.ANCHOR_OUTSIDE_NOMINAL_WINDOW, rejected.rejection().reason());
    }

    @Test
    void decodeLine_escapesAnUnknownKeyInItsPointer() {
        // Arrange
        String slashAndTildeKey = "{\"villagerId\":\"00000000-0000-0000-0000-00000000000a\","
                + "\"failure\":{\"reasonCode\":\"DEADLINE_EXCEEDED\"},\"a/b~c\":1}";

        // Act
        PlanningLineDecoding decoding = PlanningResponseDecoder.decodeLine(slashAndTildeKey, CAPTURES);

        // Assert
        PlanningLineDecoding.Rejected rejected = assertInstanceOf(PlanningLineDecoding.Rejected.class, decoding);
        assertEquals("/a~1b~0c", rejected.rejection().jsonPointer());
    }

    @ParameterizedTest
    @CsvSource({"30,30", "30.0,30", "3e1,30", "3E+1,30", "300e-1,30", "-0,0", "0.0,0", "-7.00,-7",
            "2147483647,2147483647", "-2147483648,-2147483648", "2147483647.0,2147483647"})
    void integerValue_readsAnyWholeNumberWithinTheSigned32BitRange(String literal, int expected) {
        // Act
        OptionalInt value = PlanningResponseDecoder.integerValue(JsonParser.parseString(literal));

        // Assert
        assertEquals(OptionalInt.of(expected), value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"30.5", "0.5", "-0.001", "3e-1", "2147483648", "2147483648.0", "-2147483649",
            "3000000000", "1e10"})
    void integerValue_refusesAFractionOrAValueOutsideTheSigned32BitRange(String literal) {
        // Act
        OptionalInt value = PlanningResponseDecoder.integerValue(JsonParser.parseString(literal));

        // Assert
        assertEquals(OptionalInt.empty(), value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e2147483647", "-1e2147483647", "1e-2147483647", "1e-2147483648", "1e2147483648",
            "1e99999999999999999999", "1e-99999999999999999999"})
    void integerValue_refusesAHostileExponentWithoutExpandingIt(String literal) {
        // Arrange
        JsonElement element = JsonParser.parseString(literal);

        // Act
        OptionalInt value = assertTimeout(Duration.ofSeconds(10), () -> PlanningResponseDecoder.integerValue(element));

        // Assert
        assertEquals(OptionalInt.empty(), value);
    }

    @Test
    void integerValue_readsAZeroWrittenWithAHugeExponentAsZero() {
        // Act
        OptionalInt value = PlanningResponseDecoder.integerValue(JsonParser.parseString("0e2147483647"));

        // Assert
        assertEquals(OptionalInt.of(0), value);
    }

    @Test
    void integerValue_refusesANumberWrittenAsAString() {
        // Act
        OptionalInt value = PlanningResponseDecoder.integerValue(JsonParser.parseString("\"30\""));

        // Assert
        assertEquals(OptionalInt.empty(), value);
    }

    private static PlanningRequestCapture captureWakingAt(TimeOfDay nominalWake) {
        return PlanningRequestCapture.builder()
                .generation(new PlanningGeneration(1))
                .calendarDay(5)
                .nominalWake(nominalWake)
                .wakeSleepOffset(GameTicks.of(0))
                .menu(Map.of())
                .build();
    }

}
