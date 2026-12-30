package com.nightfall;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

/** The jump scare: the monster's 3D head lunges out of the dark with its jaws wide open. */
final class ScareRender {
    private static final int LIGHT = 0xF000F0;

    static void draw(GuiGraphics g, String name, float time) {
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.fill(0, 0, w, h, (int) time % 5 == 0 ? 0xF8300004 : 0xF8000000);
        g.pose().popPose();
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        ModelPart root = mc.getEntityModels()
            .bakeLayer(new ModelLayerLocation(new ResourceLocation(Nightfall.ID, name), "main"));
        ModelPart head = root.getChild("body").getChild("head");
        head.setPos(0, 0, 0);
        head.xRot = 0;
        head.zRot = Mth.sin(time * 1.7f) * 0.16f;
        float lunge = Math.min(1f, time / 5f);
        head.getChild("jaw").xRot += (name.equals("crawler") ? -1 : 1) * (0.2f + 0.6f * lunge + Mth.sin(time * 2.9f) * 0.15f);
        // height of the middle of each face, in model pixels
        float middle = name.equals("crawler") ? -1 : name.equals("stalker") ? -3 : -2;

        float scale = h * (0.55f + 0.75f * lunge * lunge + 0.012f * Math.min(time, 8f));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2f + Mth.sin(time * 7.3f) * 6, h * 0.52f + Mth.cos(time * 9.1f) * 6, 700);
        pose.scale(scale, scale, -Math.min(scale, 220));
        pose.mulPose(Axis.XP.rotationDegrees(-8 + Mth.sin(time * 0.9f) * 6));
        pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(time * 0.6f) * 16));
        Draw.move(pose, 0, -middle, 4);
        RenderSystem.enableDepthTest();
        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buffers = g.bufferSource();
        head.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(
            new ResourceLocation(Nightfall.ID, "textures/entity/" + name + ".png"))), LIGHT, OverlayTexture.NO_OVERLAY);
        head.render(pose, buffers.getBuffer(RenderType.eyes(
            new ResourceLocation(Nightfall.ID, "textures/entity/" + name + "_eyes.png"))), LIGHT, OverlayTexture.NO_OVERLAY);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }
}
