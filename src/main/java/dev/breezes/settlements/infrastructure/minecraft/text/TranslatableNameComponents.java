package dev.breezes.settlements.infrastructure.minecraft.text;

import dev.breezes.settlements.domain.common.TranslatableName;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import javax.annotation.Nonnull;

/**
 * Converts names between {@link TranslatableName} and Minecraft's text components.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TranslatableNameComponents {

    /**
     * Returns the component's name without its style, with text over {@link TranslatableName#MAX_LENGTH} characters cut
     * to fit. A component keeps its translation key only when it is that translation alone, with no arguments and
     * nothing appended. Any other component is resolved in the language of the running game.
     */
    public static TranslatableName nameOf(@Nonnull Component component) {
        if (!(component.getContents() instanceof TranslatableContents translation)
                || translation.getArgs().length > 0
                || !component.getSiblings().isEmpty()
                || !TranslatableName.fitsAsTranslationKey(translation.getKey())) {
            return TranslatableName.untranslated(cutToFit(component.getString()));
        }

        String fallback = translation.getFallback();
        return TranslatableName.builder()
                .text(cutToFit(fallback == null ? component.getString() : fallback))
                .translationKey(translation.getKey())
                .build();
    }

    /**
     * Returns an unstyled component that shows the name in the language of whoever reads it.
     */
    public static Component componentOf(@Nonnull TranslatableName name) {
        if (name.translationKey() == null) {
            return Component.literal(name.text());
        }

        return Component.translatableWithFallback(name.translationKey(), name.text());
    }

    private static String cutToFit(String text) {
        if (text.length() <= TranslatableName.MAX_LENGTH) {
            return text;
        }

        // Cutting between the two halves of a surrogate pair would leave an unprintable character
        int end = Character.isHighSurrogate(text.charAt(TranslatableName.MAX_LENGTH - 1))
                ? TranslatableName.MAX_LENGTH - 1
                : TranslatableName.MAX_LENGTH;
        return text.substring(0, end);
    }

}
