package dev.breezes.settlements.domain.animation;

import dev.breezes.settlements.domain.presentation.ArmConfiguration;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import dev.breezes.settlements.shared.util.RotationUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CarveAnimations {

    public static final int STRIKE_DURATION_TICKS = 20;

    /**
     * The tick within each strike when the hammer meets the chisel.
     */
    public static final int STRIKE_IMPACT_TICK = 13;

    public static KeyframeAnimation carve() {
        return KeyframeAnimation.fromTracks()
                .id(ResourceLocationUtil.mod("animation/carve/work_stone"))
                .durationTicks(STRIKE_DURATION_TICKS)
                .loopMode(LoopMode.LOOP)
                .blendInTicks(4)
                .blendOutTicks(4)
                .owns(VillagerAnimationRig.HEAD_ROTATION)
                .owns(VillagerAnimationRig.LEG_ROTATION)
                .arms(ArmConfiguration.BOTH_STRAIGHT)
                // Keep both arms low and turned inward so the hammer meets the chisel in front of the body
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.ARM_STRAIGHT_LEFT_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(-58.0f, 20.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(12, RotationUtil.degrees(-60.0f, 20.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(20, RotationUtil.degrees(-58.0f, 20.0f, 0.0f), Easing.CUBIC)
                        ))
                        .build())
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.ARM_STRAIGHT_RIGHT_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(-53.0f, -45.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(8, RotationUtil.degrees(-133.0f, -25.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(STRIKE_IMPACT_TICK, RotationUtil.degrees(-53.0f, -45.0f, 0.0f), Easing.CUBIC)
                        ))
                        .build())
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.HEAD_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(0.55f, -0.94f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(1, RotationUtil.degrees(0.39f, -0.45f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(2, RotationUtil.degrees(0.0f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(3, RotationUtil.degrees(-0.59f, 0.38f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(6, RotationUtil.degrees(-4.78f, 2.28f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(7, RotationUtil.degrees(-5.83f, 2.67f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(8, RotationUtil.degrees(-6.7f, 2.94f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(9, RotationUtil.degrees(-7.5f, 3.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(10, RotationUtil.degrees(-6.84f, 2.28f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(11, RotationUtil.degrees(-5.22f, 0.96f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(12, RotationUtil.degrees(-3.18f, -0.6f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(13, RotationUtil.degrees(-1.26f, -2.04f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(14, RotationUtil.degrees(0.56f, -3.56f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(15, RotationUtil.degrees(0.28f, -3.44f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(16, RotationUtil.degrees(0.0f, -3.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(18, RotationUtil.degrees(0.22f, -2.36f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(19, RotationUtil.degrees(0.52f, -1.44f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(20, RotationUtil.degrees(0.55f, -0.94f, 0.0f), Easing.LINEAR)
                        ))
                        .build())
                // Leave the intervening ticks unkeyed to preserve straight segments between nose poses
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.NOSE_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(-6.15f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(2, RotationUtil.degrees(-2.78f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(3, RotationUtil.degrees(-1.25f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(7, RotationUtil.degrees(3.66f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(8, RotationUtil.degrees(4.42f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(9, RotationUtil.degrees(5.33f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(10, RotationUtil.degrees(5.35f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(11, RotationUtil.degrees(5.0f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(12, RotationUtil.degrees(3.04f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(13, RotationUtil.degrees(-0.28f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(14, RotationUtil.degrees(-7.64f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(15, RotationUtil.degrees(-10.0f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(16, RotationUtil.degrees(-11.48f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(17, RotationUtil.degrees(-11.3f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(18, RotationUtil.degrees(-10.0f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(19, RotationUtil.degrees(-7.73f, 0.0f, 0.0f), Easing.LINEAR),
                                new Keyframe<>(20, RotationUtil.degrees(-6.15f, 0.0f, 0.0f), Easing.LINEAR)
                        ))
                        .build())
                // The arms alone cannot reach below hip height on the next block, so lean farther than at an anvil
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.BODY_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(30.0f, 0.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(8, RotationUtil.degrees(25.0f, 5.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(12, RotationUtil.degrees(30.0f, -5.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(14, RotationUtil.degrees(30.0f, -5.0f, 0.0f), Easing.CUBIC),
                                new Keyframe<>(20, RotationUtil.degrees(30.0f, 0.0f, 0.0f), Easing.CUBIC)
                        ))
                        .build())
                // The first neutral pose holds until the late furrow, so earlier brow keys are unnecessary
                .track(AnimationTrack.<Vec3>builder()
                        .target(AnimationTargets.MONOBROW_TRANSLATION)
                        .keyframes(List.of(
                                new Keyframe<>(13, Vec3.ZERO, Easing.CUBIC),
                                new Keyframe<>(14, new Vec3(0.0, -0.3, 0.0), Easing.CUBIC),
                                new Keyframe<>(20, Vec3.ZERO, Easing.CUBIC)
                        ))
                        .build())
                // A single key per track holds the squint and wide stance throughout the swing
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.EYEBALL_LEFT_SCALE)
                        .keyframes(List.of(
                                new Keyframe<>(0, new Vector3f(1.0f, 0.6f, 1.0f), Easing.LINEAR)
                        ))
                        .build())
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.EYEBALL_RIGHT_SCALE)
                        .keyframes(List.of(
                                new Keyframe<>(0, new Vector3f(1.0f, 0.6f, 1.0f), Easing.LINEAR)
                        ))
                        .build())
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.LEG_LEFT_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(0.0f, -7.5f, 0.0f), Easing.LINEAR)
                        ))
                        .build())
                .track(AnimationTrack.<Vector3f>builder()
                        .target(AnimationTargets.LEG_RIGHT_ROTATION)
                        .keyframes(List.of(
                                new Keyframe<>(0, RotationUtil.degrees(0.0f, 7.5f, 0.0f), Easing.LINEAR)
                        ))
                        .build())
                .build();
    }

}
