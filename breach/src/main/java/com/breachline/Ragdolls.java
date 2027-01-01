package com.breachline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Фізика тіл на клієнті: точки-суглоби, з'єднані "кістками" (Verlet). */
@Mod.EventBusSubscriber(modid = BreachLine.ID, value = Dist.CLIENT)
public final class Ragdolls {
    private static final int NECK = 0, HIP = 1, HEAD = 2, R_HAND = 3, L_HAND = 4, R_FOOT = 5, L_FOOT = 6;
    // точка A, точка B, довжина, 1 = жорстка кістка, 0 = лише мінімальна відстань
    private static final float[][] LINKS = {
        {NECK, HIP, 0.68f, 1}, {NECK, HEAD, 0.4f, 1}, {NECK, R_HAND, 0.68f, 1}, {NECK, L_HAND, 0.68f, 1},
        {HIP, R_FOOT, 0.72f, 1}, {HIP, L_FOOT, 0.72f, 1}, {HEAD, HIP, 0.95f, 0}, {NECK, R_FOOT, 1.0f, 0},
        {NECK, L_FOOT, 1.0f, 0}, {R_FOOT, L_FOOT, 0.25f, 0}, {R_HAND, HIP, 0.3f, 0}, {L_HAND, HIP, 0.3f, 0}};

    private static final class Doll {
        final Vec3[] now = new Vec3[7], old = new Vec3[7];
        Vec3 right;
        int team, age;
    }

    private static final List<Doll> DOLLS = new ArrayList<>();

    private static Doll create(Soldier s) {
        Doll doll = new Doll();
        doll.team = s.team();
        double yaw = Math.toRadians(s.yBodyRot);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        doll.right = right;
        Vec3 feet = s.position();
        doll.now[NECK] = feet.add(0, 1.4, 0);
        doll.now[HIP] = feet.add(0, 0.72, 0);
        doll.now[HEAD] = feet.add(0, 1.8, 0);
        doll.now[R_HAND] = feet.add(right.scale(0.45)).add(0, 0.9, 0);
        doll.now[L_HAND] = feet.add(right.scale(-0.45)).add(0, 0.9, 0);
        doll.now[R_FOOT] = feet.add(right.scale(0.15)).add(0, 0.05, 0);
        doll.now[L_FOOT] = feet.add(right.scale(-0.15)).add(0, 0.05, 0);
        // удар кулі: верх тіла відкидає назад і трохи вбік
        Vec3 push = forward.scale(-0.16).add(right.scale((s.getId() % 5 - 2) * 0.04));
        for (int i = 0; i < 7; i++) {
            double k = i == HEAD ? 1.5 : i == NECK ? 1.2 : i == R_FOOT || i == L_FOOT ? 0.1 : 0.7;
            doll.old[i] = doll.now[i].subtract(push.scale(k));
        }
        return doll;
    }

    /** Постріл гравця штовхає тіла, що лежать на лінії вогню. */
    static void shot() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1f);
        for (Doll doll : DOLLS)
            for (int i = 0; i < 7; i++) {
                Vec3 to = doll.now[i].subtract(eye);
                double along = to.dot(look);
                if (along > 0 && along < 60 && to.subtract(look.scale(along)).length() < 0.35)
                    doll.old[i] = doll.old[i].subtract(look.scale(0.25)).subtract(0, 0.08, 0);
            }
    }

    @SubscribeEvent
    public static void living(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Soldier s) || !s.level().isClientSide || !s.isDeadOrDying() || s.ragdolled) return;
        s.ragdolled = true;
        DOLLS.add(create(s));
        if (DOLLS.size() > 20) DOLLS.remove(0);
    }

    /** Новий раунд - прибираємо старі тіла. */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide && event.getEntity() instanceof Soldier) DOLLS.clear();
    }

    private static boolean free(ClientLevel level, Vec3 p) {
        return level.noCollision(new AABB(p.x - 0.08, p.y - 0.08, p.z - 0.08, p.x + 0.08, p.y + 0.08, p.z + 0.08));
    }

    /** Рухає точку по осях окремо, щоб вона ковзала по стінах і підлозі. */
    private static Vec3 move(ClientLevel level, Vec3 from, Vec3 to) {
        Vec3 p = from;
        Vec3 next = new Vec3(p.x, to.y, p.z);
        if (free(level, next)) p = next;
        next = new Vec3(to.x, p.y, p.z);
        if (free(level, next)) p = next;
        next = new Vec3(p.x, p.y, to.z);
        if (free(level, next)) p = next;
        return p;
    }

    private static void step(ClientLevel level, Doll doll) {
        Vec3[] start = doll.now.clone();
        Vec3[] want = new Vec3[7];
        for (int i = 0; i < 7; i++) {
            Vec3 velocity = doll.now[i].subtract(doll.old[i]).scale(0.97);
            // тертя об підлогу
            if (!free(level, doll.now[i].add(0, -0.05, 0))) velocity = velocity.multiply(0.6, 1, 0.6);
            want[i] = doll.now[i].add(velocity).add(0, -0.055, 0);
        }
        for (int pass = 0; pass < 8; pass++)
            for (float[] link : LINKS) {
                int a = (int) link[0], b = (int) link[1];
                Vec3 delta = want[b].subtract(want[a]);
                double length = delta.length();
                if (length < 1e-4 || (link[3] == 0 && length >= link[2])) continue;
                Vec3 fix = delta.scale((length - link[2]) / length * 0.5);
                want[a] = want[a].add(fix);
                want[b] = want[b].subtract(fix);
            }
        // живі, що йдуть по тілу, зсувають його
        for (Player player : level.players())
            for (int i = 0; i < 7; i++) {
                Vec3 away = want[i].subtract(player.position());
                double flat = Math.sqrt(away.x * away.x + away.z * away.z);
                if (!player.isSpectator() && flat < 0.4 && flat > 1e-3 && away.y < 0.8 && away.y > -0.2)
                    want[i] = want[i].add(away.x / flat * 0.07, 0.02, away.z / flat * 0.07);
            }
        for (int i = 0; i < 7; i++) {
            doll.old[i] = start[i];
            doll.now[i] = move(level, start[i], want[i]);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            DOLLS.clear();
            return;
        }
        for (Iterator<Doll> it = DOLLS.iterator(); it.hasNext(); ) {
            Doll doll = it.next();
            if (++doll.age > 500) it.remove();
            else step(mc.level, doll);
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || DOLLS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ModelPart root = mc.getEntityModels().bakeLayer(ModelLayers.PLAYER);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick();
        for (Doll doll : DOLLS) {
            Vec3[] p = new Vec3[7];
            for (int i = 0; i < 7; i++) p[i] = doll.old[i].lerp(doll.now[i], partial);
            RenderType type = RenderType.entityCutoutNoCull(SoldierRenderer.texture(doll.team));
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p[HIP].add(0, 0.3, 0)));
            Vec3 up = p[NECK].subtract(p[HIP]).normalize();
            Vec3 right = doll.right.subtract(up.scale(doll.right.dot(up))).normalize();
            Vec3 shoulder = p[NECK].subtract(up.scale(0.12));

            VertexConsumer out = buffers.getBuffer(type);
            bone(pose, out, light, camera, root.getChild("body"), p[NECK], p[HIP], right, 0, 0, false);
            bone(pose, out, light, camera, root.getChild("head"), p[NECK], p[HEAD], right, 0, 0, true);
            bone(pose, out, light, camera, root.getChild("right_arm"), shoulder.add(right.scale(0.3)), p[R_HAND], right, 1, 2, false);
            bone(pose, out, light, camera, root.getChild("left_arm"), shoulder.add(right.scale(-0.3)), p[L_HAND], right, -1, 2, false);
            bone(pose, out, light, camera, root.getChild("right_leg"), p[HIP].add(right.scale(0.12)), p[R_FOOT], right, 0, 0, false);
            bone(pose, out, light, camera, root.getChild("left_leg"), p[HIP].add(right.scale(-0.12)), p[L_FOOT], right, 0, 0, false);
            buffers.endBatch(type);
        }
    }

    private static void bone(PoseStack pose, VertexConsumer out, int light, Vec3 camera, ModelPart part,
                             Vec3 from, Vec3 to, Vec3 right, float offsetX, float offsetY, boolean head) {
        // у моделі +Y дивиться вниз по кістці (у голови - навпаки), +X - ліворуч
        Vector3f y = to.subtract(from).toVector3f().normalize();
        if (head) y.negate();
        Vector3f x = right.toVector3f().negate();
        x.sub(new Vector3f(y).mul(x.dot(y)));
        if (x.lengthSquared() < 1e-4f) x.set(y.z, 0, -y.x);
        x.normalize();
        Vector3f z = new Vector3f(x).cross(y);
        Quaternionf rotation = new Quaternionf().setFromNormalized(new Matrix3f(x, y, z));

        pose.pushPose();
        pose.translate(from.x - camera.x, from.y - camera.y, from.z - camera.z);
        pose.mulPose(rotation);
        pose.scale(0.9375f, 0.9375f, 0.9375f);
        part.setPos(offsetX, offsetY, 0);
        part.setRotation(0, 0, 0);
        part.render(pose, out, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
