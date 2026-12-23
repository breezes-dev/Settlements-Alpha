package dev.breezes.settlements.infrastructure.minecraft.worldgen;

import dev.breezes.settlements.domain.generation.model.geometry.BlockPosition;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;

import javax.annotation.Nonnull;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BlockPositionConverter {

    public static BlockPos toMinecraft(@Nonnull BlockPosition position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }

    public static BlockPosition fromMinecraft(@Nonnull BlockPos position) {
        return new BlockPosition(position.getX(), position.getY(), position.getZ());
    }

}
