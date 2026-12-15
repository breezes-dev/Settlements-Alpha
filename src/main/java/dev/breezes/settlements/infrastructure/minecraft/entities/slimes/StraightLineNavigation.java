package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Ground navigation that builds a one-node path to the destination without a path search.
 * The mob heads straight at the destination and cannot route around obstacles.
 */
public class StraightLineNavigation extends GroundPathNavigation {

    public StraightLineNavigation(@Nonnull Mob mob, @Nonnull Level level) {
        super(mob, level);
    }

    /**
     * Creates a path to the target nearest the mob's block position, including while the mob is airborne.
     * Keeps an unfinished path and its progress if its destination is among the targets. Returns null if the targets
     * are empty or the mob is below the minimum build height.
     * <p>
     * Leaves the navigation target unset and ignores the search bounds and requested arrival radius. Grounded arrival
     * uses the waypoint tolerance around the destination block's center. The path always claims to reach its
     * destination, since no search checks it, and once a path has been judged stuck, {@link #isStuck()} stays true.
     *
     * @param targets the candidate destination blocks, each non-null
     */
    @Nullable
    @Override
    protected Path createPath(@Nonnull Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
                              float followRange) {
        // Keep requests valid mid-hop so a temporary airborne state cannot interrupt the route
        if (targets.isEmpty() || this.mob.getY() < this.level.getMinBuildHeight()) {
            return null;
        }
        if (this.path != null && !this.path.isDone() && targets.contains(this.path.getTarget())) {
            return this.path;
        }

        BlockPos nearestTarget = null;
        double nearestDistanceSquared = Double.MAX_VALUE;
        for (BlockPos target : targets) {
            double distanceSquared = target.distSqr(this.mob.blockPosition());
            if (distanceSquared < nearestDistanceSquared) {
                nearestTarget = target;
                nearestDistanceSquared = distanceSquared;
            }
        }

        Node destinationNode = new Node(nearestTarget.getX(), nearestTarget.getY(), nearestTarget.getZ());
        destinationNode.type = PathType.WALKABLE;
        // Keep the node list mutable so the path can be adjusted in place
        List<Node> nodes = new ArrayList<>(1);
        nodes.add(destinationNode);

        // Clear the saved timeout so a new visit to a node starts with no time carried over from the previous visit
        this.timeoutCachedNode = Vec3i.ZERO;
        this.timeoutTimer = 0L;
        this.timeoutLimit = 0.0D;

        return new Path(nodes, nearestTarget, true);
    }

}
