package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Optional;

/**
 * A lookup table for book decoration sprites by the villager's decoration set and slot.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BookDecorationTable {

    private static final String BABY_SET = "baby";

    /**
     * The drawing's subject for each slot that has art, by decoration set.
     */
    private static final Map<String, Map<PageDecorationSlot, String>> SUBJECTS_BY_SET = Map.of(
            "fisherman", Map.of(PageDecorationSlot.FOOTER_MEDIUM, "fisherman"),
            "fletcher", Map.of(PageDecorationSlot.FOOTER_MEDIUM, "fletcher"),
            "nitwit", Map.of(PageDecorationSlot.FOOTER_MEDIUM, "nitwit"),
            // Vanilla keys the unemployed profession none, and having no trade it shares the nitwit's idle scene
            "none", Map.of(PageDecorationSlot.FOOTER_MEDIUM, "nitwit"));

    // Cache the sprite IDs to keep picture lookups allocation-free
    private static final ResourceLocation BABY_FLOWER_PICTURE = PageDecorationSlot.FULL_PAGE.spriteOf("baby_flower");
    private static final ResourceLocation BABY_SLEEP_PICTURE = PageDecorationSlot.FULL_PAGE.spriteOf("baby_sleep");
    private static final ResourceLocation BABY_NIGHT_PICTURE = PageDecorationSlot.FULL_PAGE.spriteOf("baby_night");

    /**
     * The baby set's full-page picture for the time of day. The flower starts at 06:00, the sleeper at 12:00, and
     * the night picture at 18:00. Each picture has a stable sprite ID instance, and lookups allocate nothing.
     *
     * @param dayTime the level's day time in ticks, with zero at 06:00 and values wrapped to a single day
     */
    public static ResourceLocation babyFullPagePictureAt(long dayTime) {
        long tickOfDay = Math.floorMod(dayTime, TimeOfDay.TICKS_PER_DAY);
        if (tickOfDay < TimeOfDay.AT_12_00.getMinecraftTick()) {
            return BABY_FLOWER_PICTURE;
        }
        if (tickOfDay < TimeOfDay.AT_18_00.getMinecraftTick()) {
            return BABY_SLEEP_PICTURE;
        }
        return BABY_NIGHT_PICTURE;
    }

    /**
     * The sprite assigned to the given villager and slot, or empty if no drawing is assigned. Babies use the baby
     * decoration set, and adult villagers use the path of their profession key. The result is empty for a baby's
     * full-page picture because its drawing follows the time of day.
     */
    public static Optional<ResourceLocation> spriteOf(@Nonnull VillagerSyncedFacts syncedFacts,
                                                      @Nonnull PageDecorationSlot slot) {
        String decorationSet = syncedFacts.baby()
                ? BABY_SET
                : BuiltInRegistries.VILLAGER_PROFESSION.getKey(syncedFacts.profession()).getPath();
        Map<PageDecorationSlot, String> subjectsBySlot = SUBJECTS_BY_SET.get(decorationSet);
        if (subjectsBySlot == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(subjectsBySlot.get(slot)).map(slot::spriteOf);
    }

}
