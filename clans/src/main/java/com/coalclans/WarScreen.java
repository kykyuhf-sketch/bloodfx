package com.coalclans;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * Три вигляди: до битви — вибір статуї; біля мага — картки бійців; деінде — лише накази.
 */
final class WarScreen extends Screen {
    private static final Kind[] CARDS = {Kind.MINER, Kind.SWORD, Kind.SPEAR, Kind.BOW, Kind.MAGE, Kind.GIANT};
    private static final String[] COLOR_NAMES = {"синій", "червоний", "зелений", "фіолетовий", "золотий", "бірюзовий"};
    private static final int CARD_W = 64, CARD_H = 100;

    private static int statueKind = Kind.GIANT.ordinal(), color = 0, design = 0;

    private Statue statue;
    private boolean shop;
    private final List<Button> buys = new ArrayList<>();

    WarScreen() {
        super(Component.literal("Вугільні клани"));
    }

    private void look() {
        statue = null;
        shop = false;
        if (minecraft == null || minecraft.level == null || minecraft.player == null) return;
        for (Entity e : minecraft.level.entitiesForRendering()) {
            if (e instanceof Statue s && s.isAlive() && s.team() == 0 && minecraft.player.getUUID().equals(s.owner())) statue = s;
            if (e instanceof Merchant && e.distanceToSqr(minecraft.player) < 8 * 8) shop = true;
        }
    }

    private int cardX(int i) {
        return width / 2 - (CARDS.length * (CARD_W + 4) - 4) / 2 + i * (CARD_W + 4);
    }

    @Override
    protected void init() {
        look();
        buys.clear();
        int mid = width / 2, top = height / 2 - 64;
        if (statue == null) {
            addRenderableWidget(Button.builder(Component.literal("Статуя: " + Kind.of(statueKind).title), b -> {
                statueKind = (statueKind + 1) % CARDS.length;
                rebuildWidgets();
            }).bounds(mid - 154, top + CARD_H + 6, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal(Statue.DESIGNS[design]), b -> {
                design = (design + 1) % Statue.DESIGNS.length;
                rebuildWidgets();
            }).bounds(mid - 50, top + CARD_H + 6, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Колір: " + COLOR_NAMES[color]), b -> {
                color = (color + 1) % COLOR_NAMES.length;
                rebuildWidgets();
            }).bounds(mid + 54, top + CARD_H + 6, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Почати битву"), b -> {
                Net.CHANNEL.sendToServer(new Net.Press(Battle.START, design * 64 + statueKind * 8 + color));
                onClose();
            }).bounds(mid - 100, top + CARD_H + 30, 200, 20).build());
            return;
        }
        if (shop) {
            for (int i = 0; i < CARDS.length; i++) {
                Kind k = CARDS[i];
                Button buy = Button.builder(Component.literal("§6" + k.cost),
                    b -> Net.CHANNEL.sendToServer(new Net.Press(Battle.HIRE, k.ordinal())))
                    .bounds(cardX(i) + 4, top + CARD_H - 22, CARD_W - 8, 18).build();
                buys.add(addRenderableWidget(buy));
            }
        }
        String[] orders = {"Відступ", "Захист", "Атака", "В замок"};
        for (int i = 0; i < orders.length; i++) {
            int order = i;
            addRenderableWidget(Button.builder(Component.literal(orders[i]),
                b -> Net.CHANNEL.sendToServer(new Net.Press(Battle.ORDER, order)))
                .bounds(mid - 154 + i * 78, top + CARD_H + 6, 74, 20).build());
        }
        if (shop) {
            addRenderableWidget(Button.builder(Component.literal("Їжа ×8 — §6" + Battle.FOOD_COST),
                b -> Net.CHANNEL.sendToServer(new Net.Press(Battle.FOOD, 0)))
                .bounds(mid - 154, top + CARD_H + 30, 152, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Припинити битву"), b -> {
            Net.CHANNEL.sendToServer(new Net.Press(Battle.STOP, 0));
            onClose();
        }).bounds(shop ? mid + 2 : mid - 76, top + CARD_H + 30, 152, 20).build());
    }

    @Override
    public void tick() {
        boolean had = statue != null, wasShop = shop;
        look();
        if (had != (statue != null) || wasShop != shop) rebuildWidgets();
        else if (shop) for (int i = 0; i < buys.size(); i++) buys.get(i).active = statue.gold() >= CARDS[i].cost;
    }

    /** маленька 3D-фігурка на картці */
    private void portrait(GuiGraphics g, Kind kind, int x, int y, float scale) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 100);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(-25));
        Lighting.setupForEntityInInventory();
        Brush b = new Brush(pose, g.bufferSource(), LightTexture.FULL_BRIGHT);
        StickmanRenderer.figure(b, kind, kind, 0x15191D, 0, 0, false, 0, 0);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        int mid = width / 2, top = height / 2 - 64;
        g.drawCenteredString(font, title, mid, top - 30, 0xD9B45B);
        String status = statue == null ? "Обери статую й почни битву"
            : shop ? "Золото: " + statue.gold() + "  —  картки бійців"
            : "Золото: " + statue.gold() + ". Картки продає маг біля твоєї статуї";
        g.drawCenteredString(font, status, mid, top - 16, 0xFFFFFF);
        if (statue == null || shop) {
            for (int i = 0; i < CARDS.length; i++) {
                int x = cardX(i);
                boolean chosen = statue == null && CARDS[i].ordinal() == statueKind;
                g.fill(x, top, x + CARD_W, top + CARD_H, chosen ? 0xFFD9B45B : 0xFF6D521C);
                g.fill(x + 2, top + 2, x + CARD_W - 2, top + CARD_H - 2, 0xFFC9BDA0);
                g.drawCenteredString(font, CARDS[i].title, x + CARD_W / 2, top + 6, 0xFFFFFF);
                float scale = CARDS[i] == Kind.GIANT ? .72f : .8f;
                portrait(g, CARDS[i], x + CARD_W / 2 - 4, top + 74, scale);
            }
        }
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
