package dev.breezes.settlements.infrastructure.minecraft.entities.displays;

import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.displays.models.TransformationMatrix;
import dev.breezes.settlements.infrastructure.minecraft.mixins.BlockDisplayMixin;
import dev.breezes.settlements.infrastructure.minecraft.mixins.DisplayEntityMixin;
import lombok.Builder;
import lombok.Getter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;
import java.util.Optional;

@Getter
public class TransformedBlockDisplay extends TransformedDisplay {

    private BlockState blockState;

    @Builder
    public TransformedBlockDisplay(@Nonnull BlockState blockState, @Nonnull TransformationMatrix transform) {
        super(transform, DisplayType.BLOCK);
        this.blockState = blockState;
    }

    @Override
    protected Display.BlockDisplay createEntity(@Nonnull Location location) {
        Optional<Level> level = location.getLevel();
        if (level.isEmpty()) {
            throw new IllegalStateException("Cannot spawn block display when location has no level!");
        }

        Display.BlockDisplay blockDisplay = new Display.BlockDisplay(EntityRegistry.UNSAVED_BLOCK_DISPLAY.get(), level.get());
        ((BlockDisplayMixin) blockDisplay).invokeSetBlockState(this.blockState);
        // noinspection DataFlowIssue -- since BlockDisplay extends Display this will be fine
        ((DisplayEntityMixin) blockDisplay).invokeSetTransformation(this.transformationMatrix.getMinecraftTransformation());

        location.spawnEntity(blockDisplay);
        return blockDisplay;
    }

    @Override
    public TransformedDisplay cloneWithoutEntity() {
        return new TransformedBlockDisplay(this.blockState, this.transformationMatrix);
    }

    public void setBlockState(@Nonnull BlockState blockState) {
        this.blockState = blockState;
        if (this.displayEntity != null) {
            ((BlockDisplayMixin) this.displayEntity).invokeSetBlockState(blockState);
        }
    }

}
