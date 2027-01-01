package com.breachline;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(BreachLine.ID)
public final class BreachLine {
    public static final String ID = "breachline";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    static final RegistryObject<Block> CHARGE = BLOCKS.register("charge", ChargeBlock::new);
    static final RegistryObject<Block> SPLAT = BLOCKS.register("splat", SplatBlock::new);

    static final RegistryObject<SoundEvent> SHOT_PISTOL = sound("shot_pistol");
    static final RegistryObject<SoundEvent> SHOT_RIFLE = sound("shot_rifle");
    static final RegistryObject<SoundEvent> SHOT_SHOTGUN = sound("shot_shotgun");
    static final RegistryObject<SoundEvent> SHOT_SNIPER = sound("shot_sniper");
    static final RegistryObject<SoundEvent> RELOAD = sound("reload");
    static final RegistryObject<SoundEvent> BEEP = sound("beep");
    static final RegistryObject<SoundEvent> PLANTED = sound("planted");
    static final RegistryObject<SoundEvent> DEFUSED = sound("defused");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    // урон, затримка (тіки), набої, перезарядка (тіки), розкид, дробинок, черга, приціл
    static final RegistryObject<Item> P9 = gun("p9", 6f, 4, 15, 30, 0.012, 1, false, false);
    static final RegistryObject<Item> HORNET = gun("hornet", 4f, 2, 30, 40, 0.035, 1, true, false);
    static final RegistryObject<Item> FALCON = gun("falcon", 7f, 3, 30, 48, 0.018, 1, true, false);
    static final RegistryObject<Item> RAM = gun("ram", 3.5f, 17, 7, 55, 0.08, 9, false, false);
    static final RegistryObject<Item> NEEDLE = gun("needle", 30f, 27, 5, 64, 0.07, 1, false, true);
    static final RegistryObject<Item> KNIFE = ITEMS.register("knife",
            () -> new SwordItem(Tiers.IRON, 4, -1.6f, new Item.Properties()));
    static final RegistryObject<Item> FRAG = ITEMS.register("frag",
            () -> new FragItem(new Item.Properties().stacksTo(3)));

    static final RegistryObject<EntityType<Soldier>> SOLDIER = ENTITIES.register("soldier",
            () -> EntityType.Builder.<Soldier>of(Soldier::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("soldier"));
    static final RegistryObject<EntityType<Grenade>> GRENADE = ENTITIES.register("grenade",
            () -> EntityType.Builder.<Grenade>of(Grenade::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f).clientTrackingRange(8).updateInterval(10).build("grenade"));

    static java.util.Collection<RegistryObject<Item>> items() {
        return ITEMS.getEntries();
    }

    private static RegistryObject<Item> gun(String name, float damage, int delay, int mag, int reload,
                                            double spread, int pellets, boolean auto, boolean scope) {
        return ITEMS.register(name, () -> new GunItem(damage, delay, mag, reload, spread, pellets, auto, scope));
    }

    public BreachLine() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        SOUNDS.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::tabs);
        Net.register();
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(SOLDIER.get(), Soldier.attributes().build());
    }

    private void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.COMBAT) return;
        for (RegistryObject<Item> item : ITEMS.getEntries()) event.accept(item);
    }
}
