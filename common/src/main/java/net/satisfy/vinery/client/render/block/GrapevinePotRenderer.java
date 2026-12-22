package net.satisfy.vinery.client.render.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.satisfy.foundation.client.render.WobbleAnimation;
import net.satisfy.vinery.client.util.ExtraModels;
import net.satisfy.vinery.core.block.GrapevinePotBlock;
import net.satisfy.vinery.core.block.entity.GrapevinePotBlockEntity;
import org.jetbrains.annotations.NotNull;

public class GrapevinePotRenderer implements BlockEntityRenderer<GrapevinePotBlockEntity> {
    private static final float SQUASH_TICKS = 8.0F;
    private static final float SQUASH_STRENGTH = 0.45F;
    private static final float BOTTLE_WOBBLE_STRENGTH = 0.6F;
    private static final float BOTTLE_DIP = 0.02F;
    private static final float FLOOR = 1.0F / 16.0F;
    private static final float WALL = 1.0F / 16.0F;
    private static final Direction[] CORNERS = {Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH};

    public GrapevinePotRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(GrapevinePotBlockEntity entity, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffers, int light, int overlay) {
        BlockState state = entity.getBlockState();
        Level level = entity.getLevel();
        if (level == null) {
            return;
        }
        renderInnerCorners(entity, level, state, poseStack, buffers, light, overlay);
        int stage = state.getValue(GrapevinePotBlock.STAGE);
        if (stage == 0) {
            return;
        }
        BakedModel model = ExtraModels.get(ExtraModels.potContent(state.getValue(GrapevinePotBlock.GRAPEVINE_TYPE).isRed(), stage));
        poseStack.pushPose();
        stretch(poseStack, state);
        float squash = squash(level, entity.getStompStart(), partialTick);
        if (squash > 0.0F) {
            poseStack.translate(0.5F, FLOOR, 0.5F);
            poseStack.scale(1.0F + squash * 0.15F, 1.0F - squash, 1.0F + squash * 0.15F);
            poseStack.translate(-0.5F, -FLOOR, -0.5F);
        }
        if (WobbleAnimation.isActive(level, entity.getBottleStart())) {
            float progress = (level.getGameTime() - entity.getBottleStart() + partialTick) / WobbleAnimation.DURATION;
            poseStack.translate(0.0F, -Mth.sin(Mth.clamp(progress, 0.0F, 1.0F) * Mth.PI) * BOTTLE_DIP, 0.0F);
            WobbleAnimation.apply(poseStack, level, entity.getBottleStart(), partialTick, WobbleAnimation.seed(entity.getBlockPos().asLong()), BOTTLE_WOBBLE_STRENGTH);
        }
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), buffers.getBuffer(RenderType.cutout()), state, model, 1.0F, 1.0F, 1.0F, light, overlay);
        poseStack.popPose();
    }

    private static void stretch(PoseStack poseStack, BlockState state) {
        float minX = state.getValue(GrapevinePotBlock.WEST) ? 0.0F : WALL;
        float maxX = state.getValue(GrapevinePotBlock.EAST) ? 1.0F : 1.0F - WALL;
        float minZ = state.getValue(GrapevinePotBlock.NORTH) ? 0.0F : WALL;
        float maxZ = state.getValue(GrapevinePotBlock.SOUTH) ? 1.0F : 1.0F - WALL;
        if (minX == WALL && maxX == 1.0F - WALL && minZ == WALL && maxZ == 1.0F - WALL) {
            return;
        }
        float inner = 1.0F - 2.0F * WALL;
        poseStack.translate(minX, 0.0F, minZ);
        poseStack.scale((maxX - minX) / inner, 1.0F, (maxZ - minZ) / inner);
        poseStack.translate(-WALL, 0.0F, -WALL);
    }

    private static void renderInnerCorners(GrapevinePotBlockEntity entity, Level level, BlockState state, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockPos pos = entity.getBlockPos();
        BakedModel post = null;
        for (int corner = 0; corner < CORNERS.length; corner++) {
            Direction first = CORNERS[corner];
            Direction second = first.getClockWise();
            if (!GrapevinePotBlock.isConnected(state, first) || !GrapevinePotBlock.isConnected(state, second)
                    || GrapevinePotBlock.isConnected(level.getBlockState(pos.relative(first)), second)) {
                continue;
            }
            if (post == null) {
                post = ExtraModels.get(ExtraModels.POT_POST);
            }
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.0F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F * corner));
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), buffers.getBuffer(RenderType.cutout()), state, post, 1.0F, 1.0F, 1.0F, light, overlay);
            poseStack.popPose();
        }
    }

    private static float squash(Level level, long start, float partialTick) {
        float progress = (level.getGameTime() - start + partialTick) / SQUASH_TICKS;
        if (progress < 0.0F || progress >= 1.0F) {
            return 0.0F;
        }
        return Mth.sin(progress * Mth.PI) * (1.0F - progress) * SQUASH_STRENGTH;
    }
}
