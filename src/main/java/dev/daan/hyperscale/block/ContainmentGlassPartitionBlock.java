package dev.daan.hyperscale.block;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ContainmentGlassPartitionBlock extends Block implements SimpleWaterloggedBlock {
    public enum PaneConnection implements StringRepresentable {
        NONE("none"),
        PANE("pane"),
        WALL("wall");

        private final String serializedName;

        PaneConnection(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return this.serializedName;
        }
    }

    public static final EnumProperty<PaneConnection> NORTH = EnumProperty.create("north", PaneConnection.class);
    public static final EnumProperty<PaneConnection> EAST = EnumProperty.create("east", PaneConnection.class);
    public static final EnumProperty<PaneConnection> SOUTH = EnumProperty.create("south", PaneConnection.class);
    public static final EnumProperty<PaneConnection> WEST = EnumProperty.create("west", PaneConnection.class);
    public static final BooleanProperty TOP_FRAME = BooleanProperty.create("top_frame");
    public static final BooleanProperty BOTTOM_FRAME = BooleanProperty.create("bottom_frame");
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final Map<Direction, EnumProperty<PaneConnection>> HORIZONTAL_PROPERTIES = createPropertyMap();

    private static final VoxelShape POST_SHAPE = Block.box(7.0, 0.0, 7.0, 9.0, 16.0, 9.0);
    private static final VoxelShape NORTH_SHAPE = Block.box(7.0, 0.0, 0.0, 9.0, 16.0, 8.0);
    private static final VoxelShape SOUTH_SHAPE = Block.box(7.0, 0.0, 8.0, 9.0, 16.0, 16.0);
    private static final VoxelShape WEST_SHAPE = Block.box(0.0, 0.0, 7.0, 8.0, 16.0, 9.0);
    private static final VoxelShape EAST_SHAPE = Block.box(8.0, 0.0, 7.0, 16.0, 16.0, 9.0);
    private static final VoxelShape[] SHAPE_CACHE = new VoxelShape[16];

    public ContainmentGlassPartitionBlock(Properties properties) {
        super(properties.noOcclusion());
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, PaneConnection.NONE)
                .setValue(EAST, PaneConnection.NONE)
                .setValue(SOUTH, PaneConnection.NONE)
                .setValue(WEST, PaneConnection.NONE)
                .setValue(TOP_FRAME, false)
                .setValue(BOTTOM_FRAME, false)
                .setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, TOP_FRAME, BOTTOM_FRAME, WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        FluidState fluid = level.getFluidState(pos);
        BlockState state = this.defaultBlockState().setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
        return updateConnections(level, pos, state);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos
    ) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        if (direction.getAxis().isHorizontal()) {
            PaneConnection conn = getHorizontalConnection(level, neighborPos, direction, neighborState);
            return state.setValue(HORIZONTAL_PROPERTIES.get(direction), conn);
        }
        if (direction == Direction.UP) {
            return state.setValue(TOP_FRAME, hasVerticalFrame(level, neighborPos, Direction.DOWN, neighborState));
        }
        return state.setValue(BOTTOM_FRAME, hasVerticalFrame(level, neighborPos, Direction.UP, neighborState));
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = (state.getValue(NORTH) != PaneConnection.NONE ? 1 : 0)
                | (state.getValue(EAST) != PaneConnection.NONE ? 2 : 0)
                | (state.getValue(SOUTH) != PaneConnection.NONE ? 4 : 0)
                | (state.getValue(WEST) != PaneConnection.NONE ? 8 : 0);
        VoxelShape cached = SHAPE_CACHE[mask];
        if (cached != null) {
            return cached;
        }
        VoxelShape shape = POST_SHAPE;
        if ((mask & 1) != 0) shape = Shapes.or(shape, NORTH_SHAPE);
        if ((mask & 2) != 0) shape = Shapes.or(shape, EAST_SHAPE);
        if ((mask & 4) != 0) shape = Shapes.or(shape, SOUTH_SHAPE);
        if ((mask & 8) != 0) shape = Shapes.or(shape, WEST_SHAPE);
        SHAPE_CACHE[mask] = shape;
        return shape;
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        if (adjacentBlockState.is(this)) {
            if (!side.getAxis().isHorizontal()) {
                return true;
            }
            if (state.getValue(HORIZONTAL_PROPERTIES.get(side)) == PaneConnection.PANE
                    && adjacentBlockState.getValue(HORIZONTAL_PROPERTIES.get(side.getOpposite())) == PaneConnection.PANE) {
                return true;
            }
        }
        return super.skipRendering(state, adjacentBlockState, side);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return switch (rotation) {
            case CLOCKWISE_180 -> state
                    .setValue(NORTH, state.getValue(SOUTH))
                    .setValue(EAST, state.getValue(WEST))
                    .setValue(SOUTH, state.getValue(NORTH))
                    .setValue(WEST, state.getValue(EAST));
            case COUNTERCLOCKWISE_90 -> state
                    .setValue(NORTH, state.getValue(EAST))
                    .setValue(EAST, state.getValue(SOUTH))
                    .setValue(SOUTH, state.getValue(WEST))
                    .setValue(WEST, state.getValue(NORTH));
            case CLOCKWISE_90 -> state
                    .setValue(NORTH, state.getValue(WEST))
                    .setValue(EAST, state.getValue(NORTH))
                    .setValue(SOUTH, state.getValue(EAST))
                    .setValue(WEST, state.getValue(SOUTH));
            default -> state;
        };
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return switch (mirror) {
            case LEFT_RIGHT -> state
                    .setValue(NORTH, state.getValue(SOUTH))
                    .setValue(SOUTH, state.getValue(NORTH));
            case FRONT_BACK -> state
                    .setValue(EAST, state.getValue(WEST))
                    .setValue(WEST, state.getValue(EAST));
            default -> super.mirror(state, mirror);
        };
    }

    private static BlockState updateConnections(LevelAccessor level, BlockPos pos, BlockState state) {
        BlockState result = state;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos neighborPos = pos.relative(dir);
            BlockState neighborState = level.getBlockState(neighborPos);
            result = result.setValue(HORIZONTAL_PROPERTIES.get(dir),
                    getHorizontalConnection(level, neighborPos, dir, neighborState));
        }
        BlockPos abovePos = pos.above();
        result = result.setValue(TOP_FRAME,
                hasVerticalFrame(level, abovePos, Direction.DOWN, level.getBlockState(abovePos)));
        BlockPos belowPos = pos.below();
        result = result.setValue(BOTTOM_FRAME,
                hasVerticalFrame(level, belowPos, Direction.UP, level.getBlockState(belowPos)));
        return result;
    }

    private static PaneConnection getHorizontalConnection(
            LevelAccessor level,
            BlockPos neighborPos,
            Direction direction,
            BlockState neighborState
    ) {
        if (neighborState.getBlock() instanceof ContainmentGlassPartitionBlock) {
            return PaneConnection.PANE;
        }
        if (!isExceptionForConnection(neighborState)
                && neighborState.isFaceSturdy(level, neighborPos, direction.getOpposite())) {
            return PaneConnection.WALL;
        }
        return PaneConnection.NONE;
    }

    private static boolean hasVerticalFrame(
            LevelAccessor level,
            BlockPos neighborPos,
            Direction supportFace,
            BlockState neighborState
    ) {
        if (neighborState.getBlock() instanceof ContainmentGlassPartitionBlock) {
            return false;
        }
        return neighborState.isFaceSturdy(level, neighborPos, supportFace);
    }

    private static Map<Direction, EnumProperty<PaneConnection>> createPropertyMap() {
        Map<Direction, EnumProperty<PaneConnection>> map = new EnumMap<>(Direction.class);
        map.put(Direction.NORTH, NORTH);
        map.put(Direction.EAST, EAST);
        map.put(Direction.SOUTH, SOUTH);
        map.put(Direction.WEST, WEST);
        return map;
    }
}
