package com.nightfall;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A yellowed page with one diary entry. */
class NoteScreen extends Screen {
    private final int index;

    NoteScreen(int index) {
        super(Component.literal(Lore.TITLES[index]));
        this.index = index;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Закрити"), b -> onClose())
            .bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        int w = Math.min(260, width - 20), left = (width - w) / 2;
        g.fill(left, 16, left + w, height - 38, 0xFFD8C9A3);
        g.fill(left + 4, 20, left + w - 4, height - 42, 0xFFE6D9B8);
        g.drawString(font, title, (width - font.width(title)) / 2, 28, 0x5A1010, false);
        int y = 46;
        for (FormattedCharSequence line : font.split(Component.literal(Lore.NOTES[index]), w - 24)) {
            g.drawString(font, line, left + 12, y, 0x2A1E14, false);
            y += 11;
        }
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
