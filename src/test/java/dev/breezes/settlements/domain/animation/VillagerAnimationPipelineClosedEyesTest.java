package dev.breezes.settlements.domain.animation;

import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.animation.VillagerAnimationObservations.ObservationBuilder;
import dev.breezes.settlements.domain.presentation.ItemCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that a closed eyelid covers the whole eye the pipeline resolves, whichever slot widened or moved the eye,
 * and that an open eye shows no eyelid.
 */
class VillagerAnimationPipelineClosedEyesTest {

    private static final float TOLERANCE = 1.0E-5F;
    private static final int Y = 1;
    private static final long RANDOM_SEED = 7L;
    private static final long FIRST_AGE_TICKS = 1_000L;
    private static final long FIRST_BLINK_WINDOW_TICKS = AmbientBlink.MIN_DELAY_TICKS + AmbientBlink.DELAY_RANGE_TICKS
            + AmbientAnimations.BLINK_DURATION_TICKS + 1L;

    private static final AnimationLibrary ANIMATION_LIBRARY = InMemoryAnimationLibrary.builder()
            .animations(Map.of(
                    AnimationKey.of(AnimationArchetype.SLEEP, ItemCategory.GENERIC), SleepingAnimations.sleeping()))
            .build();

    private static final IdleAnimationLibrary IDLE_LIBRARY = InMemoryIdleAnimationLibrary.builder()
            .idleAnimations(List.of())
            .build();

    private static final AmbientAnimationLibrary AMBIENT_LIBRARY = InMemoryAmbientAnimationLibrary.builder()
            .breathingCycle(AmbientAnimations.breathingCycle())
            .blink(AmbientAnimations.blink())
            .browMotions(List.of())
            .build();

    private static final LocomotionAnimationLibrary LOCOMOTION_LIBRARY = InMemoryLocomotionAnimationLibrary.builder()
            .standingPose(LocomotionAnimations.standingPose())
            .animations(Map.of(
                    NavigationType.STROLL, LocomotionAnimations.stroll(),
                    NavigationType.WALK, LocomotionAnimations.walk(),
                    NavigationType.RUN, LocomotionAnimations.run(),
                    NavigationType.SPRINT, LocomotionAnimations.sprint()))
            .build();

    @ParameterizedTest
    @ValueSource(floats = {-90.0F, 0.0F, 90.0F})
    void blink_coversTheWholeEye_standing_whateverTheHeadsPitch(float headPitchDegrees) {
        // Act, Assert: a pupil raised by an upward look would stand above the closed lid
        assertBlinkCoversTheEyes(observation -> observation.headPitchDegrees(headPitchDegrees));
    }

    @ParameterizedTest
    @EnumSource(NavigationType.class)
    void blink_coversTheWholeEye_inEveryGait_lookingUp(NavigationType gait) {
        // Act, Assert
        assertBlinkCoversTheEyes(observation -> inGait(observation, gait).headPitchDegrees(-90.0F));
    }

    @ParameterizedTest
    @EnumSource(NavigationType.class)
    void openEyes_showNoEyelid_inEveryGait(NavigationType gait) {
        // Arrange
        VillagerAnimationPipeline pipeline = pipeline();
        VillagerAnimationSnapshot snapshot = new VillagerAnimationSnapshot();

        for (long age = FIRST_AGE_TICKS; age < FIRST_AGE_TICKS + AmbientBlink.MIN_DELAY_TICKS; age++) {
            // Act: no blink can start this early
            pipeline.advance(inGait(observation().ageTicks(age), gait).build(), snapshot);

            // Assert: a lid resting at any height would show below a raised brow
            for (VillagerEye eye : VillagerEye.values()) {
                assertEquals(0.0F, eyelidHeight(snapshot, eye), 0.0F, eye + " eye at age " + age);
            }
        }
    }

    @Test
    void sleep_keepsTheWholeEyeCovered() {
        // Arrange
        VillagerAnimationPipeline pipeline = pipeline();
        VillagerAnimationSnapshot snapshot = new VillagerAnimationSnapshot();

        for (long age = FIRST_AGE_TICKS; age <= FIRST_AGE_TICKS + SleepingAnimations.SLEEP_DURATION_TICKS; age++) {
            // Act
            pipeline.advance(observation().ageTicks(age).sleeping(true).build(), snapshot);

            // Assert
            assertEyesCovered(snapshot, "asleep at age " + age);
        }
    }

    /**
     * Plays the villager's first blink under the given observations and checks the eyes where its lids are tallest.
     */
    private static void assertBlinkCoversTheEyes(UnaryOperator<ObservationBuilder> change) {
        // Arrange
        VillagerAnimationPipeline pipeline = pipeline();
        VillagerAnimationSnapshot snapshot = new VillagerAnimationSnapshot();
        VillagerAnimationSnapshot mostClosed = new VillagerAnimationSnapshot();
        long mostClosedAge = FIRST_AGE_TICKS;

        // Act
        for (long age = FIRST_AGE_TICKS; age <= FIRST_AGE_TICKS + FIRST_BLINK_WINDOW_TICKS; age++) {
            pipeline.advance(change.apply(observation().ageTicks(age)).build(), snapshot);
            if (age == FIRST_AGE_TICKS
                    || eyelidHeight(snapshot, VillagerEye.LEFT) > eyelidHeight(mostClosed, VillagerEye.LEFT)) {
                mostClosedAge = age;
                VillagerAnimationSnapshot spare = mostClosed;
                mostClosed = snapshot;
                snapshot = spare;
            }
        }

        // Assert
        assertEyesCovered(mostClosed, "blinking at age " + mostClosedAge);
    }

    /**
     * The eyelid's height as a share of its full height.
     */
    private static float eyelidHeight(VillagerAnimationSnapshot snapshot, VillagerEye eye) {
        return snapshot.getPose().get(VillagerAnimationRig.RIG.indexOf(eye == VillagerEye.LEFT
                ? AnimationTargets.EYELID_LEFT_SCALE : AnimationTargets.EYELID_RIGHT_SCALE), Y);
    }

    private static void assertEyesCovered(VillagerAnimationSnapshot snapshot, String when) {
        for (VillagerEye eye : VillagerEye.values()) {
            // The white, the pupil, and the lid all ride the eyeball, so its own scale and translation cancel out. The
            // lid's box is the white's own size, grown by the overlap on each side, and unrolls from the white's top
            // edge.
            float height = eyelidHeight(snapshot, eye);
            float lidTopY = -VillagerEye.WHITE_HALF_HEIGHT - height * VillagerEye.EYELID_OVERLAP;
            float lidBottomY = -VillagerEye.WHITE_HALF_HEIGHT
                    + height * (2.0F * VillagerEye.WHITE_HALF_HEIGHT + VillagerEye.EYELID_OVERLAP);
            PupilEdges pupil = PupilEdges.of(snapshot.getPose(), eye);
            float eyeTopY = Math.min(pupil.topY(), -VillagerEye.WHITE_HALF_HEIGHT);
            float eyeBottomY = Math.max(pupil.bottomY(), VillagerEye.WHITE_HALF_HEIGHT);

            assertTrue(lidTopY <= eyeTopY + TOLERANCE, "%s eye %s shows above its lid, from %s to %s"
                    .formatted(eye, when, eyeTopY, lidTopY));
            assertTrue(lidBottomY >= eyeBottomY - TOLERANCE, "%s eye %s shows below its lid, from %s to %s"
                    .formatted(eye, when, lidBottomY, eyeBottomY));
        }
    }

    private static ObservationBuilder inGait(ObservationBuilder observation, NavigationType gait) {
        return observation
                .navigationType(gait)
                .limbSwingAmount(VillagerAnimationPipeline.FULL_WEIGHT_LIMB_SWING_AMOUNT);
    }

    private static VillagerAnimationPipeline pipeline() {
        BakedAnimationRegistry registry = BakedAnimationRegistry.forVillager(ANIMATION_LIBRARY, IDLE_LIBRARY,
                AMBIENT_LIBRARY, LOCOMOTION_LIBRARY);
        return new VillagerAnimationPipeline(ANIMATION_LIBRARY, IDLE_LIBRARY, AMBIENT_LIBRARY, LOCOMOTION_LIBRARY,
                registry, new UmbrellaAnimator(0), new LanternAnimator(0), new Random(RANDOM_SEED));
    }

    /**
     * An awake, contented villager standing still with no action and looking straight ahead.
     */
    private static ObservationBuilder observation() {
        return VillagerAnimationObservations.observation()
                .navigationType(NavigationType.STROLL)
                .motionArchetype(AnimationArchetype.NONE)
                .selectionContext(AnimationSelectionContext.generic());
    }

}
