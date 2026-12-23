package dev.breezes.settlements.domain.common;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A name that can read differently in each language. A reader whose language translates the key sees that translation,
 * and any other reader sees the text.
 *
 * @param text           at most {@link #MAX_LENGTH} characters, possibly empty
 * @param translationKey 1 to {@link #MAX_LENGTH} characters, or null when every reader sees the text
 */
@Builder
public record TranslatableName(String text, @Nullable String translationKey) {

    public static final int MAX_LENGTH = 128;

    public TranslatableName {
        Validate.isTrue(text.length() <= MAX_LENGTH, "text must be at most %s characters", MAX_LENGTH);
        Validate.isTrue(translationKey == null || fitsAsTranslationKey(translationKey),
                "translationKey must be 1 to %s characters", MAX_LENGTH);
    }

    /**
     * Creates a name every reader sees as written.
     */
    public static TranslatableName untranslated(@Nonnull String text) {
        return TranslatableName.builder()
                .text(text)
                .build();
    }

    /**
     * Returns whether a name can hold the key.
     */
    public static boolean fitsAsTranslationKey(@Nonnull String translationKey) {
        return !translationKey.isEmpty() && translationKey.length() <= MAX_LENGTH;
    }

}
