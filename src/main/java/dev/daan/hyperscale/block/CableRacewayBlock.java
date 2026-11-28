package dev.daan.hyperscale.block;

import java.util.EnumMap;
import java.util.Map;

import dev.daan.hyperscale.Hyperscale;
import dev.daan.hyperscale.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.neoforged.neoforge.capabilities.Capabilities;

public class CableRacewayBlock extends Block implements SimpleWaterloggedBlock {
    public static final EnumProperty<CableConnection> NORTH = EnumProperty.create("north", CableConnection.class);
    public static final EnumProperty<CableConnection> EAST = EnumProperty.create("east", CableConnection.class);
    public static final EnumProperty<CableConnection> SOUTH = EnumProperty.create("south", CableConnection.class);
    public static final EnumProperty<CableConnection> WEST = EnumProperty.create("west", CableConnection.class);
    public static final EnumProperty<CableConnection> UP = EnumProperty.create("up", CableConnection.class);
    public static final EnumProperty<CableConnection> DOWN = EnumProperty.create("down", CableConnection.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public static final Map<Direction, EnumProperty<CableConnection>> PROPERTY_BY_DIRECTION = createPropertyMap();

    private static final VoxelShape CORE_SHAPE = Block.box(5.0, 5.0, 5.0, 11.0, 11.0, 11.0);
    private static final Map<Direction, VoxelShape> ARM_SHAPES = createArmShapes();
    private static final Map<Direction, VoxelShape> COUPLER_SHAPES = createCouplerShapes();
    private static final VoxelShape[] SHAPE_CACHE = new VoxelShape[729];

    public CableRacewayBlock(Properties properties) {
        super(properties.noOcclusion());
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, CableConnection.NONE)
                .setValue(EAST, CableConnection.NONE)
                .setValue(SOUTH, CableConnection.NONE)
                .setValue(WEST, CableConnection.NONE)
                .setValue(UP, CableConnection.NONE)
                .setValue(DOWN, CableConnection.NONE)
                .setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        FluidState fluidState = level.getFluidState(pos);
        BlockState state = this.defaultBlockState().setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER);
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
        CableConnection connection = getConnection(level, neighborPos, direction, neighborState);
        return state.setValue(PROPERTY_BY_DIRECTION.get(direction), connection);
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            BlockPos neighborPos,
            boolean movedByPiston
    ) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) {
            BlockState updated = updateConnections(level, pos, state);
            if (updated != state) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int index = shapeIndex(state);
        VoxelShape cached = SHAPE_CACHE[index];
        if (cached != null) {
            return cached;
        }
        VoxelShape shape = CORE_SHAPE;
        for (Direction direction : Direction.values()) {
            CableConnection connection = state.getValue(PROPERTY_BY_DIRECTION.get(direction));
            if (connection == CableConnection.CABLE) {
                shape = Shapes.or(shape, ARM_SHAPES.get(direction));
            } else if (connection == CableConnection.MACHINE) {
                shape = Shapes.or(shape, ARM_SHAPES.get(direction), COUPLER_SHAPES.get(direction));
            }
        }
        SHAPE_CACHE[index] = shape;
        return shape;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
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
        for (Direction direction : Direction.values()) {
            BlockPos neighborPos = pos.relative(direction);
            BlockState neighborState = level.getBlockState(neighborPos);
            CableConnection connection = getConnection(level, neighborPos, direction, neighborState);
            result = result.setValue(PROPERTY_BY_DIRECTION.get(direction), connection);
        }
        return result;
    }

    private static CableConnection getConnection(
            LevelAccessor level,
            BlockPos neighborPos,
            Direction direction,
            BlockState neighborState
    ) {
        if (neighborState.isAir()) {
            return CableConnection.NONE;
        }
        if (neighborState.getBlock() instanceof CableRacewayBlock
                || neighborState.getBlock() instanceof CableBlock) {
            return CableConnection.CABLE;
        }
        if (isConnectableMachine(level, neighborPos, direction, neighborState)) {
            return CableConnection.MACHINE;
        }
        return CableConnection.NONE;
    }

    private static boolean isConnectableMachine(
            LevelAccessor level,
            BlockPos neighborPos,
            Direction directionFromRaceway,
            BlockState neighborState
    ) {
        if (neighborState.is(ModBlocks.RECORDER_CASING.get())
                || neighborState.is(ModBlocks.RIM_BLOCK.get())
                || neighborState.is(ModBlocks.CONTAINMENT_GLASS.get())) {
            return false;
        }
        if (Hyperscale.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(neighborState.getBlock()).getNamespace())) {
            return true;
        }
        if (level instanceof Level realLevel) {
            Direction sideOnNeighbor = directionFromRaceway.getOpposite();
            if (realLevel.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, sideOnNeighbor) != null) {
                return true;
            }
            if (realLevel.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, sideOnNeighbor) != null) {
                return true;
            }
            if (realLevel.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, sideOnNeighbor) != null) {
                return true;
            }
        }
        return false;
    }

    private static int shapeIndex(BlockState state) {
        int index = state.getValue(NORTH).ordinal();
        index = index * 3 + state.getValue(EAST).ordinal();
        index = index * 3 + state.getValue(SOUTH).ordinal();
        index = index * 3 + state.getValue(WEST).ordinal();
        index = index * 3 + state.getValue(UP).ordinal();
        index = index * 3 + state.getValue(DOWN).ordinal();
        return index;
    }

    private static Map<Direction, EnumProperty<CableConnection>> createPropertyMap() {
        Map<Direction, EnumProperty<CableConnection>> map = new EnumMap<>(Direction.class);
        map.put(Direction.NORTH, NORTH);
        map.put(Direction.EAST, EAST);
        map.put(Direction.SOUTH, SOUTH);
        map.put(Direction.WEST, WEST);
        map.put(Direction.UP, UP);
        map.put(Direction.DOWN, DOWN);
        return map;
    }

    private static Map<Direction, VoxelShape> createArmShapes() {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        map.put(Direction.NORTH, Block.box(5.0, 5.0, 0.0, 11.0, 11.0, 5.0));
        map.put(Direction.SOUTH, Block.box(5.0, 5.0, 11.0, 11.0, 11.0, 16.0));
        map.put(Direction.WEST, Block.box(0.0, 5.0, 5.0, 5.0, 11.0, 11.0));
        map.put(Direction.EAST, Block.box(11.0, 5.0, 5.0, 16.0, 11.0, 11.0));
        map.put(Direction.DOWN, Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0));
        map.put(Direction.UP, Block.box(5.0, 11.0, 5.0, 11.0, 16.0, 11.0));
        return map;
    }

    private static Map<Direction, VoxelShape> createCouplerShapes() {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        map.put(Direction.NORTH, Block.box(4.7, 4.7, 0.0, 11.3, 11.3, 1.0));
        map.put(Direction.SOUTH, Block.box(4.7, 4.7, 15.0, 11.3, 11.3, 16.0));
        map.put(Direction.WEST, Block.box(0.0, 4.7, 4.7, 1.0, 11.3, 11.3));
        map.put(Direction.EAST, Block.box(15.0, 4.7, 4.7, 16.0, 11.3, 11.3));
        map.put(Direction.DOWN, Block.box(4.7, 0.0, 4.7, 11.3, 1.0, 11.3));
        map.put(Direction.UP, Block.box(4.7, 15.0, 4.7, 11.3, 16.0, 11.3));
        return map;
    }
}
