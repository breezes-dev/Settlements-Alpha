package dev.breezes.settlements.application.ai.behavior.teardown;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nonnull;

/**
 * Discards a temporary entity. Only unsaved entity types are safe because a saved entity could survive a reload with no
 * record of the pending cleanup.
 *
 * @param entity   the entity itself, because a level finds no entity by id while its chunk's entities are still hidden
 * @param spawnPos the entity's position at spawn, even if the entity has since moved
 */
public record DiscardEntityObligation(Entity entity,
                                      BlockPos spawnPos) implements TeardownObligation {

    @Override
    public BlockPos targetPos() {
        return this.spawnPos;
    }

    @Override
    public boolean stillValid(@Nonnull ServerLevel level) {
        return !this.entity.isRemoved();
    }

    @Override
    public void discharge(@Nonnull ServerLevel level) {
        if (this.entity.isRemoved()) {
            return;
        }

        this.entity.discard();
    }

    @Override
    public String describe() {
        return "discard entity " + this.entity.getUUID() + " at " + this.spawnPos.toShortString();
    }

}
