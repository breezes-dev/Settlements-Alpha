package dev.breezes.settlements.infrastructure.minecraft.entities.cats.goals;

import dev.breezes.settlements.infrastructure.minecraft.entities.cats.SettlementsCat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.EnumSet;

/**
 * Keeps a cat annoyed by petting away from whoever annoyed it, until it calms down. The cat sprints off while they are
 * near, and otherwise stays where it is.
 */
public class CatRunAwayWhenAnnoyedGoal extends Goal {

    private final SettlementsCat cat;

    public CatRunAwayWhenAnnoyedGoal(@Nonnull SettlementsCat cat) {
        this.cat = cat;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return this.cat.isAnnoyedByPetting();
    }

    @Override
    public void start() {
        this.runAwayIfNear();
    }

    @Override
    public void tick() {
        if (this.cat.getNavigation().isDone()) {
            this.runAwayIfNear();
        }
    }

    @Override
    public void stop() {
        this.cat.getNavigation().stop();
    }

    private void runAwayIfNear() {
        Entity annoyedBy = this.cat.level().getEntity(this.cat.getAnnoyedByEntityId());
        if (annoyedBy == null || !this.cat.closerThan(annoyedBy, 6.0D)) {
            return;
        }

        Vec3 destination = DefaultRandomPos.getPosAway(this.cat, 8, 7, annoyedBy.position());
        if (destination == null) {
            return;
        }

        // Vanilla shows the cat sprinting only at exactly this speed
        this.cat.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.33D);
    }

}
