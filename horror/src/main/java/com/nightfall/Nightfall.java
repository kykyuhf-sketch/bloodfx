package com.nightfall;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(Nightfall.ID)
public class Nightfall {
    public static final String ID = "nightfall";

    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    static final RegistryObject<EntityType<Stalker>> STALKER = ENTITIES.register("stalker",
        () -> EntityType.Builder.of(Stalker::new, MobCategory.MONSTER).sized(0.8f, 2.9f).build("stalker"));
    static final RegistryObject<EntityType<Crawler>> CRAWLER = ENTITIES.register("crawler",
        () -> EntityType.Builder.of(Crawler::new, MobCategory.MONSTER).sized(1.2f, 0.9f).build("crawler"));
    static final RegistryObject<EntityType<Wraith>> WRAITH = ENTITIES.register("wraith",
        () -> EntityType.Builder.of(Wraith::new, MobCategory.MONSTER).sized(0.7f, 2.1f).build("wraith"));

    static final RegistryObject<EntityType<Hybrid>> HYBRID = ENTITIES.register("hybrid",
        () -> EntityType.Builder.of(Hybrid::new, MobCategory.MONSTER).sized(1.1f, 3.4f).build("hybrid"));
    static final RegistryObject<Item> HYBRID_EGG = ITEMS.register("hybrid_spawn_egg",
        () -> new ForgeSpawnEggItem(HYBRID, 0x2A0A0E, 0xD0C6AC, new Item.Properties()));
    static final RegistryObject<Item> STALKER_EGG = ITEMS.register("stalker_spawn_egg",
        () -> new ForgeSpawnEggItem(STALKER, 0x746C64, 0xD0C6AC, new Item.Properties()));
    static final RegistryObject<Item> CRAWLER_EGG = ITEMS.register("crawler_spawn_egg",
        () -> new ForgeSpawnEggItem(CRAWLER, 0x8A7C72, 0xFFC828, new Item.Properties()));
    static final RegistryObject<Item> WRAITH_EGG = ITEMS.register("wraith_spawn_egg",
        () -> new ForgeSpawnEggItem(WRAITH, 0x221E24, 0xAAE1FF, new Item.Properties()));

    static final RegistryObject<SoundEvent> STALKER_AMBIENT = sound("stalker_ambient");
    static final RegistryObject<SoundEvent> CRAWLER_AMBIENT = sound("crawler_ambient");
    static final RegistryObject<SoundEvent> WRAITH_AMBIENT = sound("wraith_ambient");
    static final RegistryObject<SoundEvent> HURT = sound("hurt");
    static final RegistryObject<SoundEvent> DEATH = sound("death");
    static final RegistryObject<SoundEvent> HEARTBEAT = sound("heartbeat");
    static final RegistryObject<SoundEvent> SCREAM = sound("scream");

    static final RegistryObject<SoundEvent> CHEW = sound("chew");
    static final RegistryObject<SoundEvent> ROAR = sound("roar");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    public Nightfall() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        SOUNDS.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::placements);
        bus.addListener(this::tabs);
        Net.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(STALKER.get(), Stalker.attributes().build());
        event.put(CRAWLER.get(), Crawler.attributes().build());
        event.put(WRAITH.get(), Wraith.attributes().build());
        event.put(HYBRID.get(), Hybrid.attributes().build());
    }

    private void placements(SpawnPlacementRegisterEvent event) {
        event.register(STALKER.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(CRAWLER.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(WRAITH.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    private void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(STALKER_EGG);
            event.accept(CRAWLER_EGG);
            event.accept(WRAITH_EGG);
            event.accept(HYBRID_EGG);
        }
    }
}
