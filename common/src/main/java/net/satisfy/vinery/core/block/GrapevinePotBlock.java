package net.satisfy.vinery.core.block;

import com.mojang.serialization.MapCodec;
import net.satisfy.vinery.platform.PlatformHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.satisfy.foundation.registry.FoundationParticles;
import net.satisfy.vinery.core.block.entity.GrapevinePotBlockEntity;
import net.satisfy.vinery.core.block.state.properties.GrapeProperty;
import net.satisfy.vinery.core.item.GrapeItem;
import net.satisfy.vinery.core.registry.GrapeTypeRegistry;
import net.satisfy.vinery.core.registry.ObjectRegistry;
import net.satisfy.vinery.core.registry.SoundEventRegistry;
import net.satisfy.vinery.core.wine.GrapeType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public class GrapevinePotBlock extends BaseEntityBlock {
    public static final MapCodec<GrapevinePotBlock> CODEC = simpleCodec(GrapevinePotBlock::new);

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    private static final Map<Direction, BooleanProperty> CONNECTIONS = Map.of(Direction.NORTH, NORTH, Direction.EAST, EAST, Direction.SOUTH, SOUTH, Direction.WEST, WEST);

    private static final VoxelShape FLOOR = box(0.0, 0.0, 0.0, 16.0, 1.0, 16.0);
    private static final VoxelShape STOMPING_FLOOR = box(0.0, 0.0, 0.0, 16.0, 4.0, 16.0);
    private static final VoxelShape[] SHAPES = new VoxelShape[16];
    private static final VoxelShape[] STOMPING_SHAPES = new VoxelShape[16];

    static {
        for (int mask = 0; mask < 16; mask++) {
            boolean north = (mask & 1) != 0;
            boolean east = (mask & 2) != 0;
            boolean south = (mask & 4) != 0;
            boolean west = (mask & 8) != 0;
            VoxelShape shape = FLOOR;
            if (!north) {
                shape = Shapes.or(shape, box(0.0, 0.0, 0.0, 16.0, 10.0, 1.0));
            }
            if (!east) {
                shape = Shapes.or(shape, box(15.0, 0.0, 0.0, 16.0, 10.0, 16.0));
            }
            if (!south) {
                shape = Shapes.or(shape, box(0.0, 0.0, 15.0, 16.0, 10.0, 16.0));
            }
            if (!west) {
                shape = Shapes.or(shape, box(0.0, 0.0, 0.0, 1.0, 10.0, 16.0));
            }
            SHAPES[mask] = shape.optimize();
            STOMPING_SHAPES[mask] = Shapes.or(shape, STOMPING_FLOOR).optimize();
        }
    }

    public static final int MAX_GRAPES = 6;
    public static final int GRAPES_PER_BOTTLE = 3;
    public static final int FULL_STAGE = 3;
    public static final int MAX_STAGE = 6;
    public static final int HEAVY_ARMOR = 15;

    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, MAX_STAGE);
    public static final IntegerProperty STORAGE = IntegerProperty.create("storage", 0, MAX_GRAPES);
    public static final GrapeProperty GRAPEVINE_TYPE = GrapeProperty.create("type");

    public GrapevinePotBlock(Properties settings) {
        super(settings);
        this.registerDefaultState(this.defaultBlockState().setValue(STAGE, 0).setValue(STORAGE, 0).setValue(GRAPEVINE_TYPE, GrapeTypeRegistry.NONE)
                .setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false).setValue(WEST, false));
    }

    public static boolean isPot(BlockState state) {
        return state.getBlock() instanceof GrapevinePotBlock;
    }

    public static boolean isConnected(BlockState state, Direction direction) {
        BooleanProperty property = CONNECTIONS.get(direction);
        return property != null && state.getValue(property);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        GrapeType basinType = GrapeTypeRegistry.NONE;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(direction));
            if (!isPot(neighbor)) {
                continue;
            }
            GrapeType type = neighbor.getValue(GRAPEVINE_TYPE);
            if (basinType.equals(GrapeTypeRegistry.NONE)) {
                basinType = type;
            }
            boolean compatible = type.equals(GrapeTypeRegistry.NONE) || type.equals(basinType);
            state = state.setValue(CONNECTIONS.get(direction), compatible);
        }
        return state;
    }

    @Override
    protected @NotNull BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BooleanProperty property = CONNECTIONS.get(direction);
        if (property == null) {
            return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
        }
        boolean connected = isPot(neighborState) && isConnected(neighborState, direction.getOpposite());
        if (connected != state.getValue(property)) {
            level.scheduleTick(pos, this, 1);
        }
        return state.setValue(property, connected);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        GrapevinePotBasin.of(level, pos).settle(level);
    }

    @Override
    protected @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        BlockState rotated = state;
        for (Map.Entry<Direction, BooleanProperty> entry : CONNECTIONS.entrySet()) {
            rotated = rotated.setValue(CONNECTIONS.get(rotation.rotate(entry.getKey())), state.getValue(entry.getValue()));
        }
        return rotated;
    }

    @Override
    protected @NotNull BlockState mirror(BlockState state, Mirror mirror) {
        BlockState mirrored = state;
        for (Map.Entry<Direction, BooleanProperty> entry : CONNECTIONS.entrySet()) {
            mirrored = mirrored.setValue(CONNECTIONS.get(mirror.mirror(entry.getKey())), state.getValue(entry.getValue()));
        }
        return mirrored;
    }

    private static int connectionMask(BlockState state) {
        return (state.getValue(NORTH) ? 1 : 0) | (state.getValue(EAST) ? 2 : 0) | (state.getValue(SOUTH) ? 4 : 0) | (state.getValue(WEST) ? 8 : 0);
    }

    @Override
    protected @NotNull MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GrapevinePotBlockEntity(pos, state);
    }

    @Override
    protected @NotNull RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public static boolean isStompable(BlockState state) {
        return state.getValue(STAGE) >= FULL_STAGE && state.getValue(STAGE) < MAX_STAGE;
    }

    public static boolean isHeavyArmored(LivingEntity entity) {
        return entity.getArmorValue() >= HEAVY_ARMOR;
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof LivingEntity living) || !isStompable(state)) {
            return;
        }
        GrapevinePotBasin basin = GrapevinePotBasin.of(level, pos);
        if (!basin.isStompable()) {
            return;
        }
        int progress = basin.progress();
        if (progress == 0 && basin.stage() > FULL_STAGE) {
            progress = (basin.stage() - FULL_STAGE) * basin.pointsNeeded() / (MAX_STAGE - FULL_STAGE);
        }
        int points = GrapevinePotBlockEntity.POINTS_PER_STOMP;
        if (isHeavyArmored(living)) {
            points += GrapevinePotBlockEntity.POINTS_PER_STOMP * Math.max(0, PlatformHelper.getGrapevinePotHeavyArmorBonus()) / 100;
        }
        progress += points;
        basin.apply(level, basin.grapes(), progress, basin.type(), progress >= basin.pointsNeeded());
        level.blockEvent(pos, this, GrapevinePotBlockEntity.EVENT_STOMP, 0);
        level.playSound(null, pos, SoundEventRegistry.BLOCK_GRAPEVINE_POT_SQUEEZE.get(), SoundSource.BLOCKS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
        splash(serverLevel, pos, state.getValue(GRAPEVINE_TYPE));
    }

    private static void splash(ServerLevel level, BlockPos pos, GrapeType type) {
        if (!PlatformHelper.shouldShowGrapevinePotSplash()) {
            return;
        }
        ColorParticleOption particle = ColorParticleOption.create(FoundationParticles.DYE_SPLASH.get(), juiceColor(type));
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5, 12, 0.25, 0.05, 0.25, 0.15);
    }

    public static int juiceColor(GrapeType type) {
        return type.isRed() ? 0xFF7A1F3D : 0xFFD9D27C;
    }

    @Override
    public @NotNull ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof GrapeItem grape) {
            return addGrape(stack, grape.getType(), state, level, pos, player);
        }
        if (stack.is(ObjectRegistry.WINE_BOTTLE.get().asItem()) && GrapevinePotBasin.of(level, pos).hasJuice()) {
            return takeJuice(stack, state, level, pos, player);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private ItemInteractionResult addGrape(ItemStack stack, GrapeType type, BlockState state, Level level, BlockPos pos, Player player) {
        GrapevinePotBasin basin = GrapevinePotBasin.of(level, pos);
        if (!basin.canAdd(type)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            basin.apply(level, basin.grapes() + 1, 0, type, false);
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        }
        level.playSound(player, pos, SoundEvents.CORAL_BLOCK_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    private ItemInteractionResult takeJuice(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide()) {
            GrapevinePotBasin basin = GrapevinePotBasin.of(level, pos);
            ItemStack output = basin.type().getBottle().getDefaultInstance();
            basin.apply(level, basin.grapes() - GRAPES_PER_BOTTLE, 0, basin.type(), true);
            if (level.getBlockState(pos).getValue(STAGE) == MAX_STAGE) {
                basin.forEach(member -> level.blockEvent(member, this, GrapevinePotBlockEntity.EVENT_BOTTLE, 0));
            }
            if (!player.isCreative()) {
                stack.shrink(1);
            }
            if (!player.getInventory().add(output)) {
                player.drop(output, false);
            }
        }
        level.playSound(player, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && state.getValue(STAGE) <= FULL_STAGE && state.getValue(STORAGE) > 0
                && level.getBlockEntity(pos) instanceof GrapevinePotBlockEntity pot && pot.getProgress() == 0) {
            popResource(level, pos, new ItemStack(state.getValue(GRAPEVINE_TYPE).getFruit(), state.getValue(STORAGE)));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[connectionMask(state)];
    }

    @Override
    public @NotNull VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = connectionMask(state);
        return state.getValue(STAGE) < FULL_STAGE ? SHAPES[mask] : STOMPING_SHAPES[mask];
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE, STORAGE, GRAPEVINE_TYPE, NORTH, EAST, SOUTH, WEST);
    }
}
