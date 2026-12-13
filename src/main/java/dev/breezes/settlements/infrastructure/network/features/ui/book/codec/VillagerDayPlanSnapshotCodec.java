package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFillerEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerDayPlanSnapshotCodec {

    public static VillagerDayPlanSnapshot read(FriendlyByteBuf buffer) {
        VillagerDayPlanDay day = buffer.readEnum(VillagerDayPlanDay.class);
        int planSerial = buffer.readVarInt();
        VillagerDayPlan plan = buffer.readBoolean() ? readPlan(buffer) : null;
        return VillagerDayPlanSnapshot.builder()
                .day(day)
                .planSerial(planSerial)
                .plan(plan)
                .build();
    }

    public static void write(FriendlyByteBuf buffer, VillagerDayPlanSnapshot snapshot) {
        buffer.writeEnum(snapshot.day());
        buffer.writeVarInt(snapshot.planSerial());
        buffer.writeBoolean(snapshot.plan() != null);
        if (snapshot.plan() != null) {
            writePlan(buffer, snapshot.plan());
        }
    }

    private static VillagerDayPlan readPlan(FriendlyByteBuf buffer) {
        long calendarDay = buffer.readVarLong();
        PlanDayType dayType = buffer.readEnum(PlanDayType.class);
        PlanAuthor author = buffer.readEnum(PlanAuthor.class);
        CivilDateTime wake = VillagerDayWireSupport.readCivilDateTime(buffer);
        CivilDateTime bedtime = VillagerDayWireSupport.readCivilDateTime(buffer);
        CivilDateTime installedAt = VillagerDayWireSupport.readNullableCivilDateTime(buffer);

        int blockCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_BLOCKS, "block");
        List<VillagerDayPlanBlock> blocks = new ArrayList<>(blockCount);
        for (int i = 0; i < blockCount; i++) {
            blocks.add(readBlock(buffer));
        }

        int chanceCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_CHANCES, "chance");
        List<VillagerDayIntendedBehavior> chances = new ArrayList<>(chanceCount);
        for (int i = 0; i < chanceCount; i++) {
            chances.add(readIntendedBehavior(buffer));
        }

        return VillagerDayPlan.builder()
                .calendarDay(calendarDay)
                .dayType(dayType)
                .author(author)
                .wake(wake)
                .bedtime(bedtime)
                .installedAt(installedAt)
                .blocks(blocks)
                .chances(chances)
                .behaviors(VillagerDayWireSupport.readBehaviorTable(buffer, VillagerDayLimits.MAX_PLAN_BEHAVIORS))
                .build();
    }

    private static void writePlan(FriendlyByteBuf buffer, VillagerDayPlan plan) {
        buffer.writeVarLong(plan.calendarDay());
        buffer.writeEnum(plan.dayType());
        buffer.writeEnum(plan.author());
        VillagerDayWireSupport.writeCivilDateTime(buffer, plan.wake());
        VillagerDayWireSupport.writeCivilDateTime(buffer, plan.bedtime());
        VillagerDayWireSupport.writeNullableCivilDateTime(buffer, plan.installedAt());

        VillagerDayWireSupport.writeCount(buffer, plan.blocks().size(), VillagerDayLimits.MAX_BLOCKS, "block");
        for (VillagerDayPlanBlock block : plan.blocks()) {
            writeBlock(buffer, block);
        }

        VillagerDayWireSupport.writeCount(buffer, plan.chances().size(), VillagerDayLimits.MAX_CHANCES, "chance");
        for (VillagerDayIntendedBehavior chance : plan.chances()) {
            writeIntendedBehavior(buffer, chance);
        }

        VillagerDayWireSupport.writeBehaviorTable(buffer, plan.behaviors(), VillagerDayLimits.MAX_PLAN_BEHAVIORS);
    }

    private static VillagerDayPlanBlock readBlock(FriendlyByteBuf buffer) {
        CivilDateTime anchor = VillagerDayWireSupport.readCivilDateTime(buffer);
        VillagerDayIntendedBehavior action = buffer.readBoolean() ? readIntendedBehavior(buffer) : null;
        VillagerDayFiller filler = readFiller(buffer);
        BackgroundActivity intention = buffer.readBoolean() ? buffer.readEnum(BackgroundActivity.class) : null;
        return VillagerDayPlanBlock.builder()
                .anchor(anchor)
                .action(action)
                .filler(filler)
                .intention(intention)
                .build();
    }

    private static void writeBlock(FriendlyByteBuf buffer, VillagerDayPlanBlock block) {
        VillagerDayWireSupport.writeCivilDateTime(buffer, block.anchor());
        buffer.writeBoolean(block.action() != null);
        if (block.action() != null) {
            writeIntendedBehavior(buffer, block.action());
        }
        writeFiller(buffer, block.filler());
        writeNullableIntention(buffer, block.intention());
    }

    private static VillagerDayFiller readFiller(FriendlyByteBuf buffer) {
        AgendaGapFillingMode mode = buffer.readEnum(AgendaGapFillingMode.class);
        int entryCount = VillagerDayWireSupport.readCount(buffer, VillagerDayLimits.MAX_FILLER_ENTRIES, "filler entry");
        List<VillagerDayFillerEntry> entries = new ArrayList<>(entryCount);
        for (int i = 0; i < entryCount; i++) {
            boolean isBreak = buffer.readBoolean();
            entries.add(isBreak
                    ? VillagerDayFillerEntry.ofBreak()
                    : VillagerDayFillerEntry.ofBehavior(buffer.readVarInt()));
        }
        return new VillagerDayFiller(mode, entries);
    }

    private static void writeFiller(FriendlyByteBuf buffer, VillagerDayFiller filler) {
        buffer.writeEnum(filler.mode());
        VillagerDayWireSupport.writeCount(buffer, filler.entries().size(), VillagerDayLimits.MAX_FILLER_ENTRIES,
                "filler entry");
        for (VillagerDayFillerEntry entry : filler.entries()) {
            buffer.writeBoolean(entry.isBreak());
            if (!entry.isBreak()) {
                buffer.writeVarInt(entry.behaviorIndex());
            }
        }
    }

    private static VillagerDayIntendedBehavior readIntendedBehavior(FriendlyByteBuf buffer) {
        int behaviorIndex = buffer.readVarInt();
        String reason = VillagerDayWireSupport.readReason(buffer);
        return VillagerDayIntendedBehavior.builder().behaviorIndex(behaviorIndex).reason(reason).build();
    }

    private static void writeIntendedBehavior(FriendlyByteBuf buffer, VillagerDayIntendedBehavior intended) {
        buffer.writeVarInt(intended.behaviorIndex());
        VillagerDayWireSupport.writeReason(buffer, intended.reason());
    }

    private static void writeNullableIntention(FriendlyByteBuf buffer, @Nullable BackgroundActivity intention) {
        buffer.writeBoolean(intention != null);
        if (intention != null) {
            buffer.writeEnum(intention);
        }
    }

}
