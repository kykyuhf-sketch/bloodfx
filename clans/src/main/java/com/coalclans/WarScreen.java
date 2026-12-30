package com.coalclans;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

final class WarScreen extends Screen {
    WarScreen() {
        super(Component.literal("Вугільні клани"));
    }

    @Override
    protected void init() {
        int left = width / 2 - 154, top = height / 2 - 62;
        Kind[] kinds = {Kind.MINER, Kind.SWORD, Kind.SPEAR, Kind.BOW, Kind.MAGE, Kind.GIANT};
        for (int i = 0; i < kinds.length; i++) {
            Kind k = kinds[i];
            add(k.title + " §6" + k.cost, left + (i % 3) * 104, top + (i / 3) * 24, 100, Battle.HIRE, k.ordinal(), false);
        }
        add("Відступ", left, top + 58, 100, Battle.ORDER, Statue.RETREAT, false);
        add("Захист", left + 104, top + 58, 100, Battle.ORDER, Statue.DEFEND, false);
        add("Атака", left + 208, top + 58, 100, Battle.ORDER, Statue.ATTACK, false);
        add("Почати битву", left, top + 92, 152, Battle.START, 0, true);
        add("Прибрати", left + 156, top + 92, 152, Battle.STOP, 0, true);
    }

    private void add(String label, int x, int y, int w, int action, int value, boolean close) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            Net.CHANNEL.sendToServer(new Net.Press(action, value));
            if (close) onClose();
        }).bounds(x, y, w, 20).build());
    }

    private String status() {
        if (minecraft == null || minecraft.level == null || minecraft.player == null) return "";
        for (Entity e : minecraft.level.entitiesForRendering()) {
            if (e instanceof Statue s && s.team() == 0 && minecraft.player.getUUID().equals(s.owner())) {
                String[] orders = {"відступ", "захист", "атака"};
                return "Золото: " + s.gold() + "   Наказ: " + orders[Math.max(0, Math.min(2, s.order()))];
            }
        }
        return "Битву не почато";
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 92, 0xD9B45B);
        g.drawCenteredString(font, status(), width / 2, height / 2 - 78, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
