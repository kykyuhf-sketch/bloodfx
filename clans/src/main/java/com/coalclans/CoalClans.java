package com.coalclans;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.eventbus.api.IEventBus;

@Mod(CoalClans.ID)
public class CoalClans {
    public static final String ID = "coalclans";

    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);

    static final RegistryObject<EntityType<Stickman>> STICKMAN = ENTITIES.register("stickman",
        () -> EntityType.Builder.of(Stickman::new, MobCategory.MISC).sized(0.6f, 1.7f).clientTrackingRange(10).build("stickman"));
    static final RegistryObject<EntityType<Statue>> STATUE = ENTITIES.register("statue",
        () -> EntityType.Builder.of(Statue::new, MobCategory.MISC).sized(1.6f, 4.2f).clientTrackingRange(10).build("statue"));

    static final RegistryObject<EntityType<Merchant>> MERCHANT = ENTITIES.register("merchant",
        () -> EntityType.Builder.of(Merchant::new, MobCategory.MISC).sized(0.7f, 1.8f).clientTrackingRange(10).build("merchant"));

    public CoalClans() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        bus.addListener(this::attributes);
        Net.register();
        MinecraftForge.EVENT_BUS.register(Battle.class);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(STICKMAN.get(), Stickman.attributes().build());
        event.put(STATUE.get(), Statue.attributes().build());
        event.put(MERCHANT.get(), net.minecraft.world.entity.Mob.createMobAttributes().build());
    }
}
