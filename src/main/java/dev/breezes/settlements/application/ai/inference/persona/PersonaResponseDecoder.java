package dev.breezes.settlements.application.ai.inference.persona;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassification;
import dev.breezes.settlements.application.ai.inference.InferenceLineClassifier;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static dev.breezes.settlements.application.ai.inference.WireJson.childPointer;
import static dev.breezes.settlements.application.ai.inference.WireJson.findUnknownKey;
import static dev.breezes.settlements.application.ai.inference.WireJson.isString;
import static dev.breezes.settlements.application.ai.inference.WireJson.presentMember;

/**
 * Decodes PERSONA response lines into personas under the PERSONA contract's validation rules. A persona is kept for
 * the villager's life, so a defective one is rejected and never repaired.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PersonaResponseDecoder {

    private static final String PERSONA_POINTER = "/persona";

    private static final List<TextField> TEXT_FIELDS = List.of(
            new TextField("characterSketch", VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS),
            new TextField("phrasing", VillagerPersonality.PHRASING_MAX_CODE_POINTS),
            new TextField("delivery", VillagerPersonality.DELIVERY_MAX_CODE_POINTS));
    private static final Set<String> PERSONA_KEYS = TEXT_FIELDS.stream().map(TextField::key).collect(Collectors.toSet());

    /**
     * Decodes one response line against the villagers still waiting in the batch. Returns Ignored when the line is not
     * one JSON object with unique keys, has no villagerId in canonical UUID form, or names a villager that is not
     * waiting. Otherwise returns an accepted persona, a reported failure, or a rejection. Thread-safe; does not log.
     */
    public static PersonaLineDecoding decodeLine(@Nonnull String line, @Nonnull Set<UUID> waitingVillagerIds) {
        InferenceLineClassification classification = InferenceLineClassifier.classify(line, waitingVillagerIds::contains, "persona");
        return switch (classification) {
            case InferenceLineClassification.Ignored ignored -> new PersonaLineDecoding.Ignored(ignored.detail());
            case InferenceLineClassification.Rejected rejected ->
                    new PersonaLineDecoding.Rejected(rejected.villagerId(), rejected.jsonPointer(), rejected.detail());
            case InferenceLineClassification.Failed failed ->
                    new PersonaLineDecoding.Failed(failed.villagerId(), failed.reasonCode());
            case InferenceLineClassification.Result result -> decodePersona(result.villagerId(), result.result());
        };
    }

    private static PersonaLineDecoding decodePersona(UUID villagerId, JsonElement persona) {
        if (!persona.isJsonObject()) {
            return new PersonaLineDecoding.Rejected(villagerId, PERSONA_POINTER, "The persona is not an object");
        }

        JsonObject personaObject = persona.getAsJsonObject();
        Optional<String> unknownKey = findUnknownKey(personaObject, PERSONA_KEYS);
        if (unknownKey.isPresent()) {
            return new PersonaLineDecoding.Rejected(villagerId, childPointer(PERSONA_POINTER, unknownKey.get()),
                    "The key is unknown");
        }

        for (TextField field : TEXT_FIELDS) {
            Optional<String> defect = findTextDefect(presentMember(personaObject, field.key()), field.maxCodePoints());
            if (defect.isPresent()) {
                return new PersonaLineDecoding.Rejected(villagerId, childPointer(PERSONA_POINTER, field.key()), defect.get());
            }
        }

        return new PersonaLineDecoding.Accepted(villagerId, VillagerPersonality.builder()
                .status(PersonalityStatus.READY)
                .characterSketch(personaObject.get("characterSketch").getAsString())
                .phrasing(personaObject.get("phrasing").getAsString())
                .delivery(personaObject.get("delivery").getAsString())
                .build());
    }

    private static Optional<String> findTextDefect(@Nullable JsonElement text, int maxCodePoints) {
        if (text == null || !isString(text)) {
            return Optional.of("The member is missing or not a string");
        }

        String value = text.getAsString();
        int codePoints = value.codePointCount(0, value.length());
        if (codePoints < 1 || codePoints > maxCodePoints) {
            return Optional.of("The string is empty or longer than its bound");
        }
        if (!VillagerPersonality.isNormalizedText(value)) {
            return Optional.of("The string is not normalized");
        }

        return Optional.empty();
    }

    private record TextField(String key, int maxCodePoints) {
    }

}
