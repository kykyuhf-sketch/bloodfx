package com.coalclans;

/** Типи бійців. Ціни такі самі, як у браузерній версії. */
public enum Kind {
    MINER("Копач", 60, 16, 2f, 0.27, 1.8, 20, 0.85f),
    SWORD("Рубака", 70, 36, 4f, 0.32, 2.0, 14, 0.85f),
    SPEAR("Списник", 150, 80, 4f, 0.30, 2.8, 19, 0.85f),
    BOW("Лучник", 90, 16, 4f, 0.27, 14.0, 32, 0.85f),
    MAGE("Чаклун", 280, 22, 4f, 0.24, 12.0, 52, 0.85f),
    GIANT("Велетень", 550, 270, 6f, 0.24, 3.2, 31, 1.4f),
    MINION("Приспішник", 0, 11, 3f, 0.36, 1.8, 14, 0.65f);

    final String title;
    final int cost, hp, cooldown;
    final float damage, scale;
    final double speed, range;

    Kind(String title, int cost, int hp, float damage, double speed, double range, int cooldown, float scale) {
        this.title = title;
        this.cost = cost;
        this.hp = hp;
        this.damage = damage;
        this.speed = speed;
        this.range = range;
        this.cooldown = cooldown;
        this.scale = scale;
    }

    static Kind of(int i) {
        return values()[Math.floorMod(i, values().length)];
    }
}
