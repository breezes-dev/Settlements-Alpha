package dev.breezes.settlements.domain.ai.planning.invocation;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetTypeFilterTest {

    private static final ResourceLocation FIRST_TYPE = ResourceLocation.fromNamespaceAndPath("test", "first_species");
    private static final ResourceLocation SECOND_TYPE = ResourceLocation.fromNamespaceAndPath("test", "second_species");
    private static final ResourceLocation THIRD_TYPE = ResourceLocation.fromNamespaceAndPath("test", "third_species");

    @Test
    void admitsTargetType_refusesTypeThatIsBothIncludedAndExcluded() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(Set.of(FIRST_TYPE, SECOND_TYPE), Set.of(SECOND_TYPE));

        // Act
        boolean admitted = filter.admitsTargetType(SECOND_TYPE);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void admitsTargetType_admitsUnlistedType_whenInclusionIsOmitted() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(null, Set.of(SECOND_TYPE));

        // Act
        boolean admitted = filter.admitsTargetType(THIRD_TYPE);

        // Assert
        assertTrue(admitted);
    }

    @Test
    void admitsTargetType_refusesExcludedType_whenInclusionIsOmitted() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(null, Set.of(SECOND_TYPE));

        // Act
        boolean admitted = filter.admitsTargetType(SECOND_TYPE);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void admitsTargetType_refusesEveryType_whenInclusionIsExplicitlyEmpty() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(Set.of(), Set.of());

        // Act
        boolean admitted = filter.admitsTargetType(FIRST_TYPE);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void admitsTargetType_admitsAnyOneIncludedType() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(Set.of(FIRST_TYPE, SECOND_TYPE), Set.of());

        // Act
        boolean admitted = filter.admitsTargetType(SECOND_TYPE);

        // Assert
        assertTrue(admitted);
    }

    @Test
    void admitsTargetType_refusesTypeOutsideTheInclusion() {
        // Arrange
        TargetTypeFilter filter = new TargetTypeFilter(Set.of(FIRST_TYPE, SECOND_TYPE), Set.of());

        // Act
        boolean admitted = filter.admitsTargetType(THIRD_TYPE);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void admitsTargetType_ignoresLaterEditsToTheSuppliedSets() {
        // Arrange
        Set<ResourceLocation> includedTypes = new HashSet<>(Set.of(FIRST_TYPE));
        Set<ResourceLocation> excludedTypes = new HashSet<>(Set.of(SECOND_TYPE));
        TargetTypeFilter filter = new TargetTypeFilter(includedTypes, excludedTypes);
        includedTypes.add(THIRD_TYPE);
        excludedTypes.add(FIRST_TYPE);

        // Act
        boolean firstTypeAdmitted = filter.admitsTargetType(FIRST_TYPE);
        boolean thirdTypeAdmitted = filter.admitsTargetType(THIRD_TYPE);

        // Assert
        assertTrue(firstTypeAdmitted);
        assertFalse(thirdTypeAdmitted);
    }

}
