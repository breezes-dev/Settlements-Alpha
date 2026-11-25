package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification.Failed;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification.Ignored;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification.Rejected;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification.Result;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Reads the part of a response line that every capability shares: the line is one strict JSON object, it names a
 * villager of the batch, and it holds exactly one of the capability's result and a failure.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InferenceLineClassifier {

    private static final Pattern CANONICAL_UUID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private static final String FAILURE_KEY = "failure";
    private static final Set<String> FAILURE_KEYS = Set.of("reasonCode");

    /**
     * Classifies one response line. Returns Ignored when the line is not one JSON object with unique keys, has no
     * villagerId in canonical UUID form, or names a villager the batch does not hold. Otherwise returns Rejected for
     * an unknown key, for neither of the result and the failure, for a failure beside the result key (even when that
     * key is JSON null), or for a malformed failure; Failed for a valid failure; and Result for a result, whose failure
     * may be JSON null. Thread-safe; does not log.
     *
     * @param isInBatch whether the villager is one the line may answer
     * @param resultKey the line's member that holds the capability's result, such as {@code plan}
     */
    public static InferenceLineClassification classify(@Nonnull String line,
                                                       @Nonnull Predicate<UUID> isInBatch,
                                                       @Nonnull String resultKey) {
        Optional<JsonElement> parsedLine = WireJson.parseStrict(line);
        if (parsedLine.isEmpty()) {
            return new Ignored("The line is not one strict JSON value with unique keys");
        }
        if (!parsedLine.get().isJsonObject()) {
            return new Ignored("The line is not a JSON object");
        }

        JsonObject lineObject = parsedLine.get().getAsJsonObject();
        Optional<UUID> villagerId = readVillagerId(lineObject);
        if (villagerId.isEmpty()) {
            return new Ignored("The line has no villagerId in canonical UUID form");
        }
        if (!isInBatch.test(villagerId.get())) {
            return new Ignored("The line names villager " + villagerId.get() + ", which the batch does not hold");
        }

        Optional<String> unknownKey = WireJson.findUnknownKey(lineObject, Set.of("villagerId", resultKey, FAILURE_KEY));
        if (unknownKey.isPresent()) {
            return new Rejected(villagerId.get(), WireJson.childPointer("", unknownKey.get()), "The key is unknown");
        }

        JsonElement result = WireJson.presentMember(lineObject, resultKey);
        JsonElement failure = WireJson.presentMember(lineObject, FAILURE_KEY);
        // A failure line does not define the result key, so even a null there is an unknown key on it
        boolean carriesResultKey = lineObject.has(resultKey);
        if (failure != null ? carriesResultKey : result == null) {
            return new Rejected(villagerId.get(), "", "The line must hold exactly one of " + resultKey + " and failure");
        }
        if (failure == null) {
            return new Result(villagerId.get(), result);
        }

        return classifyFailure(villagerId.get(), failure);
    }

    private static InferenceLineClassification classifyFailure(UUID villagerId, JsonElement failure) {
        String failurePointer = WireJson.childPointer("", FAILURE_KEY);
        if (!failure.isJsonObject()) {
            return new Rejected(villagerId, failurePointer, "The failure is not an object");
        }

        JsonObject failureObject = failure.getAsJsonObject();
        Optional<String> unknownKey = WireJson.findUnknownKey(failureObject, FAILURE_KEYS);
        if (unknownKey.isPresent()) {
            return new Rejected(villagerId, WireJson.childPointer(failurePointer, unknownKey.get()), "The key is unknown");
        }

        JsonElement reasonCode = WireJson.presentMember(failureObject, "reasonCode");
        if (reasonCode != null && WireJson.isString(reasonCode)) {
            for (InferenceFailureReasonCode code : InferenceFailureReasonCode.values()) {
                if (code.name().equals(reasonCode.getAsString())) {
                    return new Failed(villagerId, code);
                }
            }
        }
        return new Rejected(villagerId, WireJson.childPointer(failurePointer, "reasonCode"),
                "The reasonCode is missing or not a defined code");
    }

    private static Optional<UUID> readVillagerId(JsonObject line) {
        JsonElement villagerId = line.get("villagerId");
        if (villagerId == null || !WireJson.isString(villagerId) || !CANONICAL_UUID.matcher(villagerId.getAsString()).matches()) {
            return Optional.empty();
        }

        return Optional.of(UUID.fromString(villagerId.getAsString()));
    }

}
