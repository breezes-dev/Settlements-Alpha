package dev.breezes.settlements.infrastructure.network.codec;

import dev.breezes.settlements.domain.common.TranslatableName;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Codec for a {@link TranslatableName}. Its strings are bounded on write and read.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TranslatableNameCodec {

    @Nullable
    public static TranslatableName readNullable(@Nonnull FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? read(buffer) : null;
    }

    public static TranslatableName read(@Nonnull FriendlyByteBuf buffer) {
        return TranslatableName.builder()
                .text(buffer.readUtf(TranslatableName.MAX_LENGTH))
                .translationKey(buffer.readBoolean() ? buffer.readUtf(TranslatableName.MAX_LENGTH) : null)
                .build();
    }

    public static void writeNullable(@Nonnull FriendlyByteBuf buffer, @Nullable TranslatableName name) {
        buffer.writeBoolean(name != null);
        if (name != null) {
            write(buffer, name);
        }
    }

    public static void write(@Nonnull FriendlyByteBuf buffer, @Nonnull TranslatableName name) {
        buffer.writeUtf(name.text(), TranslatableName.MAX_LENGTH);
        buffer.writeBoolean(name.translationKey() != null);
        if (name.translationKey() != null) {
            buffer.writeUtf(name.translationKey(), TranslatableName.MAX_LENGTH);
        }
    }

}
