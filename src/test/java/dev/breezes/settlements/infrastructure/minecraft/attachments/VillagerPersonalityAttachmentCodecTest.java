package dev.breezes.settlements.infrastructure.minecraft.attachments;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillagerPersonalityAttachmentCodecTest {

    private static final VillagerPersonality READY_PERSONALITY = VillagerPersonality.builder()
            .status(PersonalityStatus.READY)
            .characterSketch("A gruff but loyal blacksmith.")
            .phrasing("Says little and means all of it.")
            .delivery("Slow, with a pause before the last word.")
            .build();

    @Test
    void stateCodec_roundTripsReadyPersonality() {
        // Arrange, Act
        VillagerPersonality decoded = decode(encode(READY_PERSONALITY));

        // Assert
        assertEquals(READY_PERSONALITY, decoded);
    }

    @Test
    void stateCodec_roundTripsPendingPersonality() {
        // Arrange, Act
        VillagerPersonality decoded = decode(encode(VillagerPersonality.pending()));

        // Assert
        assertEquals(VillagerPersonality.pending(), decoded);
    }

    @Test
    void stateCodec_decodesUnknownStatusNameAsPending() {
        // Arrange: a status the build does not know must degrade, not fail the load
        JsonObject payload = encode(READY_PERSONALITY).getAsJsonObject();
        payload.addProperty("status", "REMOVED_STATUS");

        // Act
        VillagerPersonality decoded = decode(payload);

        // Assert
        assertEquals(VillagerPersonality.pending(), decoded);
    }

    @Test
    void stateCodec_decodesEmptyObjectAsPending() {
        // Arrange
        JsonObject payload = new JsonObject();

        // Act
        VillagerPersonality decoded = decode(payload);

        // Assert
        assertEquals(VillagerPersonality.pending(), decoded);
    }

    @Test
    void stateCodec_decodesAReadyPersonaMissingATextAsPending() {
        // Arrange: a ready persona without its delivery is one the domain refuses, such as one saved before it had a delivery
        JsonObject payload = encode(READY_PERSONALITY).getAsJsonObject();
        payload.remove("delivery");

        // Act
        VillagerPersonality decoded = decode(payload);

        // Assert
        assertEquals(VillagerPersonality.pending(), decoded);
    }

    @Test
    void stateCodec_decodesAReadyPersonaWithABlankSketchAsPending() {
        // Arrange: a blank sketch is non-empty, yet reads as the pending text, so the domain refuses it
        JsonObject payload = encode(READY_PERSONALITY).getAsJsonObject();
        payload.addProperty("characterSketch", " ");

        // Act
        VillagerPersonality decoded = decode(payload);

        // Assert
        assertEquals(VillagerPersonality.pending(), decoded);
    }

    private static JsonElement encode(VillagerPersonality personality) {
        return VillagerPersonalityAttachmentCodec.STATE_CODEC.encodeStart(JsonOps.INSTANCE, personality)
                .resultOrPartial(Assertions::fail)
                .orElseThrow();
    }

    private static VillagerPersonality decode(JsonElement payload) {
        return VillagerPersonalityAttachmentCodec.STATE_CODEC.decode(JsonOps.INSTANCE, payload)
                .resultOrPartial(Assertions::fail)
                .orElseThrow()
                .getFirst();
    }

    private static final class Assertions {

        private Assertions() {
        }

        private static void fail(String message) {
            org.junit.jupiter.api.Assertions.fail(message);
        }

    }

}
