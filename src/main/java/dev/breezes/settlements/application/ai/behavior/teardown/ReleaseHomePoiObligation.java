package dev.breezes.settlements.application.ai.behavior.teardown;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.DebugPackets;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

import javax.annotation.Nonnull;

/**
 * Releases a bed reservation that was never handed to a child. The claim must be transferred or released in the same
 * tick because a save could otherwise leave the ticket held until the bed is broken, with no record to release it.
 */
public record ReleaseHomePoiObligation(BlockPos bedPos) implements TeardownObligation {

    @Override
    public BlockPos targetPos() {
        return this.bedPos;
    }

    @Override
    public boolean stillValid(@Nonnull ServerLevel level) {
        if (!level.isLoaded(this.bedPos)) {
            return false;
        }
        // Removing the home point of interest also removes its ticket
        return level.getPoiManager().exists(this.bedPos, holder -> holder.is(PoiTypes.HOME));
    }

    @Override
    public void discharge(@Nonnull ServerLevel level) {
        level.getPoiManager().release(this.bedPos);
        DebugPackets.sendPoiTicketCountPacket(level, this.bedPos);
    }

    @Override
    public String describe() {
        return "release-home-poi@" + this.bedPos;
    }

}
