package dev.breezes.settlements.infrastructure.minecraft.attachments;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import dev.breezes.settlements.shared.codec.EnumCodecs;

public final class VillagerPersonalityAttachmentCodec {

    private static final Codec<PersonalityStatus> STATUS_CODEC = EnumCodecs.lenient(PersonalityStatus.class, PersonalityStatus.PENDING);

    public static final Codec<VillagerPersonality> STATE_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    STATUS_CODEC.optionalFieldOf("status", PersonalityStatus.PENDING).forGetter(VillagerPersonality::status),
                    Codec.STRING.optionalFieldOf("characterSketch", "").forGetter(VillagerPersonality::characterSketch),
                    Codec.STRING.optionalFieldOf("phrasing", "").forGetter(VillagerPersonality::phrasing),
                    Codec.STRING.optionalFieldOf("delivery", "").forGetter(VillagerPersonality::delivery)
            ).apply(instance, VillagerPersonalityAttachmentCodec::restore));

    // A saved persona the domain fails to parse returns to pending and is written anew
    private static VillagerPersonality restore(PersonalityStatus status, String characterSketch, String phrasing, String delivery) {
        try {
            return VillagerPersonality.builder()
                    .status(status)
                    .characterSketch(characterSketch)
                    .phrasing(phrasing)
                    .delivery(delivery)
                    .build();
        } catch (IllegalArgumentException invalidPersona) {
            return VillagerPersonality.pending();
        }
    }

}
