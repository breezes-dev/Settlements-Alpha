package dev.breezes.settlements.infrastructure.minecraft.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A stone on a plate, carved in place into the figure of a Tuffie. The block state is all there is to it: it has no
 * block entity, no owner, and no item.
 */
public class TuffieCarvingBlock extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<TuffieCarvingStage> STAGE = EnumProperty.create("stage", TuffieCarvingStage.class);

    private static final VoxelShape PLATE = Block.box(1, 0, 1, 15, 2, 15);
    private static final VoxelShape ROUGH_SHAPE = Shapes.or(PLATE, Block.box(1, 2, 1, 15, 16, 15));
    // The figures are wider across their arms than from front to back, so their shapes turn with their facing
    private static final VoxelShape ROUGH_FIGURE_NORTH_SOUTH_SHAPE = Shapes.or(PLATE, Block.box(1, 2, 2.8, 15, 14, 13.2));
    private static final VoxelShape ROUGH_FIGURE_EAST_WEST_SHAPE = Shapes.or(PLATE, Block.box(2.8, 2, 1, 13.2, 14, 15));
    private static final VoxelShape FIGURE_NORTH_SOUTH_SHAPE = Shapes.or(PLATE, Block.box(1.4, 2, 3.2, 14.6, 14, 12.8));
    private static final VoxelShape FIGURE_EAST_WEST_SHAPE = Shapes.or(PLATE, Block.box(3.2, 2, 1.4, 12.8, 14, 14.6));

    public TuffieCarvingBlock(@Nonnull BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(STAGE, TuffieCarvingStage.ROUGH));
    }

    @Override
    protected void createBlockStateDefinition(@Nonnull StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE);
    }

    @Override
    public VoxelShape getShape(@Nonnull BlockState state,
                               @Nonnull BlockGetter level,
                               @Nonnull BlockPos pos,
                               @Nonnull CollisionContext context) {
        boolean facesNorthOrSouth = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        return switch (state.getValue(STAGE)) {
            case ROUGH -> ROUGH_SHAPE;
            case ROUGH_FIGURE -> facesNorthOrSouth ? ROUGH_FIGURE_NORTH_SOUTH_SHAPE : ROUGH_FIGURE_EAST_WEST_SHAPE;
            case FIGURE -> facesNorthOrSouth ? FIGURE_NORTH_SOUTH_SHAPE : FIGURE_EAST_WEST_SHAPE;
        };
    }

    @Override
    public SoundType getSoundType(@Nonnull BlockState state,
                                  @Nonnull LevelReader level,
                                  @Nonnull BlockPos pos,
                                  @Nullable Entity entity) {
        // Both rough stages use raw tuff, so only the finished figure should sound like bricks
        return state.getValue(STAGE) == TuffieCarvingStage.FIGURE ? SoundType.TUFF_BRICKS : SoundType.TUFF;
    }

    /**
     * Mobs walk around the carving, as they do around an anvil.
     */
    @Override
    protected boolean isPathfindable(@Nonnull BlockState state,
                                     @Nonnull PathComputationType pathComputationType) {
        return false;
    }

    @Override
    protected BlockState rotate(@Nonnull BlockState state, @Nonnull Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(@Nonnull BlockState state, @Nonnull Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

}
