package com.nightfall;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import java.util.ArrayList;
import java.util.List;

/** A copy of the blocks around the player, so the death scene happens where they really were. */
final class Scenery {
    private static final int RADIUS = 6, HEIGHT = 3;

    private record Piece(int x, int y, int z, BlockState state) {
    }

    private static final List<Piece> PIECES = new ArrayList<>();

    static boolean empty() {
        return PIECES.stream().noneMatch(p -> p.y() == 0);
    }

    static void capture() {
        PIECES.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        BlockPos floor = mc.player.blockPosition().below();
        for (int x = -RADIUS; x <= RADIUS; x++)
            for (int z = -RADIUS; z <= RADIUS; z++)
                for (int y = 0; y <= HEIGHT; y++) {
                    BlockPos at = floor.offset(x, y, z);
                    BlockState state = mc.level.getBlockState(at);
                    if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) continue;
                    // nothing may stand in the middle of the scene
                    if (y > 0 && Math.abs(x) <= 2 && Math.abs(z) <= 2) continue;
                    for (Direction side : Direction.values())
                        if (!mc.level.getBlockState(at.relative(side)).isSolidRender(mc.level, at.relative(side))) {
                            PIECES.add(new Piece(x, y, z, state));
                            break;
                        }
                }
    }

    /** yaw is the camera angle: walls between the camera and the scene are left out. */
    static void render(MultiBufferSource buffers, PoseStack pose, float yaw) {
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        float sin = Mth.sin(yaw * Mth.DEG_TO_RAD), cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
        pose.pushPose();
        Draw.move(pose, 0, 24, -16);
        // the scene has y pointing down, the world has y pointing up
        pose.mulPose(Axis.XP.rotationDegrees(180));
        for (Piece p : PIECES) {
            if (p.y() > 0 && -p.x() * sin - p.z() * cos < 1) continue;
            pose.pushPose();
            pose.translate(p.x() - 0.5, p.y() - 1, p.z() - 0.5);
            blocks.renderSingleBlock(p.state(), pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        pose.popPose();
    }
}
