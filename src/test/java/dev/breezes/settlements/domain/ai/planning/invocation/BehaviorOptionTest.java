package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BehaviorOptionTest {

    private static final ResourceLocation FIRST_TYPE = ResourceLocation.fromNamespaceAndPath("test", "first_species");
    private static final ResourceLocation SECOND_TYPE = ResourceLocation.fromNamespaceAndPath("test", "second_species");
    private static final ResourceLocation UNADVERTISED_TYPE = ResourceLocation.fromNamespaceAndPath("test", "unadvertised");

    private static final InvocationParameterSchema TARGET_TYPE_SCHEMA =
            new InvocationParameterSchema(Set.of(FIRST_TYPE, SECOND_TYPE));

    @Test
    void findRejection_acceptsInvocationInASupportedUseWithAllowedTargetTypes() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(Set.of(FIRST_TYPE), Set.of(SECOND_TYPE)));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.empty(), rejection);
    }

    @Test
    void findRejection_acceptsInvocationOmittingAnAcceptedParameter() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "", InvocationArguments.NONE);

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.empty(), rejection);
    }

    @Test
    void findRejection_acceptsExclusionOnlyFilter() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(null, Set.of(FIRST_TYPE)));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.empty(), rejection);
    }

    @Test
    void findRejection_acceptsExplicitlyEmptyInclusion() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.AGENDA), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(Set.of(), Set.of()));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.AGENDA);

        // Assert
        assertEquals(Optional.empty(), rejection);
    }

    @Test
    void findRejection_rejectsUseTheOptionDoesNotSupport() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "", InvocationArguments.NONE);

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.AGENDA);

        // Assert
        assertEquals(Optional.of(InvocationRejection.UNSUPPORTED_USE), rejection);
    }

    @Test
    void findRejection_rejectsArgumentForAParameterTheOptionDoesNotAccept() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), InvocationParameterSchema.NONE);
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(null, Set.of(FIRST_TYPE)));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.of(InvocationRejection.UNDECLARED_ARGUMENT), rejection);
    }

    @Test
    void findRejection_rejectsIncludedTargetTypeOutsideTheVocabulary() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(Set.of(FIRST_TYPE, UNADVERTISED_TYPE), Set.of()));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.of(InvocationRejection.UNADVERTISED_TARGET_TYPE), rejection);
    }

    @Test
    void findRejection_rejectsWholeInvocation_whenOnlyAnExcludedTargetTypeIsOutsideTheVocabulary() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.SITUATIONAL), TARGET_TYPE_SCHEMA);
        // An unknown inclusion would hide a missing vocabulary check on exclusions.
        BehaviorInvocation invocation = invoke(new TargetTypeFilter(Set.of(FIRST_TYPE), Set.of(UNADVERTISED_TYPE)));

        // Act
        Optional<InvocationRejection> rejection = option.findRejection(invocation, InvocationUse.SITUATIONAL);

        // Assert
        assertEquals(Optional.of(InvocationRejection.UNADVERTISED_TARGET_TYPE), rejection);
    }

    @Test
    void findRejection_throwsWhenInvocationNamesAnotherBehavior() {
        // Arrange
        BehaviorOption option = optionFor(Set.of(InvocationUse.AGENDA), InvocationParameterSchema.NONE);
        BehaviorInvocation invocation = new BehaviorInvocation(BehaviorKey.FISHING, "", InvocationArguments.NONE);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> option.findRejection(invocation, InvocationUse.AGENDA));
    }

    @Test
    void rejectsAnOptionWithNoSupportedUse() {
        // Arrange
        Set<InvocationUse> noUses = Set.of();

        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> new BehaviorOption(BehaviorKey.PET_ANIMAL, noUses, InvocationParameterSchema.NONE));
    }

    private static BehaviorOption optionFor(Set<InvocationUse> supportedUses, InvocationParameterSchema schema) {
        return new BehaviorOption(BehaviorKey.PET_ANIMAL, supportedUses, schema);
    }

    private static BehaviorInvocation invoke(TargetTypeFilter targetTypeFilter) {
        return new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "", new InvocationArguments(targetTypeFilter));
    }

}
