package dev.breezes.settlements.infrastructure.minecraft.entities.golems;

import net.minecraft.world.entity.ai.goal.Goal;

import javax.annotation.Nonnull;
import java.util.EnumSet;

/**
 * A goal that holds a toppled tuffie in place for as long as it is down. It outranks every goal that moves, turns, or
 * jumps the tuffie, and it changes no body state.
 */
class TuffieHoldWhileDownGoal extends Goal {

    private final Tuffie tuffie;

    TuffieHoldWhileDownGoal(@Nonnull Tuffie tuffie) {
        this.tuffie = tuffie;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return this.tuffie.getBodyState().isDown();
    }

    @Override
    public void start() {
        this.tuffie.getNavigation().stop();
    }

}
