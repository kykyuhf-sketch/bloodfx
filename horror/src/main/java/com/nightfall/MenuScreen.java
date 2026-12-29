package com.nightfall;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** Characters with live 3D models, the story, found notes and the settings. */
class MenuScreen extends Screen {
    private static final int CHARACTERS = 0, STORY = 1, NOTES = 2, SURVIVE = 3;
    private int tab = CHARACTERS, selected;
    private final LivingEntity[] models = new LivingEntity[4];

    MenuScreen() {
        super(Component.literal("NIGHTFALL"));
    }

    private void button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void show(int newTab) {
        tab = newTab;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        EntityType<?>[] types = {Nightfall.CRAWLER.get(), Nightfall.WRAITH.get(), Nightfall.STALKER.get(), Nightfall.HYBRID.get()};
        for (int i = 0; i < 4; i++)
            if (models[i] == null) models[i] = (LivingEntity) types[i].create(minecraft.level);
        int left = width / 2 - 150;
        button("Персонажі", left, 22, 72, () -> show(CHARACTERS));
        button("Сюжет", left + 76, 22, 72, () -> show(STORY));
        button("Записки", left + 152, 22, 72, () -> show(NOTES));
        button("Виживання", left + 228, 22, 72, () -> show(SURVIVE));
        if (tab == STORY)
            button("Кров і органи: " + (ClientConfig.GORE.get() ? "увімк." : "вимк."), width / 2 - 75, height - 54, 150, () -> {
                ClientConfig.GORE.set(!ClientConfig.GORE.get());
                ClientConfig.GORE.save();
                rebuildWidgets();
            });
        if (tab == SURVIVE)
            button("Пережити ніч", width / 2 - 75, height - 54, 150, () -> {
                minecraft.player.connection.sendChat("ніч");
                onClose();
            });
        if (tab == CHARACTERS)
            for (int i = 0; i < (ClientStory.stage >= 5 ? 4 : 3); i++) {
                int n = i;
                button(Lore.NAMES[i], left, 50 + i * 24, 90, () -> selected = n);
            }
        if (tab == NOTES) {
            int s = ClientStory.stage;
            int found = s >= 6 ? 6 : s >= 4 ? 5 : s + (s > 0 ? 1 : 0);
            for (int i = 0; i < 6; i++) {
                int n = i;
                if (i < found) button(Lore.TITLES[i], width / 2 - 100, 48 + i * 22, 200, () -> minecraft.setScreen(new NoteScreen(n)));
            }
        }
        boolean running = ClientStory.stage >= 1 && ClientStory.stage <= 5;
        button(running ? "Зупинити сюжет" : "Почати (ад)", left, height - 30, 146, () -> {
            minecraft.player.connection.sendChat(running ? "стоп" : "ад");
            onClose();
        });
        button("Скрімери: " + (ClientConfig.SCREAMERS.get() ? "увімк." : "вимк."), left + 154, height - 30, 146, () -> {
            ClientConfig.SCREAMERS.set(!ClientConfig.SCREAMERS.get());
            ClientConfig.SCREAMERS.save();
            rebuildWidgets();
        });
    }

    private int text(GuiGraphics g, String text, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(Component.literal(text), w)) {
            g.drawString(font, line, x, y, color);
            y += 11;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.fill(width / 2 - 158, 4, width / 2 + 158, height - 4, 0xE00A0A12);
        g.drawCenteredString(font, title, width / 2, 9, 0x55CCFF);
        int left = width / 2 - 150;
        if (tab == CHARACTERS) {
            LivingEntity model = models[selected];
            if (model != null) {
                int scale = Math.max(20, Math.min(50, (height - 110) / 3));
                int x = left + 140, y = height - 45;
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y, scale, x - mouseX, y - scale * 2 - mouseY, model);
            }
            g.drawString(font, Lore.NAMES[selected], left + 195, 52, 0xFF5555);
            text(g, Lore.ABOUT[selected], left + 195, 66, 105, 0xCCCCCC);
        } else if (tab == STORY) {
            int y = text(g, "Вересівка замовкла за три ночі. Копач, дружина лісника і сам лісник стали тим, чим не мали. "
                + "Синій вогник веде крізь темряву до місць, де це сталося. Знайдіть записи й подаруйте їм спокій.",
                left + 8, 52, 284, 0xCCCCCC) + 8;
            for (int i = 0; i < 3; i++) {
                String state = ClientStory.stage > i + 1 ? "пройдено" : ClientStory.stage == i + 1 ? "зараз" : "попереду";
                g.drawString(font, "Розділ " + (i + 1) + ". " + Lore.PLACES[i] + " (" + state + ")", left + 8, y,
                    ClientStory.stage == i + 1 ? 0x55CCFF : 0x999999);
                y += 12;
            }
        } else if (tab == SURVIVE) {
            int y = 50;
            for (String tip : new String[] {
                    "Сталкер завмирає, поки на нього дивишся. Не повертайся спиною.",
                    "Схопив: 15 разів ENTER за 8 секунд, інакше відірве кінцівку.",
                    "Повзун лазить по стінах: бий його, коли він стрибає.",
                    "Плакальниця насилає темряву: тримай дистанцію між ударами.",
                    "Ніч: стукіт = зачини ті двері, пішов = відчини. Двері їдять енергію.",
                    "О 06:00 Сталкер стає смертним. Убий його."})
                y = text(g, "• " + tip, left + 8, y, 284, 0xCCCCCC) + 2;
        } else if (ClientStory.stage == 0) {
            g.drawCenteredString(font, "Записок ще немає", width / 2, 60, 0x999999);
        }
        super.render(g, mouseX, mouseY, partial);
    }
}
