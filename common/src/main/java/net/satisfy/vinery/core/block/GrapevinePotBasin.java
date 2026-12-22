package net.satisfy.vinery.core.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.satisfy.vinery.core.block.entity.GrapevinePotBlockEntity;
import net.satisfy.vinery.core.registry.GrapeTypeRegistry;
import net.satisfy.vinery.core.wine.GrapeType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class GrapevinePotBasin {
    public static final int MAX_POTS = 64;

    private final List<BlockPos> pots;
    private final int grapes;
    private final int progress;
    private final GrapeType type;
    private final boolean juice;
    private final int stage;

    private GrapevinePotBasin(List<BlockPos> pots, int grapes, int progress, GrapeType type, boolean juice, int stage) {
        this.pots = pots;
        this.grapes = grapes;
        this.progress = progress;
        this.type = type;
        this.juice = juice;
        this.stage = stage;
    }

    public static GrapevinePotBasin of(BlockGetter level, BlockPos start) {
        List<BlockPos> pots = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int grapes = 0;
        int progress = 0;
        int stage = 0;
        GrapeType type = GrapeTypeRegistry.NONE;
        boolean juice = false;
        while (!queue.isEmpty() && pots.size() < MAX_POTS) {
            BlockPos pos = queue.poll();
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof GrapevinePotBlock)) {
                continue;
            }
            pots.add(pos);
            grapes += state.getValue(GrapevinePotBlock.STORAGE);
            stage = Math.max(stage, state.getValue(GrapevinePotBlock.STAGE));
            juice |= state.getValue(GrapevinePotBlock.STAGE) == GrapevinePotBlock.MAX_STAGE;
            if (type.equals(GrapeTypeRegistry.NONE)) {
                type = state.getValue(GrapevinePotBlock.GRAPEVINE_TYPE);
            }
            if (level.getBlockEntity(pos) instanceof GrapevinePotBlockEntity pot) {
                progress += pot.getProgress();
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (GrapevinePotBlock.isConnected(state, direction) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return new GrapevinePotBasin(pots, grapes, progress, type, juice, stage);
    }

    public int size() {
        return Math.max(1, pots.size());
    }

    public int grapes() {
        return grapes;
    }

    public int capacity() {
        return size() * GrapevinePotBlock.MAX_GRAPES;
    }

    public int progress() {
        return progress;
    }

    public int pointsNeeded() {
        return size() * GrapevinePotBlockEntity.pointsNeeded();
    }

    public int stompsNeeded() {
        return size() * GrapevinePotBlockEntity.stompsNeeded();
    }

    public int stomps() {
        return Math.min(stompsNeeded(), progress / GrapevinePotBlockEntity.POINTS_PER_STOMP);
    }

    public GrapeType type() {
        return type;
    }

    public int stage() {
        return stage;
    }

    public boolean isEmpty() {
        return grapes == 0;
    }

    public boolean hasJuice() {
        return juice && grapes >= GrapevinePotBlock.GRAPES_PER_BOTTLE;
    }

    public int bottles() {
        return juice ? grapes / GrapevinePotBlock.GRAPES_PER_BOTTLE : 0;
    }

    public boolean isStompable() {
        return !juice && grapes > 0 && grapes >= capacity();
    }

    public boolean canAdd(GrapeType grape) {
        return !juice && grapes < capacity() && (grapes == 0 || type.equals(grape));
    }

    public int stageFor(int grapes, int progress, boolean juice) {
        if (grapes <= 0) {
            return 0;
        }
        if (juice) {
            return GrapevinePotBlock.MAX_STAGE;
        }
        if (grapes < capacity()) {
            return grapes * 2 >= capacity() ? 2 : 1;
        }
        if (progress >= pointsNeeded()) {
            return GrapevinePotBlock.MAX_STAGE;
        }
        int steps = GrapevinePotBlock.MAX_STAGE - GrapevinePotBlock.FULL_STAGE;
        return GrapevinePotBlock.FULL_STAGE + progress * steps / pointsNeeded();
    }

    public void settle(Level level) {
        apply(level, grapes, juice || grapes < capacity() ? 0 : progress, type, juice);
    }

    public void apply(Level level, int grapes, int progress, GrapeType type, boolean juice) {
        if (juice && grapes < GrapevinePotBlock.GRAPES_PER_BOTTLE) {
            grapes = 0;
        }
        grapes = Math.min(grapes, capacity());
        int stage = stageFor(grapes, progress, juice);
        if (stage < GrapevinePotBlock.FULL_STAGE || stage == GrapevinePotBlock.MAX_STAGE) {
            progress = 0;
        }
        GrapeType newType = grapes > 0 ? type : GrapeTypeRegistry.NONE;
        int count = pots.size();
        for (int i = 0; i < count; i++) {
            BlockPos pos = pots.get(i);
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof GrapevinePotBlock)) {
                continue;
            }
            int share = grapes / count + (i < grapes % count ? 1 : 0);
            int points = progress / count + (i < progress % count ? 1 : 0);
            BlockState updated = state.setValue(GrapevinePotBlock.STORAGE, share).setValue(GrapevinePotBlock.STAGE, stage).setValue(GrapevinePotBlock.GRAPEVINE_TYPE, newType);
            if (updated != state) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
            }
            if (level.getBlockEntity(pos) instanceof GrapevinePotBlockEntity pot && pot.getProgress() != points) {
                pot.setProgress(points);
            }
        }
    }

    public void forEach(Consumer<BlockPos> action) {
        pots.forEach(action);
    }
}
