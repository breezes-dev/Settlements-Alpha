package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNoChanceReason;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNow;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowIdle;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerDayProgressSnapshotCodec {

    public static VillagerDayProgressSnapshot read(FriendlyByteBuf buffer) {
        int planSerial = buffer.readVarInt();

        int standingCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_BLOCKS, "standing");
        List<VillagerDayBlockStanding> standings = new ArrayList<>(standingCount);
        for (int i = 0; i < standingCount; i++) {
            standings.add(readStanding(buffer));
        }

        VillagerDayNow now = buffer.readBoolean() ? readNow(buffer) : null;

        int flagCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_CHANCES, "open chance flag");
        List<Boolean> openChances = new ArrayList<>(flagCount);
        for (int i = 0; i < flagCount; i++) {
            openChances.add(buffer.readBoolean());
        }

        VillagerDayNoChanceReason noChanceReason =
                buffer.readBoolean() ? buffer.readEnum(VillagerDayNoChanceReason.class) : null;

        return VillagerDayProgressSnapshot.builder()
                .planSerial(planSerial)
                .standings(standings)
                .now(now)
                .openChances(openChances)
                .noChanceReason(noChanceReason)
                .build();
    }

    public static void write(FriendlyByteBuf buffer, VillagerDayProgressSnapshot snapshot) {
        buffer.writeVarInt(snapshot.planSerial());

        VillagerDayWireSupport.writeCount(buffer, snapshot.standings().size(), VillagerDayLimits.MAX_BLOCKS,
                "standing");
        for (VillagerDayBlockStanding standing : snapshot.standings()) {
            writeStanding(buffer, standing);
        }

        buffer.writeBoolean(snapshot.now() != null);
        if (snapshot.now() != null) {
            writeNow(buffer, snapshot.now());
        }

        VillagerDayWireSupport.writeCount(buffer, snapshot.openChances().size(), VillagerDayLimits.MAX_CHANCES,
                "open chance flag");
        for (boolean open : snapshot.openChances()) {
            buffer.writeBoolean(open);
        }

        buffer.writeBoolean(snapshot.noChanceReason() != null);
        if (snapshot.noChanceReason() != null) {
            buffer.writeEnum(snapshot.noChanceReason());
        }
    }

    private static VillagerDayBlockStanding readStanding(FriendlyByteBuf buffer) {
        AgendaBlockPosition position = buffer.readEnum(AgendaBlockPosition.class);
        AgendaActionStanding actionStanding =
                buffer.readBoolean() ? buffer.readEnum(AgendaActionStanding.class) : null;
        CivilDateTime actionStartedAt = VillagerDayWireSupport.readNullableCivilDateTime(buffer);
        VillagerDayOutcome outcome = buffer.readBoolean() ? buffer.readEnum(VillagerDayOutcome.class) : null;
        CivilDateTime actionEndedAt = VillagerDayWireSupport.readNullableCivilDateTime(buffer);
        return VillagerDayBlockStanding.builder()
                .position(position)
                .actionStanding(actionStanding)
                .actionStartedAt(actionStartedAt)
                .outcome(outcome)
                .actionEndedAt(actionEndedAt)
                .build();
    }

    private static void writeStanding(FriendlyByteBuf buffer, VillagerDayBlockStanding standing) {
        buffer.writeEnum(standing.position());
        writeNullableEnum(buffer, standing.actionStanding());
        VillagerDayWireSupport.writeNullableCivilDateTime(buffer, standing.actionStartedAt());
        writeNullableEnum(buffer, standing.outcome());
        VillagerDayWireSupport.writeNullableCivilDateTime(buffer, standing.actionEndedAt());
    }

    private static VillagerDayNow readNow(FriendlyByteBuf buffer) {
        if (buffer.readBoolean()) {
            return readRun(buffer);
        }
        VillagerDayIdleActivity activity = buffer.readEnum(VillagerDayIdleActivity.class);
        CivilDateTime since = VillagerDayWireSupport.readNullableCivilDateTime(buffer);
        return VillagerDayNowIdle.builder().activity(activity).since(since).build();
    }

    private static void writeNow(FriendlyByteBuf buffer, VillagerDayNow now) {
        switch (now) {
            case VillagerDayNowRun run -> {
                buffer.writeBoolean(true);
                writeRun(buffer, run);
            }
            case VillagerDayNowIdle idle -> {
                buffer.writeBoolean(false);
                buffer.writeEnum(idle.activity());
                VillagerDayWireSupport.writeNullableCivilDateTime(buffer, idle.since());
            }
        }
    }

    private static VillagerDayNowRun readRun(FriendlyByteBuf buffer) {
        BehaviorDisplayMetadata display = VillagerDayWireSupport.readDisplay(buffer);
        CivilDateTime startedAt = VillagerDayWireSupport.readCivilDateTime(buffer);
        ExecutionOrigin origin = buffer.readBoolean() ? buffer.readEnum(ExecutionOrigin.class) : null;
        ActionRecipient recipient = VillagerDayWireSupport.readNullableRecipient(buffer);
        String reason = VillagerDayWireSupport.readReason(buffer);
        return VillagerDayNowRun.builder()
                .display(display)
                .startedAt(startedAt)
                .origin(origin)
                .recipient(recipient)
                .reason(reason)
                .build();
    }

    private static void writeRun(FriendlyByteBuf buffer, VillagerDayNowRun run) {
        VillagerDayWireSupport.writeDisplay(buffer, run.display());
        VillagerDayWireSupport.writeCivilDateTime(buffer, run.startedAt());
        writeNullableEnum(buffer, run.origin());
        VillagerDayWireSupport.writeNullableRecipient(buffer, run.recipient());
        VillagerDayWireSupport.writeReason(buffer, run.reason());
    }

    private static <E extends Enum<E>> void writeNullableEnum(FriendlyByteBuf buffer, @Nullable E value) {
        buffer.writeBoolean(value != null);
        if (value != null) {
            buffer.writeEnum(value);
        }
    }

}
