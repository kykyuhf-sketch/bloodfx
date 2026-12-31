package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Random;

/** Анімації перенесені з браузерної гри: ті самі точки й ключові кадри, тільки в 3D. */
final class StickmanRenderer extends EntityRenderer<Stickman> {
    StickmanRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(Stickman entity) {
        return Brush.WHITE;
    }

    @Override
    public void render(Stickman e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.hidden()) return;
        boolean dead = e.deathTime > 0 || e.isDeadOrDying();
        float facing = dead ? e.corpseYaw() : Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-facing - 90));
        float unit = e.kind().scale / 32f;
        pose.scale(unit, unit, unit);
        Brush b = new Brush(pose, buffers, light);
        if (dead) corpse(b, e, (e.deathTime + partial) / 20f);
        else alive(b, e, partial);
        pose.popPose();
        if (!dead && !e.guard()) healthBar(e, pose, buffers);
        super.render(e, yaw, partial, pose, buffers, light);
    }

    private static int skin(Stickman e) {
        return e.team() == 0 ? 0x15191D : 0x7D1C16;
    }

    private void alive(Brush b, Stickman e, float partial) {
        b.overlay = e.hurtTime > 0 ? OverlayTexture.pack(OverlayTexture.u(0.8f), OverlayTexture.v(false)) : OverlayTexture.NO_OVERLAY;
        float age = e.tickCount + partial;
        boolean moving = e.walkAnimation.speed(partial) > 0.08f;
        float a = (age - e.attackStart) / Stickman.ATTACK_TICKS;
        if (a < 0 || a >= 1) a = 0;
        figure(b, e.kind(), e.kind(), skin(e), e.team(), age + e.getId(), moving, e.walkAnimation.position(partial) * 1.3f, a);

        float sh = 2 + (a > .45f && a < .8f ? 6 : 0);
        if (e.bag() > 0) {
            float r = 5 + e.bag() * 3;
            b.cube(-7 - r / 2, 30, 0, r * 1.4f, r * 1.7f, r * 1.4f, 0x8A6A3C);
            for (int i = 0; i < e.bag(); i++) b.cube(-11 - r / 2 + i * 4, 31 + r, (i % 2) * 3 - 1, 4, 4, 4, 0xF2C230);
        }
        // стріли, що стирчать
        Random r = new Random(e.getId());
        for (int i = 0; i < e.arrows(); i++) {
            b.push();
            b.move(sh + 1, 24 + r.nextFloat() * 16, r.nextFloat() * 6 - 3);
            b.turn(r.nextFloat() * .5f - .2f);
            b.arrow(15);
            b.pop();
        }
    }

    /** жива фігура: спільна для бійців, крамаря, гравця та карток */
    static void figure(Brush b, Kind kind, Kind weapon, int c, int team, float age, boolean moving, float ph, float a) {
        float step = moving ? Mth.sin(ph) * 11 : 7;
        float bob = moving ? Math.abs(Mth.cos(ph)) * 2 : Mth.sin(age * 0.12f);

        float lean = a > .45f && a < .8f ? 6 : 0, sh = 2 + lean, hip = 22 - bob;
        float ang = a > 0 ? (a < .45f ? -.5f - a * 3.6f : -2.1f + (a - .45f) * 7) : -.5f;
        float hx = 14 + lean, hy = a > 0 && a < .45f ? 32 + a * 30 : 32;
        if (weapon == Kind.SPEAR) { ang = -.08f; hx = 8 + (a > 0 ? Mth.sin(a * Mth.PI) * 22 : 0); hy = 32; }
        if (weapon == Kind.BOW) { ang = 0; hx = 17; hy = 39; }
        if (weapon == Kind.MAGE) { ang = -1.4f - Mth.sin(a * Mth.PI) * .6f; hy = 30 + Mth.sin(a * Mth.PI) * 16; }

        boolean giant = kind == Kind.GIANT;
        float leg = giant ? 8.5f : 4.2f, arm = giant ? 8 : 4, wide = giant ? 9 : 3;
        // ноги: ступня, коліно, таз
        b.bone(-step, 0, -3.5f, -step * .3f + 3, 11, -3.5f, leg, c);
        b.bone(-step * .3f + 3, 11, -3.5f, 0, hip, -2, leg, c);
        b.bone(step, 0, 3.5f, step * .6f + 4, 11, 3.5f, leg, c);
        b.bone(step * .6f + 4, 11, 3.5f, 0, hip, 2, leg, c);
        b.bone(0, hip, 0, sh, 42 - bob, 0, 5.2f, c);
        b.box(-step - 2, 0, -6, -step + 5, 3, -1, c);
        b.box(step - 2, 0, 1, step + 5, 3, 6, c);
        b.ball(sh, 40 - bob, 0, 3.8f, c);

        if (kind == Kind.MAGE) mageRobe(b, team, sh, 42 - bob, moving ? Mth.sin(ph) * 2 : 0);
        if (giant) giantBody(b, c, team, sh, hip, 42 - bob);

        b.push();
        b.move(sh + 1, 51 - bob, 0);
        b.head(kind, c);
        b.pop();

        // задня рука
        b.bone(sh, 39 - bob, -wide, -8, 34, -wide - 4, arm, c);
        b.bone(-8, 34, -wide - 4, -10, 24, -wide - 5, arm, c);
        if (weapon == Kind.BOW) {
            float px = a > 0 && a < .55f ? 17 - a * 26 : 2;
            b.bone(18, 57, 4, px, 39, 4, .7f, 0xEEEEEE);
            b.bone(px, 39, 4, 18, 21, 4, .7f, 0xEEEEEE);
            if (a > 0 && a < .55f) {
                b.push();
                b.move(px + 34, 39, 4);
                b.spin(Mth.PI);
                b.arrow(34);
                b.pop();
            }
            quiver(b);
        }
        // передня рука зі зброєю
        float ex = (sh + hx) / 2 - 2, ey = (39 + hy) / 2 - 5;
        b.bone(sh, 39 - bob, wide, ex, ey, wide + 4, arm, c);
        b.bone(ex, ey, wide + 4, hx, hy, 6, arm, c);
        b.ball(hx, hy, 6, giant ? 6 : 2.9f, c);
        b.ball(-10, 24, -wide - 5, giant ? 6 : 2.9f, c);
        if (kind == Kind.MAGE) {
            int sleeve = team == 0 ? 0x2E2245 : 0x54121C;
            b.bone(-5, 36, -6, -9.5f, 27, -7.8f, 7, sleeve);
            b.bone(ex, ey, 7, (ex + hx) / 2, (ey + hy) / 2, 6.5f, 7, sleeve);
        }
        if (weapon != null) {
            b.push();
            b.move(hx, hy, 6);
            b.turn(-ang);
            b.weapon(weapon);
            b.pop();
        }
        if (weapon == Kind.SPEAR) {
            b.push();
            b.move(13, 34, -8);
            b.turn(-Mth.HALF_PI);
            b.shield(team == 0 ? 0x2C4F70 : 0x7D1C16);
            b.pop();
        }
    }

    /** довга мантія шарами, що розширюється донизу, накидка, пояс і книга */
    private static void mageRobe(Brush b, int team, float sh, float neck, float sway) {
        int robe = team == 0 ? 0x3A2A58 : 0x6A1824, dark = team == 0 ? 0x241B36 : 0x4A1018, trim = 0xB8913F;
        b.bone(sh, neck - 2, 0, 0, 25, 0, 12, robe);
        b.bone(0, 25, 0, -sway * .4f, 15, 0, 13.5f, robe);
        b.bone(-sway * .4f, 15, 0, -sway, 6, 0, 16, robe);
        b.bone(-sway, 6.5f, 0, -sway, 5, 0, 17.5f, trim);
        // розріз мантії спереду
        b.bone(sh + 6, neck - 4, 0, 6.5f, 25, 0, 2, trim);
        b.bone(6.5f, 25, 0, 8.5f - sway, 7, 0, 2, trim);
        // накидка на плечах
        b.bone(sh, neck - 1, 0, sh - 1, neck - 7, 0, 16, dark);
        b.cube(sh + 7.5f, neck - 5, 0, 1.5f, 3, 3, 0x6FF3FF);
        b.bone(0, 24.5f, 0, 0, 22.5f, 0, 14.5f, 0x4A2F18);
        b.cube(8, 23.5f, 0, 1.5f, 3.5f, 4, trim);
        b.cube(0, 18, 9, 7, 9, 3, 0x5A2A1A);
        b.cube(0, 18, 10.7f, 5, 7, .6f, trim);
    }

    /** широкі груди, живіт, наплічник із шипами, ремінь і пов'язка на стегнах */
    private static void giantBody(Brush b, int c, int team, float sh, float hip, float neck) {
        int iron = 0x5B6066, light = 0x8E969D, leather = 0x4A2F18, cloth = team == 0 ? 0x23384C : 0x54121C;
        b.bone(0, hip, 0, 1, hip + 8, 0, 14, c);
        b.bone(1, hip + 7, 0, sh, neck - 2, 0, 17, c);
        b.ball(sh, neck - 3, -8, 7, c);
        b.ball(sh, neck - 3, 8, 7, c);
        b.ball(sh + 4, neck - 6, -4, 5, c);
        b.ball(sh + 4, neck - 6, 4, 5, c);
        // наплічник
        b.ball(sh, neck, 11, 7.5f, iron);
        b.bone(sh, neck + 5, 11, sh - 1, neck + 12, 14, 2.4f, light);
        b.bone(sh + 3, neck + 4, 13, sh + 6, neck + 10, 16, 2, light);
        b.bone(sh + 8, neck - 1, 9, 8.5f, hip + 3, -8, 3.4f, leather);
        b.bone(0, hip + 1, 0, 0, hip - 2, 0, 16, leather);
        b.cube(9, hip - .5f, 0, 2, 5, 6, light);
        b.box(5, hip - 11, -5, 8, hip - 1, 5, cloth);
        b.box(-8, hip - 9, -6, -5, hip - 1, 6, cloth);
    }

    private static void quiver(Brush b) {
        b.push();
        b.move(-6, 34, -3);
        b.turn(.35f);
        b.box(-4, -13, -4, 4, 11, 4, 0x6B4A2A);
        for (int i = -1; i <= 1; i++) {
            b.bone(0, 10, i * 2.4f, 0, 19, i * 2.4f, 1.2f, 0x8A5A2E);
            b.cube(0, 18, i * 2.4f, 3, 4, .8f, 0xEEEEEE);
        }
        b.pop();
    }

    /** висота блоку під точкою моделі, у пікселях моделі */
    private static float floor(Stickman e, float x, float z) {
        double unit = e.kind().scale / 32.0, yaw = Math.toRadians(e.corpseYaw());
        double wx = e.getX() + (-Math.sin(yaw) * x - Math.cos(yaw) * z) * unit;
        double wz = e.getZ() + (Math.cos(yaw) * x - Math.sin(yaw) * z) * unit;
        float drop = (float) ((Ground.top(e.level(), wx, e.getY(), wz) - e.getY()) / unit);
        float t = e.deathTime / 20f;
        return Math.max(drop, -200 * t * t - 4);
    }

    private void corpse(Brush b, Stickman e, float t) {
        Kind kind = e.kind();
        Random r = new Random(e.seed() * 31L + 7);
        int cause = e.deathCause(), poseId = e.deathPose();
        int c = cause == Stickman.BURN ? 0x3A2A20 : skin(e);
        float big = kind == Kind.GIANT ? .35f : 1;
        float[] v = Poses.sample(poseId, t);

        // відліт тіла назад (від того, хто вбив)
        float push = 0, lift = 0, flip = 0;
        if (cause == Stickman.ARROW || cause == Stickman.SMASH) {
            float power = cause == Stickman.SMASH ? 1.5f : 1;
            float vx = (230 + r.nextFloat() * 130) * power * big, vy = (210 + r.nextFloat() * 120) * power * big;
            float air = 2 * vy / 900f;
            if (t < air) {
                push = vx * t;
                lift = vy * t - 450 * t * t;
                flip = Mth.sin(Mth.PI * t / air) * .9f;
            } else {
                push = vx * air + vx * .6f * (1 - (float) Math.exp(-5 * (t - air))) / 5;
            }
        } else if (poseId == Poses.BACK) {
            push = 55 * Poses.ease(Math.min(1, t / 1.1f));
        }

        // калюжа росте під тілом
        float pool = Math.min(14 + r.nextFloat() * 14, Math.max(0, t - .4f) * 7);
        if (pool > 1) {
            b.push();
            b.move(v[4] - push, floor(e, v[4] - push, 0), 0);
            b.disc(pool * 1.2f, .25f, .7f, 0x3A0101);
            b.disc(pool * .7f, .3f, .9f, 0x560404);
            b.pop();
        }

        dropWeapon(b, e, kind, r, t);
        if (kind == Kind.SPEAR) dropShield(b, e, e.team() == 0 ? 0x2C4F70 : 0x7D1C16, r, t);

        b.push();
        b.move(-push, lift, 0);
        if (flip != 0) {
            b.move(0, 20, 0);
            b.turn(flip);
            b.move(0, -20, 0);
        }
        // кожна частина тіла лягає на свій блок
        float settle = Math.min(1, t);
        for (int j = 0; j < 14; j += 2) v[j + 1] += floor(e, v[j] - push, 0) * settle;
        boolean giant = kind == Kind.GIANT;
        float thick = giant ? 8 : 4.2f;
        // товсті кінцівки не тонуть у блоці
        if (giant) for (int j = 0; j < 14; j += 2) v[j + 1] += 3 * settle;
        float hdx = v[0], hdy = v[1], nx = v[2], ny = v[3], px = v[4], py = v[5];
        float spread = Math.min(1, t) * 5;
        // ноги з колінами
        limb(b, px, py, -2, v[10], v[11], -3.5f - spread, 6, thick, c);
        limb(b, px, py, 2, v[12], v[13], 3.5f + spread, 6, thick, c);
        b.bone(px, py, 0, nx, ny, 0, giant ? 15 : 5.4f, c);
        if (kind == Kind.MAGE) {
            int robe = e.team() == 0 ? 0x3A2A58 : 0x6A1824;
            b.bone(px, py + 2, 0, nx, ny + 2, 0, 12, robe);
            b.bone(px, py + 2, 0, (px + v[10]) / 2, (py + v[11]) / 2 + 2, 0, 15, robe);
        }
        limb(b, nx, ny, -3, v[6], v[7], -6 - spread * 1.6f, -6, thick, c);
        limb(b, nx, ny, 3, v[8], v[9], 6 + spread * 1.6f, -6, thick, c);

        if (e.headOff()) {
            float roll = Math.min(1, t / .8f);
            float x = hdx - 60 * roll;
            float rest = floor(e, x - push, 0) + (kind == Kind.GIANT ? 11 : 8);
            float y = hdy + (rest - hdy) * roll * roll + Mth.sin(roll * Mth.PI) * 30;
            b.push();
            b.move(x, y, roll * (r.nextFloat() * 24 - 12));
            b.turn(roll * Mth.TWO_PI);
            b.head(kind, c);
            b.pop();
            b.cube(nx, ny + 1, 0, 4, 2, 4, 0x7A0404);
        } else {
            b.push();
            b.move(hdx, Math.max(floor(e, hdx - push, 0) + 7, hdy), 0);
            b.turn((float) Math.atan2(hdy - ny, hdx - nx) - Mth.HALF_PI);
            b.head(kind, c);
            if (cause == Stickman.ARROW) {
                b.push();
                b.move(5, 1, 0);
                b.arrow(24);
                b.pop();
                b.cube(7.4f, 1, 0, 1, 4, 4, 0xAA0000);
            }
            b.pop();
        }
        float turn = (float) Math.atan2(ny - py, nx - px) - Mth.HALF_PI;
        for (int i = 0; i < e.arrows(); i++) {
            float q = r.nextFloat();
            b.push();
            b.move(px + (nx - px) * q, py + (ny - py) * q, r.nextFloat() * 6 - 3);
            b.turn(turn);
            b.arrow(15);
            b.pop();
        }
        b.pop();
    }

    /** кінцівка: дуга з "коліном" або "ліктем", як у грі */
    private static void limb(Brush b, float ax, float ay, float az, float bx, float by, float bz, float bend, float w, int color) {
        b.curve(ax, ay, az, (ax + bx) / 2 + bend, (ay + by) / 2 - (Math.abs(ay - by) < 6 ? 0 : 3), (az + bz) / 2, bx, by, bz, w, color);
        b.ball(bx, by, bz, w * .7f, color);
    }

    /** зброя випадає з руки й лягає плазом: висота рахується по всій її довжині */
    private static void dropWeapon(Brush b, Stickman e, Kind kind, Random r, float t) {
        float vx = -(40 + r.nextFloat() * 60), vy = 120 + r.nextFloat() * 80, va = 5 + r.nextFloat() * 5;
        float x = 14, y = 32, angle = 0, side = 9, step = .025f;
        // половина товщини лежачої зброї та її кінці вздовж руків'я
        float thick = switch (kind) { case GIANT -> 12; case MAGE -> 5; case SPEAR -> 3.5f; default -> 3; };
        float from = switch (kind) { case SPEAR -> -22; case MAGE -> -16; case SWORD -> -10; default -> -5; };
        float to = switch (kind) { case SPEAR -> 57; case GIANT -> 46; case MAGE -> 42; case SWORD -> 38; case BOW -> 12; default -> 23; };
        for (float s = 0; s < Math.min(t, 4); s += step) {
            vy -= 700 * step;
            x += vx * step;
            y += vy * step;
            angle += va * step;
            if (vy > 0 || y > 60) continue;
            float flat = Math.round(angle / Mth.PI) * Mth.PI, dir = Mth.cos(flat) >= 0 ? 1 : -1;
            float rest = Math.max(floor(e, x + dir * from, side), floor(e, x + dir * to, side));
            rest = Math.max(rest, floor(e, x + dir * (from + to) / 2, side)) + thick;
            if (y < rest) {
                y = rest;
                vy = -vy * .3f;
                vx *= .5f;
                va *= .4f;
                if (Math.abs(vy) < 45) {
                    angle = flat;
                    break;
                }
            }
        }
        b.push();
        b.move(x, y, side);
        b.turn(angle);
        b.roll(Mth.HALF_PI * Math.min(1, t / .45f));
        b.weapon(kind);
        b.pop();
    }

    /** щит Капітана: падає плазом, котиться або лишається стояти, спершись на ребро */
    private static void dropShield(Brush b, Stickman e, int color, Random r, float t) {
        int mode = r.nextInt(3);
        float speed = mode == 1 ? 90 + r.nextFloat() * 130 : 25 + r.nextFloat() * 60;
        float x = 13 - speed * (1 - (float) Math.exp(-1.2f * t)) / 1.2f;
        float fall = Math.min(1, t / .55f);
        float ground = Math.max(floor(e, x, -10), Math.max(floor(e, x - 11, -10), floor(e, x + 11, -10)));
        float y = 34 - (31 - ground) * fall * fall;
        b.push();
        if (mode == 0 || mode == 1 && t > 1.6f) {
            float k = mode == 0 ? fall : Math.min(1, (t - 1.6f) / .5f);
            float since = Math.max(0, t - (mode == 0 ? .55f : 2.1f));
            float wobble = (float) Math.exp(-2.2f * since) * (since > 0 ? .45f : 0);
            float yy = mode == 0 ? y : ground + 13 - 10 * k;
            b.move(x, yy, -10);
            b.roll((1 - k) * (mode == 0 ? 7 : Mth.HALF_PI) + Mth.sin(since * 18) * wobble);
            b.turn(Mth.cos(since * 18) * wobble);
        } else if (mode == 1) {
            b.move(x, Math.max(ground + 13, y), -10);
            b.roll(Mth.HALF_PI + Mth.sin(t * 7) * .07f);
            b.spin((13 - x) / 13);
        } else {
            float stop = Math.min(1, t / 1.5f);
            b.move(x, ground + 13 - 1.5f * stop + (1 - fall) * 20, -10);
            b.roll(Mth.HALF_PI - .3f * stop);
        }
        b.shield(color);
        b.pop();
    }

    private void healthBar(Stickman e, PoseStack pose, MultiBufferSource buffers) {
        if (entityRenderDispatcher.distanceToSqr(e) > 40 * 40) return;
        float part = Math.max(0, e.getHealth() / e.getMaxHealth());
        pose.pushPose();
        pose.translate(0, e.kind().scale * 2.2f, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(1 / 32f, 1 / 32f, 1 / 32f);
        Brush b = new Brush(pose, buffers, LightTexture.FULL_BRIGHT);
        b.box(-15, -2.5f, -.2f, 15, 2.5f, .2f, 0x000000);
        float right = -14 + 28 * part;
        b.box(-14, -1.5f, -.6f, right, 1.5f, .6f, e.team() == 0 ? 0x6EDE5C : 0xFF5A4A);
        pose.popPose();
    }
}
