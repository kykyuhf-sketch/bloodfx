package com.breachline;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Магазин (B): зліва зброя, посередині скіни, справа рукавички. */
public final class ShopScreen extends Screen {
    private static final String[] GOODS = {
        "ПП «Шершень» $1200", "Дробовик «Таран» $1800", "Гвинтівка «Сокіл» $2700",
        "Снайперка «Голка» $4750", "Граната $300", "Пістолет П-9 $200"};
    private static final String[] SKINS = {"Заводський", "Пісок", "Рубін", "Лазур"};
    private static final String[] GLOVES = {"Чорні", "Багряні", "Лісові", "Неонові"};

    ShopScreen() {
        super(Component.literal("Магазин"));
    }

    private void column(String[] names, int x, int action) {
        for (int i = 0; i < names.length; i++) {
            int index = i;
            addRenderableWidget(Button.builder(Component.literal(names[i]),
                    b -> Net.CHANNEL.sendToServer(new Net.Action(action, index)))
                    .bounds(x, 55 + i * 24, 130, 20).build());
        }
    }

    @Override
    protected void init() {
        column(GOODS, width / 2 - 200, Net.BUY);
        column(SKINS, width / 2 - 65, Net.SKIN);
        column(GLOVES, width / 2 + 70, Net.GLOVE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        int money = minecraft.player == null ? 0 : minecraft.player.experienceLevel;
        graphics.drawCenteredString(font, "МАГАЗИН   Гроші: $" + money, width / 2, 18, 0x80FF80);
        graphics.drawCenteredString(font, "Зброя", width / 2 - 135, 40, 0xFFFFFF);
        graphics.drawCenteredString(font, "Скін зброї", width / 2, 40, 0xFFFFFF);
        graphics.drawCenteredString(font, "Рукавички", width / 2 + 135, 40, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
