package dev.breezes.settlements.domain.ai.schedule;

import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.WorkIntensity;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RestDayPolicyTest {

    @Test
    void defaultPolicies_existForKeyProfessions() {
        assertEquals(VillagerProfessionKey.FARMER, RestDayPolicy.defaultFor(VillagerProfessionKey.FARMER).profession());
        assertEquals(VillagerProfessionKey.BUTCHER, RestDayPolicy.defaultFor(VillagerProfessionKey.BUTCHER).profession());
        assertEquals(VillagerProfessionKey.LIBRARIAN, RestDayPolicy.defaultFor(VillagerProfessionKey.LIBRARIAN).profession());
        assertEquals(VillagerProfessionKey.FISHERMAN, RestDayPolicy.defaultFor(VillagerProfessionKey.FISHERMAN).profession());
        assertEquals(VillagerProfessionKey.MASON, RestDayPolicy.defaultFor(VillagerProfessionKey.MASON).profession());
        assertEquals(VillagerProfessionKey.SHEPHERD, RestDayPolicy.defaultFor(VillagerProfessionKey.SHEPHERD).profession());
        assertEquals(VillagerProfessionKey.NITWIT, RestDayPolicy.defaultFor(VillagerProfessionKey.NITWIT).profession());
    }

    @Test
    void nitwitHasNoHeavyWorkMultiplier() {
        RestDayPolicy policy = RestDayPolicy.defaultFor(VillagerProfessionKey.NITWIT);

        assertEquals(0.0F, policy.heavyWorkMultiplier(), 0.0001F);
    }

    @Test
    void unspecifiedProfessionUsesReasonableDefaults() {
        VillagerProfessionKey custom = new VillagerProfessionKey(ResourceLocation.fromNamespaceAndPath("othermod", "custom_job"));

        RestDayPolicy policy = RestDayPolicy.defaultFor(custom);

        assertEquals(custom, policy.profession());
        assertEquals(0.1F, policy.heavyWorkMultiplier(), 0.0001F);
        assertEquals(1.5F, policy.socialMultiplier(), 0.0001F);
    }

    @Test
    void multiplierFor_mapsEachCategoryAndWorkIntensityToItsOwnMultiplier() {
        // Arrange — distinct values, so a crossed mapping cannot hide
        RestDayPolicy policy = RestDayPolicy.builder()
                .profession(VillagerProfessionKey.FARMER)
                .heavyWorkMultiplier(0.25F)
                .lightWorkMultiplier(0.5F)
                .socialMultiplier(1.5F)
                .leisureMultiplier(2.5F)
                .build();

        // Act, Assert
        assertEquals(0.25D, policy.multiplierFor(BehaviorCategory.WORK, WorkIntensity.HEAVY));
        assertEquals(0.5D, policy.multiplierFor(BehaviorCategory.WORK, WorkIntensity.LIGHT));
        assertEquals(1.5D, policy.multiplierFor(BehaviorCategory.SOCIAL, WorkIntensity.NONE));
        assertEquals(2.5D, policy.multiplierFor(BehaviorCategory.LEISURE, WorkIntensity.NONE));
    }

    @Test
    void multiplierFor_suppressesWorkWithNoIntensity() {
        // Arrange
        RestDayPolicy policy = RestDayPolicy.defaultFor(VillagerProfessionKey.FARMER);

        // Act, Assert
        assertEquals(0.0D, policy.multiplierFor(BehaviorCategory.WORK, WorkIntensity.NONE));
    }

    @ParameterizedTest
    @EnumSource(WorkIntensity.class)
    void multiplierFor_suppressesCombatWhateverItsIntensity(WorkIntensity intensity) {
        // Arrange
        RestDayPolicy policy = RestDayPolicy.defaultFor(VillagerProfessionKey.FARMER);

        // Act, Assert
        assertEquals(0.0D, policy.multiplierFor(BehaviorCategory.COMBAT, intensity));
    }

}
