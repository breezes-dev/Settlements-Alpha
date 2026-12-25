package dev.breezes.settlements.domain.animation;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nonnull;

/**
 * One animatable channel of a bone: its rotation, translation, or scale, keyed with values of type V.
 * Separately constructed targets with the same id represent the same channel and compare equal.
 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class AnimationTarget<V> {

    /**
     * The globally unique identifier for this channel.
     */
    private final String id;

    private final AnimationBone bone;

    private final AnimationChannelKind kind;

    /**
     * The value this channel holds where nothing animates it.
     */
    private final Vector3fc rest;

    /**
     * Creates the bone's rotation channel, resting at the neutral rotation.
     */
    public static AnimationTarget<Vector3f> rotation(@Nonnull String id, @Nonnull AnimationBone bone) {
        return new AnimationTarget<>(id, bone, AnimationChannelKind.ROTATION,
                neutral(AnimationChannelKind.ROTATION));
    }

    /**
     * Creates the bone's translation channel, resting at the neutral translation.
     */
    public static AnimationTarget<Vec3> translation(@Nonnull String id, @Nonnull AnimationBone bone) {
        return new AnimationTarget<>(id, bone, AnimationChannelKind.TRANSLATION,
                neutral(AnimationChannelKind.TRANSLATION));
    }

    /**
     * Creates the bone's scale channel, resting at the neutral scale.
     */
    public static AnimationTarget<Vector3f> scale(@Nonnull String id, @Nonnull AnimationBone bone) {
        return scale(id, bone, neutral(AnimationChannelKind.SCALE));
    }

    /**
     * Creates the bone's scale channel with its own rest scale.
     * A clip must own a channel that rests at zero to move it, because a factor multiplied onto zero stays zero.
     */
    public static AnimationTarget<Vector3f> scale(@Nonnull String id,
                                                  @Nonnull AnimationBone bone,
                                                  @Nonnull Vector3fc rest) {
        return new AnimationTarget<>(id, bone, AnimationChannelKind.SCALE, new Vector3f(rest));
    }

    private static Vector3fc neutral(@Nonnull AnimationChannelKind kind) {
        return new Vector3f(kind.getNeutral());
    }

    /**
     * Reads one component of a keyed value, X, Y, or Z by axis 0, 1, or 2.
     *
     * @throws IllegalStateException    if the value is neither a Vector3f nor a Vec3
     * @throws IllegalArgumentException if the value is a vector and the axis is outside [0, 2]
     */
    float component(@Nonnull V value, int axis) {
        if (value instanceof Vector3f vector) {
            return switch (axis) {
                case 0 -> vector.x();
                case 1 -> vector.y();
                case 2 -> vector.z();
                default -> throw new IllegalArgumentException("Axis must be 0, 1, or 2, not " + axis);
            };
        }
        if (value instanceof Vec3 vector) {
            return switch (axis) {
                case 0 -> (float) vector.x;
                case 1 -> (float) vector.y;
                case 2 -> (float) vector.z;
                default -> throw new IllegalArgumentException("Axis must be 0, 1, or 2, not " + axis);
            };
        }
        throw new IllegalStateException("Target %s holds no vector components".formatted(this.id));
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof AnimationTarget<?> other)) {
            return false;
        }
        return this.id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return this.id.hashCode();
    }

}
