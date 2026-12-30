package com.bloodfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "bloodfx", value = Dist.CLIENT)
public final class ClientEvents {

    /** Zombies and husks are rebuilt from cubes; every other mob is handled by {@link Mobs}. */
    static ResourceLocation skin(LivingEntity e) {
        if (e.getType() == EntityType.ZOMBIE) return new ResourceLocation("textures/entity/zombie/zombie.png");
        if (e.getType() == EntityType.HUSK) return new ResourceLocation("textures/entity/zombie/husk.png");
        return null;
    }

    private static Body body(LivingEntity e) {
        Body body = Gore.LIVING.computeIfAbsent(e.getId(), id -> Gore.create(skin(e)));
        pose(body, e, 1f);
        return body;
    }

    private static void pose(Body body, LivingEntity e, float partial) {
        body.pos = e.getPosition(partial);
        body.yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        body.scale = e.isBaby() ? 0.5f : 0.9375f;
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - body.yaw);
        float walk = e.walkAnimation.position(partial) * 0.6662f;
        float speed = Math.min(1f, e.walkAnimation.speed(partial));
        for (Part p : body.parts) {
            switch (p.kind) {
                case Part.HEAD -> {
                    p.ry = -headYaw * Mth.DEG_TO_RAD;
                    p.rx = Mth.lerp(partial, e.xRotO, e.getXRot()) * Mth.DEG_TO_RAD;
                }
                case Part.RIGHT_ARM, Part.LEFT_ARM -> p.rx = -Mth.HALF_PI;
                case Part.RIGHT_LEG -> p.rx = Mth.cos(walk) * 1.4f * speed;
                case Part.LEFT_LEG -> p.rx = Mth.cos(walk + Mth.PI) * 1.4f * speed;
                default -> p.rx = 0;
            }
        }
    }

    private static float radius(Player player) {
        float strength = player.getAttackStrengthScale(0.5f);
        boolean armed = player.getMainHandItem().isDamageableItem();
        return 0.9f + strength * (armed ? 1.6f : 0.8f);
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        Player player = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (!player.level().isClientSide || player != mc.player) return;
        if (!(event.getTarget() instanceof LivingEntity target) || skin(target) == null || target.isDeadOrDying()) return;
        Gore.strike(mc.level, body(target), player.getEyePosition(), player.getViewVector(1f), radius(player));
    }

    /** Hitting a corpse: there is no entity there any more, so trace it ourselves. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.player == null || mc.level == null) return;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) return;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1f);
        double reach = 4.0;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK)
            reach = Math.min(reach, mc.hitResult.getLocation().distanceTo(eye) + 0.3);
        Body nearest = null;
        for (Body corpse : Gore.CORPSES) {
            if (corpse.pos.distanceToSqr(eye) > 36) continue;
            double d = Gore.distance(corpse, eye, look);
            if (d < reach) {
                reach = d;
                nearest = corpse;
            }
        }
        if (nearest == null) return;
        Gore.strike(mc.level, nearest, eye, look, radius(mc.player));
        mc.player.resetAttackStrengthTicker();
        event.setCanceled(true);
        event.setSwingHand(true);
    }

    @SubscribeEvent
    public static void living(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (!e.level().isClientSide || !e.isDeadOrDying() || e.deathTime > 1 || skin(e) == null) return;
        if (e.getPersistentData().getBoolean("bloodfxCorpse")) return;
        e.getPersistentData().putBoolean("bloodfxCorpse", true);
        Body corpse = body(e);
        corpse.corpse = true;
        Gore.LIVING.remove(e.getId());
        Gore.CORPSES.add(corpse);
        if (Gore.CORPSES.size() > 20) Gore.CORPSES.remove(0);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        Gore.tick(mc.level);
        if (mc.level.getGameTime() % 200 == 0)
            Gore.LIVING.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        Gore.clear();
    }

    @SubscribeEvent
    public static void render(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        ResourceLocation skin = skin(e);
        if (skin == null || e.isInvisible()) return;
        event.setCanceled(true);
        if (e.isDeadOrDying()) return; // the corpse is drawn instead
        Body body = Gore.LIVING.computeIfAbsent(e.getId(), id -> Gore.create(skin));
        pose(body, e, event.getPartialTick());
        int overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(e.hurtTime > 0));
        draw(body, event.getPoseStack(), event.getMultiBufferSource(), body.pos, event.getPackedLight(), overlay);
    }

    private static void draw(Body body, PoseStack pose, MultiBufferSource buffers, Vec3 origin, int light, int overlay) {
        pose.pushPose();
        pose.translate(body.pos.x - origin.x, body.pos.y - origin.y + body.fall * 0.2f * body.scale, body.pos.z - origin.z);
        pose.mulPose(Axis.YP.rotationDegrees(-body.yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-90f * body.fall));
        float s = body.scale / 16f;
        pose.scale(s, s, s);
        for (Part part : body.parts) {
            if (part.alive == 0) continue;
            pose.pushPose();
            pose.translate(part.px, part.py, part.pz);
            pose.mulPose(part.rotation());
            pose.translate(part.ox, part.oy, part.oz);
            Cubes.part(part, body.texture, pose, buffers, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void limb(Debris d, PoseStack pose, VertexConsumer out, Vec3 at, int light, float partial) {
        var center = d.limb.center();
        var size = new org.joml.Vector3f(d.limb.max).sub(d.limb.min);
        // lying down: the long side of a leg or arm ends up flat on the floor
        boolean tall = size.y > size.z;
        float thickness = (tall ? Math.min(size.z, size.y) : size.y) * d.scale;
        pose.pushPose();
        pose.translate(at.x, at.y + thickness / 2, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - d.yaw));
        pose.mulPose(Axis.XP.rotation(d.resting ? (tall ? Mth.HALF_PI : 0) : Mth.lerp(partial, d.oldAngle, d.angle)));
        pose.scale(-d.scale, -d.scale, d.scale);
        pose.translate(-center.x, -center.y, -center.z);
        for (int i = 0; i < d.limb.parts.size(); i++) {
            var part = d.limb.parts.get(i);
            var current = part.storePose();
            boolean visible = part.visible;
            part.loadPose(d.poses[i]);
            part.visible = true;
            part.render(pose, out, light, OverlayTexture.NO_OVERLAY);
            part.loadPose(current);
            part.visible = visible;
        }
        pose.popPose();
    }

    @SubscribeEvent
    public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Body body : Gore.CORPSES) {
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(body.pos.add(0, 0.5, 0)));
            draw(body, pose, buffers, camera, light, OverlayTexture.NO_OVERLAY);
        }
        float partial = event.getPartialTick();
        for (Debris d : Gore.DEBRIS) {
            Vec3 at = d.old.lerp(d.pos, partial);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 0.1, 0)));
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(d.texture));
            if (d.limb != null) {
                limb(d, pose, out, at.subtract(camera), light, partial);
                continue;
            }
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y + d.size / 2, at.z - camera.z);
            pose.mulPose(Axis.XP.rotation(Mth.lerp(partial, d.oldAngle, d.angle)));
            for (Debris.Cube c : d.cubes)
                for (int f = 0; f < 6; f++)
                    Cubes.face(out, pose, c.x() - d.size / 2, c.y() - d.size / 2, c.z() - d.size / 2, d.size, f,
                        c.color(), 0.5f, 0.5f, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        Guts.render(mc.level, pose, buffers, camera);
        Blood.render(mc.level, pose, buffers, camera, partial);
        buffers.endBatch();
    }
}
