package dev.breezes.settlements.infrastructure.rendering.toss;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.toss.packet.TossDestination;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Client-side lifecycle state for a visual item toss from a villager to a destination. A toss to a villager ends in a
 * catch or a missed catch, and a toss to a world point ends when it arrives there.
 */
@ClientSide
final class ItemFlight {

    /**
     * Duration of the missed-catch fade, from the scheduled catch until the flight ends with a puff.
     */
    static final ClockTicks MISSED_CATCH_FADE = ClockTicks.of(4);

    private static final int PUFF_PARTICLE_COUNT = 3;
    private static final double PUFF_PARTICLE_SPREAD = 0.05;
    private static final double PUFF_PARTICLE_SPEED = 0.02;

    private static final double POINT_BOUNDS_HALF_SIZE = 0.5;

    private final int giverEntityId;
    private final TossDestination destination;
    private final ItemStack stack;
    private final int flightTicks;
    private final Vector3d launchPoint = new Vector3d();
    private final Vector3d landingPoint = new Vector3d();

    /**
     * Culling bounds around a world-point destination, or null when the destination is a villager.
     */
    @Nullable
    private final AABB worldPointBounds;

    private boolean launched;
    private boolean missed;
    private long elapsedTicks;

    /**
     * Creates an unlaunched flight.
     *
     * @param stack       a non-empty stack the flight takes ownership of
     * @param flightTicks client ticks from launch to arrival; must be at least 1
     */
    ItemFlight(int giverEntityId, @Nonnull TossDestination destination, @Nonnull ItemStack stack, int flightTicks) {
        this.giverEntityId = giverEntityId;
        this.destination = destination;
        this.stack = stack;
        this.flightTicks = flightTicks;
        this.worldPointBounds = boundsAround(destination);
    }

    @Nullable
    private static AABB boundsAround(@Nonnull TossDestination destination) {
        if (!(destination instanceof TossDestination.WorldPoint(double x, double y, double z))) {
            return null;
        }

        return new AABB(x - POINT_BOUNDS_HALF_SIZE, y - POINT_BOUNDS_HALF_SIZE,
                z - POINT_BOUNDS_HALF_SIZE, x + POINT_BOUNDS_HALF_SIZE,
                y + POINT_BOUNDS_HALF_SIZE, z + POINT_BOUNDS_HALF_SIZE);
    }

    /**
     * Returns the living BaseVillager with the given entity ID in level, or null if none matches.
     */
    @Nullable
    static BaseVillager resolvePresentVillager(@Nonnull ClientLevel level, int entityId) {
        return level.getEntity(entityId) instanceof BaseVillager villager && villager.isAlive() ? villager : null;
    }

    /**
     * Writes the villager's interpolated world position at hand height into destination.
     */
    static void locateHands(@Nonnull BaseVillager villager, float partialTick, @Nonnull Vector3d destination) {
        destination.set(
                Mth.lerp(partialTick, villager.xOld, villager.getX()),
                Mth.lerp(partialTick, villager.yOld, villager.getY()) + villager.getHandHeight(),
                Mth.lerp(partialTick, villager.zOld, villager.getZ()));
    }

    int giverEntityId() {
        return this.giverEntityId;
    }

    /**
     * Returns the living villager that catches the item, or null when the destination is a world point or the villager
     * is absent or dead.
     */
    @Nullable
    BaseVillager resolveReceiver(@Nonnull ClientLevel level) {
        if (!(this.destination instanceof TossDestination.VillagerHands hands)) {
            return null;
        }

        return resolvePresentVillager(level, hands.entityId());
    }

    /**
     * Whether the toss ends at a fixed world point instead of a villager.
     */
    boolean endsAtWorldPoint() {
        return this.destination instanceof TossDestination.WorldPoint;
    }

    /**
     * Returns the culling bounds around the destination, or null when the destination is a villager.
     */
    @Nullable
    AABB worldPointBounds() {
        return this.worldPointBounds;
    }

    /**
     * Whether the giver, and the receiving villager when there is one, are present and alive.
     */
    boolean participantsPresent(@Nonnull ClientLevel level) {
        if (resolvePresentVillager(level, this.giverEntityId) == null) {
            return false;
        }
        return this.endsAtWorldPoint() || this.resolveReceiver(level) != null;
    }

    /**
     * The item in flight. Callers must not modify the stack.
     */
    ItemStack stack() {
        return this.stack;
    }

    /**
     * Client ticks from launch to arrival.
     */
    int flightTicks() {
        return this.flightTicks;
    }

    /**
     * Returns the giver's hand position sampled at launch, in world coordinates.
     * Valid only after launch; callers must not modify the returned vector.
     */
    Vector3d launchPoint() {
        return this.launchPoint;
    }

    /**
     * Returns where the toss ends, in world coordinates: the receiver's hand position sampled at launch, or the world
     * point. Valid only after launch; callers must not modify the returned vector.
     */
    Vector3d landingPoint() {
        return this.landingPoint;
    }

    /**
     * Whether the item has left the giver's hands.
     */
    boolean launched() {
        return this.launched;
    }

    /**
     * Whether the receiver was absent or dead when the catch was due.
     */
    boolean missed() {
        return this.missed;
    }

    /**
     * Client ticks since launch, including the missed-catch fade; zero before launch.
     */
    long elapsedTicks() {
        return this.elapsedTicks;
    }

    /**
     * Advances one client tick, launching on the first call only if the giver and any receiving villager are present
     * and alive. A missed catch delays completion until its puff is spawned. A world-point toss completes on arrival.
     * <p>
     * Call with the same level throughout the flight, and stop calling after this method returns true.
     *
     * @return true when the flight has ended or cannot launch; false while it remains active
     */
    boolean advanceOneTick(@Nonnull ClientLevel level) {
        if (!this.launched) {
            return !this.launch(level);
        }

        this.elapsedTicks++;
        // Check only at arrival so a receiver returning during the fade cannot catch the item retroactively.
        if (this.elapsedTicks == this.flightTicks) {
            if (this.endsAtWorldPoint() || this.resolveReceiver(level) != null) {
                return true;
            }
            this.missed = true;
        }
        if (this.missed && this.elapsedTicks == this.flightTicks + MISSED_CATCH_FADE.getTicks()) {
            this.puffAtLandingPoint(level);
            return true;
        }
        return false;
    }

    /**
     * Launches the flight when the giver and any receiving villager are present and alive.
     *
     * @return whether the flight launched
     */
    private boolean launch(@Nonnull ClientLevel level) {
        BaseVillager giver = resolvePresentVillager(level, this.giverEntityId);
        if (giver == null) {
            return false;
        }

        // Sample at partial tick zero so the hand positions and flight progress share the same time origin.
        locateHands(giver, 0.0F, this.launchPoint);
        switch (this.destination) {
            case TossDestination.VillagerHands hands -> {
                BaseVillager receiver = resolvePresentVillager(level, hands.entityId());
                if (receiver == null) {
                    return false;
                }
                locateHands(receiver, 0.0F, this.landingPoint);
            }
            case TossDestination.WorldPoint point -> this.landingPoint.set(point.x(), point.y(), point.z());
        }
        this.launched = true;
        return true;
    }

    /**
     * Spawns a puff around the landing point.
     */
    private void puffAtLandingPoint(@Nonnull ClientLevel level) {
        RandomSource random = level.getRandom();
        // Randomize each particle's position and velocity to match the spread of a puff broadcast by the server.
        for (int i = 0; i < PUFF_PARTICLE_COUNT; i++) {
            level.addParticle(ParticleTypes.POOF,
                    this.landingPoint.x + random.nextGaussian() * PUFF_PARTICLE_SPREAD,
                    this.landingPoint.y + random.nextGaussian() * PUFF_PARTICLE_SPREAD,
                    this.landingPoint.z + random.nextGaussian() * PUFF_PARTICLE_SPREAD,
                    random.nextGaussian() * PUFF_PARTICLE_SPEED,
                    random.nextGaussian() * PUFF_PARTICLE_SPEED,
                    random.nextGaussian() * PUFF_PARTICLE_SPEED);
        }
    }

}
