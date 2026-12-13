package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.day.VillagerDayDeed;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayReplanning;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerDayRecordSnapshotCodec {

    public static VillagerDayRecordSnapshot read(FriendlyByteBuf buffer) {
        int planSerial = buffer.readVarInt();
        long calendarDay = buffer.readVarLong();
        int epoch = buffer.readVarInt();
        CivilDateTime coverageStartedAt = VillagerDayWireSupport.readNullableCivilDateTime(buffer);
        boolean droppedEarlierEntries = buffer.readBoolean();
        int firstSequence = buffer.readVarInt();

        int entryCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_RECORD_ENTRIES, "entry");
        List<VillagerDayRecordEntry> entries = new ArrayList<>(entryCount);
        for (int i = 0; i < entryCount; i++) {
            entries.add(buffer.readBoolean() ? readDeed(buffer) : readReplanning(buffer));
        }

        return VillagerDayRecordSnapshot.builder()
                .planSerial(planSerial)
                .calendarDay(calendarDay)
                .epoch(epoch)
                .coverageStartedAt(coverageStartedAt)
                .droppedEarlierEntries(droppedEarlierEntries)
                .firstSequence(firstSequence)
                .entries(entries)
                .behaviors(VillagerDayWireSupport.readBehaviorTable(buffer, VillagerDayLimits.MAX_RECORD_BEHAVIORS))
                .build();
    }

    public static void write(FriendlyByteBuf buffer, VillagerDayRecordSnapshot snapshot) {
        buffer.writeVarInt(snapshot.planSerial());
        buffer.writeVarLong(snapshot.calendarDay());
        buffer.writeVarInt(snapshot.epoch());
        VillagerDayWireSupport.writeNullableCivilDateTime(buffer, snapshot.coverageStartedAt());
        buffer.writeBoolean(snapshot.droppedEarlierEntries());
        buffer.writeVarInt(snapshot.firstSequence());

        VillagerDayWireSupport.writeCount(buffer, snapshot.entries().size(), VillagerDayLimits.MAX_RECORD_ENTRIES,
                "entry");
        for (VillagerDayRecordEntry entry : snapshot.entries()) {
            switch (entry) {
                case VillagerDayDeed deed -> {
                    buffer.writeBoolean(true);
                    writeDeed(buffer, deed);
                }
                case VillagerDayReplanning replanning -> {
                    buffer.writeBoolean(false);
                    VillagerDayWireSupport.writeCivilDateTime(buffer, replanning.adoptedAt());
                }
            }
        }

        VillagerDayWireSupport.writeBehaviorTable(buffer, snapshot.behaviors(), VillagerDayLimits.MAX_RECORD_BEHAVIORS);
    }

    private static VillagerDayDeed readDeed(FriendlyByteBuf buffer) {
        int behaviorIndex = buffer.readVarInt();
        ExecutionOrigin origin = buffer.readEnum(ExecutionOrigin.class);
        VillagerDayOutcome outcome = buffer.readEnum(VillagerDayOutcome.class);
        CivilDateTime startedAt = VillagerDayWireSupport.readNullableCivilDateTime(buffer);
        CivilDateTime endedAt = VillagerDayWireSupport.readCivilDateTime(buffer);
        ActionRecipient recipient = VillagerDayWireSupport.readNullableRecipient(buffer);
        boolean belongsToTodaysPlan = buffer.readBoolean();
        String reason = VillagerDayWireSupport.readReason(buffer);
        return VillagerDayDeed.builder()
                .behaviorIndex(behaviorIndex)
                .origin(origin)
                .outcome(outcome)
                .startedAt(startedAt)
                .endedAt(endedAt)
                .recipient(recipient)
                .belongsToTodaysPlan(belongsToTodaysPlan)
                .reason(reason)
                .build();
    }

    private static void writeDeed(FriendlyByteBuf buffer, VillagerDayDeed deed) {
        buffer.writeVarInt(deed.behaviorIndex());
        buffer.writeEnum(deed.origin());
        buffer.writeEnum(deed.outcome());
        VillagerDayWireSupport.writeNullableCivilDateTime(buffer, deed.startedAt());
        VillagerDayWireSupport.writeCivilDateTime(buffer, deed.endedAt());
        VillagerDayWireSupport.writeNullableRecipient(buffer, deed.recipient());
        buffer.writeBoolean(deed.belongsToTodaysPlan());
        VillagerDayWireSupport.writeReason(buffer, deed.reason());
    }

    private static VillagerDayReplanning readReplanning(FriendlyByteBuf buffer) {
        return new VillagerDayReplanning(VillagerDayWireSupport.readCivilDateTime(buffer));
    }

}
