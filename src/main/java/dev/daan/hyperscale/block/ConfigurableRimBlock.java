package dev.daan.hyperscale.block;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

public class ConfigurableRimBlock extends Block {
    public enum RimMode implements StringRepresentable {
        ALL("all", "All Edges"),
        TOP("top", "Top Only"),
        BOTTOM("bottom", "Bottom Only"),
        TOP_BOTTOM("top_bottom", "Top & Bottom"),
        SIDES("sides", "Sides Only"),
        NONE("none", "No Neon");

        private static final RimMode[] VALUES = values();
        private final String serializedName;
        private final String label;

        RimMode(String serializedName, String label) {
            this.serializedName = serializedName;
            this.label = label;
        }

        @Override
        public String getSerializedName() {
            return this.serializedName;
        }

        public String label() {
            return this.label;
        }

        public RimMode next() {
            return VALUES[(this.ordinal() + 1) % VALUES.length];
        }
    }

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final EnumProperty<RimMode> MODE = EnumProperty.create("mode", RimMode.class);
    public static final BooleanProperty CONNECT = BooleanProperty.create("connect");

    private static final Map<Direction, BooleanProperty> PROPERTY_BY_DIRECTION = createPropertyMap();

    public ConfigurableRimBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(EAST, false)
                .setValue(SOUTH, false)
                .setValue(WEST, false)
                .setValue(UP, false)
                .setValue(DOWN, false)
                .setValue(MODE, RimMode.ALL)
                .setValue(CONNECT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, MODE, CONNECT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = this.defaultBlockState();

        // Inherit mode & connect setting when placing against another ConfigurableRimBlock
        BlockPos clickedAgainst = pos.relative(context.getClickedFace().getOpposite());
        BlockState againstState = level.getBlockState(clickedAgainst);
        if (againstState.getBlock() instanceof ConfigurableRimBlock) {
            state = state
                    .setValue(MODE, againstState.getValue(MODE))
                    .setValue(CONNECT, againstState.getValue(CONNECT));
        }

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
        boolean connected = canConnect(state, neighborState);
        return state.setValue(PROPERTY_BY_DIRECTION.get(direction), connected);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!level.isClientSide) {
            BlockState updated;
            if (player.isSecondaryUseActive()) {
                boolean newConnect = !state.getValue(CONNECT);
                updated = updateConnections(level, pos, state.setValue(CONNECT, newConnect));
            } else {
                RimMode newMode = state.getValue(MODE).next();
                updated = state.setValue(MODE, newMode);
            }
            level.setBlock(pos, updated, Block.UPDATE_ALL);

            String connectLabel = updated.getValue(CONNECT) ? "Connected" : "Separated (Keep Seams)";
            player.displayClientMessage(
                    Component.literal("Rim: " + updated.getValue(MODE).label() + " | " + connectLabel),
                    true
            );
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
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
            BlockState neighbor = level.getBlockState(pos.relative(direction));
            result = result.setValue(PROPERTY_BY_DIRECTION.get(direction), canConnect(result, neighbor));
        }
        return result;
    }

    private static boolean canConnect(BlockState self, BlockState neighbor) {
        return self.getValue(CONNECT)
                && neighbor.getBlock() instanceof ConfigurableRimBlock
                && neighbor.getValue(CONNECT);
    }

    private static Map<Direction, BooleanProperty> createPropertyMap() {
        Map<Direction, BooleanProperty> map = new EnumMap<>(Direction.class);
        map.put(Direction.NORTH, NORTH);
        map.put(Direction.EAST, EAST);
        map.put(Direction.SOUTH, SOUTH);
        map.put(Direction.WEST, WEST);
        map.put(Direction.UP, UP);
        map.put(Direction.DOWN, DOWN);
        return map;
    }
}
