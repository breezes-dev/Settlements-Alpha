package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BookDecorationTableTest {

    private static final ResourceLocation FLOWER = PageDecorationSlot.FULL_PAGE.spriteOf("baby_flower");
    private static final ResourceLocation SLEEP = PageDecorationSlot.FULL_PAGE.spriteOf("baby_sleep");
    private static final ResourceLocation NIGHT = PageDecorationSlot.FULL_PAGE.spriteOf("baby_night");

    @Test
    void babyFullPagePicture_followsTheTimeOfDayAtEachCut() {
        // Arrange
        long noon = TimeOfDay.AT_12_00.getMinecraftTick();
        long sunset = TimeOfDay.AT_18_00.getMinecraftTick();

        // Act & Assert
        assertEquals(FLOWER, BookDecorationTable.babyFullPagePictureAt(0L));
        assertEquals(FLOWER, BookDecorationTable.babyFullPagePictureAt(noon - 1));
        assertEquals(SLEEP, BookDecorationTable.babyFullPagePictureAt(noon));
        assertEquals(SLEEP, BookDecorationTable.babyFullPagePictureAt(sunset - 1));
        assertEquals(NIGHT, BookDecorationTable.babyFullPagePictureAt(sunset));
        assertEquals(NIGHT, BookDecorationTable.babyFullPagePictureAt(TimeOfDay.TICKS_PER_DAY - 1));
    }

    @Test
    void babyFullPagePicture_repeatsEachDay() {
        // Arrange
        long[] sampleTicksOfDay = {0L, 5999L, 6000L, 11999L, 12000L, 23999L};

        for (long tickOfDay : sampleTicksOfDay) {
            // Act
            ResourceLocation onFirstDay = BookDecorationTable.babyFullPagePictureAt(tickOfDay);
            ResourceLocation onLaterDay = BookDecorationTable.babyFullPagePictureAt(
                    tickOfDay + 7L * TimeOfDay.TICKS_PER_DAY);

            // Assert
            assertEquals(onFirstDay, onLaterDay, "tick of day " + tickOfDay);
        }
    }

}
