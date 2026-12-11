package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerPersonaState;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerNatureSnapshotCodec {

    // Allow two UTF-16 code units per code point so every valid sketch fits
    private static final int MAX_SKETCH_LENGTH = VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS * 2;
    private static final int GENE_COUNT = GeneType.VALUES.length;

    public static VillagerNatureSnapshot read(@Nonnull FriendlyByteBuf buffer) {
        VillagerPersonaState personaState = buffer.readEnum(VillagerPersonaState.class);
        String characterSketch = readNullableSketch(buffer);
        List<Double> geneValues = new ArrayList<>(GENE_COUNT);
        for (int i = 0; i < GENE_COUNT; i++) {
            geneValues.add(buffer.readDouble());
        }

        return VillagerNatureSnapshot.builder()
                .personaState(personaState)
                .characterSketch(characterSketch)
                .geneValues(geneValues)
                .build();
    }

    public static void write(@Nonnull FriendlyByteBuf buffer, @Nonnull VillagerNatureSnapshot snapshot) {
        buffer.writeEnum(snapshot.personaState());
        writeNullableSketch(buffer, snapshot.characterSketch());
        for (double geneValue : snapshot.geneValues()) {
            buffer.writeDouble(geneValue);
        }
    }

    @Nullable
    private static String readNullableSketch(@Nonnull FriendlyByteBuf buffer) {
        boolean present = buffer.readBoolean();
        return present ? buffer.readUtf(MAX_SKETCH_LENGTH) : null;
    }

    private static void writeNullableSketch(@Nonnull FriendlyByteBuf buffer, @Nullable String sketch) {
        buffer.writeBoolean(sketch != null);
        if (sketch != null) {
            buffer.writeUtf(sketch, MAX_SKETCH_LENGTH);
        }
    }

}
