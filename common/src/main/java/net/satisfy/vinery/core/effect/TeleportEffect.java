package net.satisfy.vinery.core.effect;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.InstantenousMobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class TeleportEffect extends InstantenousMobEffect {
    private static final int MAX_DISTANCE = 16;
    private static final int MIN_DISTANCE = 2;
    private static final int MAX_HEIGHT_OFFSET = 4;

    public TeleportEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF69B4);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration == 1;
    }

    @Override
    public void applyInstantenousEffect(@Nullable Entity source, @Nullable Entity attacker, LivingEntity target, int amplifier, double proximity) {
        teleport(target);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        teleport(entity);
        return true;
    }

    private void teleport(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return;

        Vec3 look = player.getLookAngle();
        Vec3 direction = new Vec3(look.x, 0, look.z);
        if (direction.lengthSqr() < 1.0E-4) return;
        direction = direction.normalize();

        Level level = player.level();
        for (int distance = MAX_DISTANCE; distance >= MIN_DISTANCE; distance--) {
            BlockPos base = BlockPos.containing(player.position().add(direction.scale(distance)));
            for (int offset = 0; offset <= MAX_HEIGHT_OFFSET; offset++) {
                if (tryTeleport(player, level, base.above(offset))) return;
                if (offset > 0 && tryTeleport(player, level, base.below(offset))) return;
            }
        }
    }

    private boolean tryTeleport(ServerPlayer player, Level level, BlockPos pos) {
        if (!isSafe(level, pos)) return false;
        double fromX = player.getX();
        double fromY = player.getY();
        double fromZ = player.getZ();
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.resetFallDistance();
        level.playSound(null, fromX, fromY, fromZ, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    private static boolean isSafe(Level level, BlockPos pos) {
        return level.isInWorldBounds(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && !level.getBlockState(pos).liquid()
                && !level.getBlockState(pos.above()).liquid()
                && !fullBlockAt(level, pos)
                && !fullBlockAt(level, pos.above())
                && fullBlockAt(level, pos.below());
    }

    private static boolean fullBlockAt(Level level, BlockPos target) {
        return Block.isShapeFullBlock(level.getBlockState(target).getCollisionShape(level, target));
    }
}
