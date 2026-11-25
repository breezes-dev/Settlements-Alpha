package dev.breezes.settlements.domain.ai.schedule;

import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.TimeOfDay;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleProfileTest {

    @Test
    void defaultProfiles_existForAllVanillaProfessionConstants() {
        Set<VillagerProfessionKey> professions = Set.of(
                VillagerProfessionKey.NONE,
                VillagerProfessionKey.ARMORER,
                VillagerProfessionKey.BUTCHER,
                VillagerProfessionKey.CARTOGRAPHER,
                VillagerProfessionKey.CLERIC,
                VillagerProfessionKey.FARMER,
                VillagerProfessionKey.FISHERMAN,
                VillagerProfessionKey.FLETCHER,
                VillagerProfessionKey.LEATHERWORKER,
                VillagerProfessionKey.LIBRARIAN,
                VillagerProfessionKey.MASON,
                VillagerProfessionKey.NITWIT,
                VillagerProfessionKey.SHEPHERD,
                VillagerProfessionKey.TOOLSMITH,
                VillagerProfessionKey.WEAPONSMITH
        );

        for (VillagerProfessionKey profession : professions) {
            assertEquals(profession, ScheduleProfile.defaultFor(profession).profession());
        }
    }

    @Test
    void defaultFor_aProfessionWithoutADefault_returnsAProfileForThatProfession() {
        // Arrange
        VillagerProfessionKey moddedProfession = new VillagerProfessionKey(
                ResourceLocation.fromNamespaceAndPath("examplemod", "beekeeper"));

        // Act
        ScheduleProfile profile = ScheduleProfile.defaultFor(moddedProfession);

        // Assert
        assertEquals(moddedProfession, profile.profession());
    }

    @Test
    void defaultProfileTicks_areInValidRange() {
        List<ScheduleProfile> profiles = ScheduleProfile.defaultProfiles();

        for (ScheduleProfile profile : profiles) {
            assertValidTick(profile.defaultWakeTick());
            assertValidTick(profile.defaultSleepTick());
            assertValidTick(profile.workStartTick());
            assertValidTick(profile.workEndTick());
        }
    }

    @Test
    void builder_rejectsNegativeTick() {
        assertThrows(IllegalArgumentException.class, () -> ScheduleProfile.builder()
                .profession(VillagerProfessionKey.FARMER)
                .defaultWakeTick(-1)
                .workStartTick(1_000)
                .workEndTick(8_000)
                .defaultSleepTick(14_000)
                .scheduleDescription("invalid")
                .build());
    }

    @Test
    void builder_rejectsWrappedDayTick() {
        assertThrows(IllegalArgumentException.class, () -> ScheduleProfile.builder()
                .profession(VillagerProfessionKey.FARMER)
                .defaultWakeTick(24_000)
                .workStartTick(1_000)
                .workEndTick(8_000)
                .defaultSleepTick(14_000)
                .scheduleDescription("invalid")
                .build());
    }


    @Test
    void nominalWake_matchesTheDefaultWakeTickOnAWorkDay_forEveryDefaultProfile() {
        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            // Act
            TimeOfDay nominalWake = profile.nominalWake(PlanDayType.WORK_DAY);

            // Assert
            assertEquals(profile.defaultWakeTick(), nominalWake.getMinecraftTick());
        }
    }

    @Test
    void nominalWake_isLaterOnARestDayThanOnAWorkDay_forEveryDefaultProfile() {
        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            // Act
            TimeOfDay workDayWake = profile.nominalWake(PlanDayType.WORK_DAY);
            TimeOfDay restDayWake = profile.nominalWake(PlanDayType.REST_DAY);

            // Assert
            assertTrue(CivilTimeOfDay.of(restDayWake).isAfter(CivilTimeOfDay.of(workDayWake)));
        }
    }

    @Test
    void nominalBedtime_matchesTheDefaultSleepTick_forEveryDefaultProfile() {
        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            // Act
            TimeOfDay nominalBedtime = profile.nominalBedtime();

            // Assert
            assertEquals(profile.defaultSleepTick(), nominalBedtime.getMinecraftTick());
        }
    }

    @Test
    void nominalBedtime_rejectsADefaultSleepTickBetweenHalfHours() {
        // Arrange
        ScheduleProfile offGridProfile = ScheduleProfile.builder()
                .profession(VillagerProfessionKey.FARMER)
                .defaultWakeTick(1_000)
                .workStartTick(2_000)
                .workEndTick(8_000)
                .defaultSleepTick(13_200)
                .scheduleDescription("off grid")
                .build();

        // Act, Assert
        assertThrows(IllegalArgumentException.class, offGridProfile::nominalBedtime);
    }

    private static void assertValidTick(int tick) {
        assertTrue(tick >= 0 && tick < TimeOfDay.TICKS_PER_DAY);
    }

}
