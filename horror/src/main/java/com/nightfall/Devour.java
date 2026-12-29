package com.nightfall;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** The 3D death scene: a turning camera watches the monster eat what is left of the player. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class Devour {
    private static final int LENGTH = 180, BITE = 34, LIGHT = 0xF000F0;
    private static int left;
    private static String name = "stalker";
    private static ModelPart monster;

    static void start(int index) {
        name = ClientStory.IDS[index];
        monster = Minecraft.getInstance().getEntityModels()
            .bakeLayer(new ModelLayerLocation(new ResourceLocation(Nightfall.ID, name), "main"));
        left = LENGTH;
        Scenery.capture();
    }

    static boolean playing() {
        return left > 0;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || left <= 0 || mc.isPaused()) return;
        if (mc.screen != null && !(mc.screen instanceof PauseScreen)) mc.setScreen(null);
        int time = LENGTH - left;
        if (ClientConfig.GORE.get() && time % BITE == BITE * 2 / 5)
            mc.getSoundManager().play(SimpleSoundInstance.forUI(Nightfall.CHEW.get(), 0.8f + (time % 3) * 0.1f, 1f));
        if (ClientConfig.GORE.get() && time % BITE == BITE * 7 / 10)
            mc.getSoundManager().play(SimpleSoundInstance.forUI(Nightfall.CHEW.get(), 1.2f, 0.8f));
        left--;
    }

    /** How far the monster is bent down, 0..1, during one bite. */
    private static float dip(float phase) {
        return phase < 0.6f ? Mth.sin(phase / 0.6f * Mth.PI) : 0;
    }

    private static float lean(float phase) {
        return 1.25f + 0.62f * dip(phase);
    }

    /** Where the mouth is for a given phase of the bite. Must match the pose in {@link #monster}. */
    private static Vector3f mouth(float phase) {
        return new Matrix4f().translate(0, 12, 0).rotateX(lean(phase)).translate(0, -18, -1)
            .rotateX(-0.9f).transformPosition(new Vector3f(0, 0, -8));
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (left <= 0 || mc.player == null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float time = LENGTH - left + event.getPartialTick();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.fillGradient(0, 0, w, h, 0xFF03040A, 0xFF140A10);
        g.pose().popPose();
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        if (ClientConfig.GORE.get()) {
            float phase = (time % BITE) / BITE;
            float scale = h / 62f * (1f + 0.45f * Mth.clamp(time / LENGTH, 0, 1));
            float shake = phase > 0.25f && phase < 0.45f ? Mth.sin(time * 5) * 2 : 0;
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(w / 2f + shake, h * 0.56f, 600);
            // depth is squeezed so that large windows do not clip the scene
            pose.scale(scale * 16, scale * 16, -Math.min(scale, 7) * 16);
            pose.mulPose(Axis.XP.rotationDegrees(24));
            pose.mulPose(Axis.YP.rotationDegrees(48 + time * 0.4f));
            // turn around the middle of the body
            Draw.move(pose, 0, -15, 15);
            RenderSystem.enableDepthTest();
            Lighting.setupForEntityInInventory();
            MultiBufferSource.BufferSource buffers = g.bufferSource();
            Scenery.render(buffers, pose, 48 + time * 0.4f);
            floor(buffers, pose);
            victim(mc.player, buffers, pose, time);
            monster(buffers, pose, phase, time);
            feast(buffers, pose, phase, time);
            g.flush();
            Lighting.setupFor3DItems();
            pose.popPose();
        }

        g.pose().pushPose();
        g.pose().translate(0, 0, 1500);
        int dark = (int) Math.max(Mth.clamp((time - (LENGTH - 30)) / 30f, 0, 1) * 255, Mth.clamp(1 - time / 15f, 0, 1) * 255);
        if (dark > 0) g.fill(0, 0, w, h, dark << 24);
        g.fill(0, 0, w, h / 10, 0xFF000000);
        g.fill(0, h - h / 10, w, h, 0xFF000000);
        g.pose().popPose();
    }

    private static void floor(MultiBufferSource buffers, PoseStack pose) {
        VertexConsumer white = buffers.getBuffer(RenderType.entityCutoutNoCull(Draw.WHITE));
        // only when there was nothing underfoot; normally the real blocks are the floor
        if (Scenery.empty())
            for (int x = -5; x < 5; x++)
                for (int z = -6; z < 3; z++)
                    Draw.box(white, pose, x * 10 + 5, 25, z * 10 + 5, 9.8f, 2, 9.8f, 0x141012, LIGHT);
        // layered pool and splashes
        for (int i = 0; i < 26; i++) {
            float a = i * 2.4f, r = i < 6 ? i : 8 + i % 7 * 2.6f;
            float size = i < 6 ? 16 - i : 2 + i % 4 * 1.5f;
            Draw.box(white, pose, Mth.cos(a) * r, 23.9f - i * 0.004f, -16 + Mth.sin(a) * r * 0.7f, size, 0.15f, size * 0.8f,
                i % 2 == 0 ? 0x4A0206 : 0x60040A, LIGHT);
        }
    }

    /** The player on their back, opened up. The skin is their own. */
    private static void victim(LocalPlayer player, MultiBufferSource buffers, PoseStack pose, float time) {
        ModelPart model = Minecraft.getInstance().getEntityModels()
            .bakeLayer(player.getModelName().equals("slim") ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
        ResourceLocation skinTexture = player.getSkinTextureLocation();
        int lost = ClientBody.mask(player);
        String[] limbs = {"right_arm", "left_arm", "right_leg", "left_leg"};
        float[][] attached = {{-6, 2, 0}, {6, 2, 0}, {-2, 12, 0}, {2, 12, 0}};
        float[][] thrown = {{-24, -30, 0.5f}, {22, -34, 2.4f}, {26, -4, 1.3f}, {-27, -6, -0.8f}};

        pose.pushPose();
        Draw.move(pose, -6, 21.8f, -16);
        pose.mulPose(Axis.ZP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(-90));
        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(skinTexture));
        ModelPart body = model.getChild("body");
        body.resetPose();
        body.render(pose, skin, LIGHT, OverlayTexture.NO_OVERLAY);
        for (int i = 0; i < 4; i++) {
            if ((lost & 1 << i) != 0) continue;
            ModelPart limb = model.getChild(limbs[i]);
            limb.resetPose();
            limb.setPos(attached[i][0], attached[i][1], attached[i][2]);
            if (i < 2) limb.zRot = (i == 0 ? 0.35f : -0.35f) + Mth.sin(time * 1.3f + i) * 0.03f * dip((time % BITE) / BITE);
            limb.render(pose, skin, LIGHT, OverlayTexture.NO_OVERLAY);
        }
        // the opened chest and belly
        VertexConsumer white = buffers.getBuffer(RenderType.entityCutoutNoCull(Draw.WHITE));
        Draw.box(white, pose, 0, 6, -2.2f, 6, 10, 0.5f, 0x3A0206, LIGHT);
        for (int side = -1; side <= 1; side += 2) {
            Draw.box(white, pose, side * 3.6f, 6, -3, 1, 10, 1.8f, 0x8A2A22, LIGHT);
            for (int i = 0; i < 4; i++) {
                Draw.box(white, pose, side * 2.6f, 2 + i * 1.6f, -3.1f, 1.8f, 0.7f, 0.8f, 0xE6DFC8, LIGHT);
                Draw.box(white, pose, side * 1.5f, 2 + i * 1.6f, -3.7f, 1, 0.7f, 0.7f, 0xD8D0B6, LIGHT);
            }
        }
        for (int i = 0; i < 30; i++) {
            float x = Mth.sin(i * 1.7f) * 2.2f, y = 8 + (i / 30f) * 3 + Mth.sin(i * 0.9f) * 0.8f;
            Draw.box(white, pose, x, y, -2.8f - (i % 3) * 0.35f, 1.4f, 1.4f, 1.4f, i % 4 == 0 ? 0xA84450 : 0xD4747E, LIGHT);
        }
        pose.popPose();

        // the head, torn off and rolled aside
        pose.pushPose();
        Draw.move(pose, -17, 20, -13);
        pose.mulPose(Axis.ZP.rotationDegrees(-104));
        pose.mulPose(Axis.YP.rotationDegrees(-35));
        ModelPart head = model.getChild("head");
        head.resetPose();
        head.setPos(0, 4, 0);
        head.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skinTexture)), LIGHT, OverlayTexture.NO_OVERLAY);
        white = buffers.getBuffer(RenderType.entityCutoutNoCull(Draw.WHITE));
        Draw.box(white, pose, 0, 4.3f, 0, 5, 0.8f, 5, 0x6E060C, LIGHT);
        Draw.box(white, pose, 0, 5.6f, 0.5f, 1.6f, 2.4f, 1.6f, 0xE6DFC8, LIGHT);
        pose.popPose();

        // torn-off limbs around
        for (int i = 0; i < 4; i++) {
            if ((lost & 1 << i) == 0) continue;
            pose.pushPose();
            Draw.move(pose, thrown[i][0], 22, thrown[i][1]);
            pose.mulPose(Axis.YP.rotation(thrown[i][2]));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            Draw.limb(model.getChild(limbs[i]), i < 2, buffers.getBuffer(RenderType.entityCutoutNoCull(skinTexture)), pose, LIGHT);
            Draw.stump(buffers.getBuffer(RenderType.entityCutoutNoCull(Draw.WHITE)), pose, LIGHT);
            pose.popPose();
        }
    }

    /** Crouched over the body, head going down into the wound. */
    private static void monster(MultiBufferSource buffers, PoseStack pose, float phase, float time) {
        monster.getAllParts().forEach(ModelPart::resetPose);
        float lean = lean(phase);
        ModelPart body = monster.getChild("body"), head = body.getChild("head");
        body.y = 12;
        body.xRot = lean;
        head.xRot = -0.9f;
        head.zRot = phase > 0.6f ? Mth.sin(time * 2.2f) * 0.2f : 0;
        head.getChild("jaw").xRot += phase < 0.3f ? 0.7f : Math.max(0, Mth.sin(time * 1.8f)) * 0.55f;
        for (int side = -1; side <= 1; side += 2) {
            String s = side < 0 ? "r" : "l";
            ModelPart arm = body.getChild("arm_" + s);
            arm.xRot = -lean - 0.35f + Mth.sin(time * 0.35f + side) * 0.22f;
            arm.zRot = -side * 0.25f;
            arm.getChild("fore_" + s).xRot = -0.45f;
            ModelPart leg = monster.getChild("leg_" + s), shin = leg.getChild("shin_" + s);
            leg.y = 13;
            leg.xRot = -1.35f;
            leg.zRot = -side * 0.35f;
            shin.xRot = 2.3f;
        }
        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(
            new ResourceLocation(Nightfall.ID, "textures/entity/" + name + ".png")));
        monster.render(pose, skin, LIGHT, OverlayTexture.NO_OVERLAY);
        monster.render(pose, buffers.getBuffer(RenderType.eyes(
            new ResourceLocation(Nightfall.ID, "textures/entity/" + name + "_eyes.png"))), LIGHT, OverlayTexture.NO_OVERLAY);
    }

    /** Organs waiting in the wound, the one being pulled out, the guts and the spray. */
    private static void feast(MultiBufferSource buffers, PoseStack pose, float phase, float time) {
        VertexConsumer white = buffers.getBuffer(RenderType.entityCutoutNoCull(Draw.WHITE));
        int bite = (int) (time / BITE);
        float[][] rest = {{-3, 18.2f, -16.5f}, {2, 18.4f, -17.5f}, {0, 18.4f, -14.5f}, {4, 18.6f, -15.5f}, {-5, 18.6f, -17}};
        for (int i = bite + 1; i < 5; i++) {
            float beat = i == 3 ? 1 + Mth.sin(time * 0.8f) * 0.08f : 1;
            pose.pushPose();
            Draw.move(pose, rest[i][0], rest[i][1], rest[i][2]);
            Draw.shape(white, pose, Draw.ORGANS[i % 3], 0.8f * beat, LIGHT);
            pose.popPose();
        }
        Vector3f jaws = mouth(phase);
        if (bite < 5 && phase >= 0.3f) {
            // first it is pulled from the body to the mouth, then it rises with the head and is swallowed
            float pull = Mth.clamp((phase - 0.3f) / 0.2f, 0, 1);
            float size = phase < 0.6f ? 1.1f : 1.1f * Math.max(0, 1 - (phase - 0.6f) / 0.35f);
            pose.pushPose();
            Draw.move(pose, Mth.lerp(pull, rest[bite][0], jaws.x), Mth.lerp(pull, rest[bite][1], jaws.y + 2),
                Mth.lerp(pull, rest[bite][2], jaws.z));
            pose.mulPose(Axis.ZP.rotation(Mth.sin(time) * 0.5f));
            Draw.shape(white, pose, Draw.ORGANS[bite % 3], size, LIGHT);
            pose.popPose();
        }
        // a rope of intestine hanging from the mouth back into the belly
        for (int i = 0; i <= 26; i++) {
            float t = i / 26f;
            float x = Mth.lerp(t, jaws.x, 3) + Mth.sin(t * 9 + time * 0.2f) * 1.2f * t * (1 - t) * 3;
            float y = Math.min(22.8f, Mth.lerp(t, jaws.y + 1, 19) + Mth.sin(t * Mth.PI) * 4);
            float z = Mth.lerp(t, jaws.z, -13);
            Draw.box(white, pose, x, y, z, 1.5f, 1.5f, 1.5f, i % 4 == 0 ? 0xA84450 : 0xD4747E, LIGHT);
        }
        float burst = phase - 0.3f;
        if (burst > 0 && burst < 0.45f)
            for (int i = 0; i < 40; i++) {
                float a = i * 2.39f + bite, speed = 14 + i % 7 * 4;
                float y = 19 - burst * (28 + i % 5 * 9) + burst * burst * 110;
                if (y < 23.5f)
                    Draw.box(white, pose, Mth.cos(a) * burst * speed, y, -16 + Mth.sin(a) * burst * speed,
                        0.7f, 0.7f, 0.7f, 0x8A0610, LIGHT);
            }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        left = 0;
    }
}
