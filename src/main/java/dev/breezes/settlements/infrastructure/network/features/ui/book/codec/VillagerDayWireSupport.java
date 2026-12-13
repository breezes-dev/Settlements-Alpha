package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.day.VillagerDayBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.world.CivilDateTime;
import io.netty.handler.codec.DecoderException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Codecs for values shared by Day snapshots. String lengths and collection counts are bounded on write and read.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VillagerDayWireSupport {

    static int readCount(FriendlyByteBuf buffer, int maxCount, String elementName) {
        int count = buffer.readVarInt();
        // Bound list allocations before reading any elements
        if (count < 0 || count > maxCount) {
            throw new DecoderException("Day " + elementName + " count " + count + " is outside 0 through " + maxCount);
        }
        return count;
    }

    static void writeCount(FriendlyByteBuf buffer, int count, int maxCount, String elementName) {
        Validate.isTrue(count >= 0 && count <= maxCount,
                "Day " + elementName + " count " + count + " is outside 0 through " + maxCount);
        buffer.writeVarInt(count);
    }

    static CivilDateTime readCivilDateTime(FriendlyByteBuf buffer) {
        return new CivilDateTime(buffer.readVarLong());
    }

    static void writeCivilDateTime(FriendlyByteBuf buffer, CivilDateTime time) {
        buffer.writeVarLong(time.dayTime());
    }

    @Nullable
    static CivilDateTime readNullableCivilDateTime(FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? readCivilDateTime(buffer) : null;
    }

    static void writeNullableCivilDateTime(FriendlyByteBuf buffer, @Nullable CivilDateTime time) {
        buffer.writeBoolean(time != null);
        if (time != null) {
            writeCivilDateTime(buffer, time);
        }
    }

    static String readReason(FriendlyByteBuf buffer) {
        return buffer.readUtf(VillagerDayLimits.MAX_REASON_LENGTH);
    }

    static void writeReason(FriendlyByteBuf buffer, String reason) {
        buffer.writeUtf(reason, VillagerDayLimits.MAX_REASON_LENGTH);
    }

    static String readKey(FriendlyByteBuf buffer) {
        return buffer.readUtf(VillagerDayLimits.MAX_KEY_LENGTH);
    }

    static void writeKey(FriendlyByteBuf buffer, String key) {
        buffer.writeUtf(key, VillagerDayLimits.MAX_KEY_LENGTH);
    }

    static ResourceLocation readResourceId(FriendlyByteBuf buffer) {
        return ResourceLocation.parse(readKey(buffer));
    }

    static void writeResourceId(FriendlyByteBuf buffer, ResourceLocation id) {
        writeKey(buffer, id.toString());
    }

    @Nullable
    static ActionRecipient readNullableRecipient(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return null;
        }
        String entityTypeId = readKey(buffer);
        String name = buffer.readBoolean() ? buffer.readUtf(VillagerDayLimits.MAX_RECIPIENT_NAME_LENGTH) : null;
        return ActionRecipient.builder().entityTypeId(entityTypeId).name(name).build();
    }

    static void writeNullableRecipient(FriendlyByteBuf buffer, @Nullable ActionRecipient recipient) {
        buffer.writeBoolean(recipient != null);
        if (recipient == null) {
            return;
        }
        writeKey(buffer, recipient.entityTypeId());
        buffer.writeBoolean(recipient.name() != null);
        if (recipient.name() != null) {
            buffer.writeUtf(recipient.name(), VillagerDayLimits.MAX_RECIPIENT_NAME_LENGTH);
        }
    }

    static BehaviorDisplayMetadata readDisplay(FriendlyByteBuf buffer) {
        String displayNameKey = readKey(buffer);
        ResourceLocation iconItemId = readResourceId(buffer);
        return BehaviorDisplayMetadata.builder().displayNameKey(displayNameKey).iconItemId(iconItemId).build();
    }

    static void writeDisplay(FriendlyByteBuf buffer, BehaviorDisplayMetadata display) {
        writeKey(buffer, display.displayNameKey());
        writeResourceId(buffer, display.iconItemId());
    }

    static List<VillagerDayBehavior> readBehaviorTable(FriendlyByteBuf buffer, int maxCount) {
        int count = readCount(buffer, maxCount, "behavior");
        List<VillagerDayBehavior> behaviors = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BehaviorKey behaviorKey = BehaviorKey.of(buffer.readUtf(VillagerDayLimits.MAX_BEHAVIOR_KEY_LENGTH));
            BehaviorDisplayMetadata display = readDisplay(buffer);
            behaviors.add(VillagerDayBehavior.builder().behaviorKey(behaviorKey).display(display).build());
        }
        return behaviors;
    }

    static void writeBehaviorTable(FriendlyByteBuf buffer, List<VillagerDayBehavior> behaviors, int maxCount) {
        writeCount(buffer, behaviors.size(), maxCount, "behavior");
        for (VillagerDayBehavior behavior : behaviors) {
            buffer.writeUtf(behavior.behaviorKey().id(), VillagerDayLimits.MAX_BEHAVIOR_KEY_LENGTH);
            writeDisplay(buffer, behavior.display());
        }
    }

}
