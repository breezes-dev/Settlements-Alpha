package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerPersonaState;
import dev.breezes.settlements.domain.genetics.GeneType;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class VillagerNatureSnapshotCodecTest {

    @Test
    void roundtrip_writtenPersona_preservesSnapshot() {
        VillagerNatureSnapshot input = baseSnapshot()
                .personaState(VillagerPersonaState.WRITTEN)
                .characterSketch("A quiet giant who prefers building over talking, and never forgets a promise.")
                .build();

        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_eachPersonaState_preservesState() {
        for (VillagerPersonaState state : VillagerPersonaState.values()) {
            boolean written = state == VillagerPersonaState.WRITTEN;
            VillagerNatureSnapshot input = baseSnapshot()
                    .personaState(state)
                    .characterSketch(written ? "A sketch." : null)
                    .build();

            Assertions.assertEquals(state, roundtrip(input).personaState());
        }
    }

    @Test
    void construction_sketchWithoutWrittenState_isRejected() {
        VillagerNatureSnapshot.VillagerNatureSnapshotBuilder builder = baseSnapshot()
                .personaState(VillagerPersonaState.OFF)
                .characterSketch("A sketch that should not be there.");

        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_writtenStateWithoutSketch_isRejected() {
        VillagerNatureSnapshot.VillagerNatureSnapshotBuilder builder = baseSnapshot()
                .personaState(VillagerPersonaState.WRITTEN)
                .characterSketch(null);

        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_wrongGeneCount_isRejected() {
        VillagerNatureSnapshot.VillagerNatureSnapshotBuilder builder = baseSnapshot()
                .geneValues(List.of(0.5));

        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static VillagerNatureSnapshot roundtrip(VillagerNatureSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerNatureSnapshotCodec.write(buffer, snapshot);
        return VillagerNatureSnapshotCodec.read(buffer);
    }

    private static VillagerNatureSnapshot.VillagerNatureSnapshotBuilder baseSnapshot() {
        List<Double> geneValues = new ArrayList<>();
        for (int i = 0; i < GeneType.VALUES.length; i++) {
            geneValues.add(0.1 + i * 0.15);
        }
        return VillagerNatureSnapshot.builder()
                .personaState(VillagerPersonaState.OFF)
                .geneValues(geneValues);
    }

}
