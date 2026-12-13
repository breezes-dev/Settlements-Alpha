package dev.breezes.settlements.infrastructure.network.codec;

import dev.breezes.settlements.domain.inventory.BackpackEntry;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import lombok.AccessLevel;
import lombok.CustomLog;
import lombok.NoArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.exception.ExceptionUtils;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Codec for a bounded list of {@link BackpackEntry} values with a details-omitted flag per entry.
 * The list bound and {@link #MAX_REPRESENTATIVE_BYTES} limit the encoded size.
 */
@CustomLog
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BackpackEntryListCodec {

    /**
     * The most bytes one representative may take on the wire with its components. A representative over it is sent as
     * its item with default components.
     */
    public static final int MAX_REPRESENTATIVE_BYTES = 2048;

    /**
     * Builds one element of a decoded list.
     *
     * @param <T> the element type
     */
    @FunctionalInterface
    public interface ElementFactory<T> {

        /**
         * @param entry          the decoded entry
         * @param detailsOmitted whether the representative has default components because its details exceeded the
         *                       byte limit or failed to encode
         */
        T create(@Nonnull BackpackEntry entry, boolean detailsOmitted);

    }

    /**
     * Writes the entries. A representative whose encoding with components exceeds
     * {@link #MAX_REPRESENTATIVE_BYTES} or throws is written again as its item with default components and flagged, and
     * no entry is left out for its size.
     *
     * @throws IllegalArgumentException if there are more than maxEntries entries, an entry's representative is empty
     *                                  or does not have count 1, or an entry's count is less than 1
     */
    public static void write(@Nonnull RegistryFriendlyByteBuf buffer,
                             @Nonnull List<BackpackEntry> entries,
                             int maxEntries) {
        Validate.isTrue(entries.size() <= maxEntries, "Backpack entry list has %s entries, over its bound of %s",
                entries.size(), maxEntries);

        buffer.writeVarInt(entries.size());
        // Reuse one capped buffer to avoid allocating one per entry while rejecting writes past the budget
        RegistryFriendlyByteBuf scratch = new RegistryFriendlyByteBuf(
                Unpooled.buffer(256, MAX_REPRESENTATIVE_BYTES), buffer.registryAccess(),
                buffer.getConnectionType());
        try {
            for (BackpackEntry entry : entries) {
                ItemStack representative = entry.representative();
                Validate.isTrue(!representative.isEmpty() && representative.getCount() == 1,
                        "Backpack entry representative must be a non-empty stack of count 1");
                Validate.isTrue(entry.count() >= 1, "Backpack entry count must be at least 1: %s", entry.count());

                scratch.clear();
                boolean detailsOmitted = !tryEncode(scratch, representative);
                if (detailsOmitted) {
                    ItemStack.STREAM_CODEC.encode(buffer, new ItemStack(representative.getItem()));
                } else {
                    buffer.writeBytes(scratch);
                }
                buffer.writeVarInt(entry.count());
                buffer.writeBoolean(detailsOmitted);
            }
        } finally {
            scratch.release();
        }
    }

    /**
     * Reads a list written by {@link #write}.
     *
     * @throws DecoderException if the length is outside 0 through maxEntries, a representative is empty or does not
     *                          have count 1, or an entry's count is less than 1
     */
    public static <T> List<T> read(@Nonnull RegistryFriendlyByteBuf buffer,
                                   int maxEntries,
                                   @Nonnull ElementFactory<T> elementFactory) {
        int entryCount = buffer.readVarInt();
        // Reject invalid lengths before they can drive an oversized allocation
        if (entryCount < 0 || entryCount > maxEntries) {
            throw new DecoderException("Backpack entry count " + entryCount + " is outside 0 through " + maxEntries);
        }

        List<T> elements = new ArrayList<>(entryCount);
        for (int i = 0; i < entryCount; i++) {
            ItemStack representative = ItemStack.STREAM_CODEC.decode(buffer);
            if (representative.getCount() != 1) {
                throw new DecoderException("Backpack entry representative has count " + representative.getCount());
            }
            int count = buffer.readVarInt();
            if (count < 1) {
                throw new DecoderException("Backpack entry count " + count + " is less than 1");
            }
            boolean detailsOmitted = buffer.readBoolean();
            elements.add(elementFactory.create(new BackpackEntry(representative, count), detailsOmitted));
        }
        return elements;
    }

    /**
     * Encodes the representative into the scratch buffer, returning false when it does not fit the buffer's capacity
     * or its components fail to encode.
     */
    private static boolean tryEncode(RegistryFriendlyByteBuf scratch, ItemStack representative) {
        try {
            ItemStack.STREAM_CODEC.encode(scratch, representative);
            return true;
        } catch (RuntimeException encodeFailure) {
            // Netty signals an overflow with IndexOutOfBoundsException, which some component codecs wrap. A component
            // that can't encode at all would otherwise fail the whole packet on the network thread
            if (ExceptionUtils.indexOfType(encodeFailure, IndexOutOfBoundsException.class) < 0) {
                log.warn("Sending {} without its components, which failed to encode",
                        BuiltInRegistries.ITEM.getKey(representative.getItem()), encodeFailure);
            }
            return false;
        }
    }

}
