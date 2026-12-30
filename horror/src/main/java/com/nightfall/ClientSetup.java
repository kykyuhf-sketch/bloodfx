package com.nightfall;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid = Nightfall.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    static final KeyMapping MENU_KEY =
        new KeyMapping("key.nightfall.menu", InputConstants.KEY_H, "key.categories.nightfall");

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(MENU_KEY);
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(new ResourceLocation(Nightfall.ID, name), "main");
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        define(event, "stalker", Meshes::stalker);
        define(event, "crawler", Meshes::crawler);
        define(event, "wraith", Meshes::wraith);
        define(event, "hybrid", Meshes::hybrid);
        define(event, "scare_stalker", Meshes::scare_stalker);
        define(event, "scare_wraith", Meshes::scare_wraith);
        define(event, "scare_crawler", Meshes::scare_crawler);
        define(event, "scare_hybrid", Meshes::scare_hybrid);
    }

    private static void define(EntityRenderersEvent.RegisterLayerDefinitions event, String name, Supplier<LayerDefinition> mesh) {
        event.registerLayerDefinition(layer(name), mesh);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        renderer(event, Nightfall.STALKER, "stalker", 0.5f);
        renderer(event, Nightfall.CRAWLER, "crawler", 0.8f);
        renderer(event, Nightfall.WRAITH, "wraith", 0.3f);
        renderer(event, Nightfall.HYBRID, "hybrid", 1.0f);
    }

    private static <T extends Horror> void renderer(EntityRenderersEvent.RegisterRenderers event,
                                                    RegistryObject<EntityType<T>> type, String name, float shadow) {
        event.registerEntityRenderer(type.get(), context -> new Renderer<T>(context, name, shadow));
    }

    private static final class Renderer<T extends Horror> extends MobRenderer<T, HorrorModel<T>> {
        private final ResourceLocation texture;

        Renderer(EntityRendererProvider.Context context, String name, float shadow) {
            super(context, new HorrorModel<T>(context.bakeLayer(layer(name))), shadow);
            texture = new ResourceLocation(Nightfall.ID, "textures/entity/" + name + ".png");
            RenderType eyes = RenderType.eyes(new ResourceLocation(Nightfall.ID, "textures/entity/" + name + "_eyes.png"));
            addLayer(new EyesLayer<T, HorrorModel<T>>(this) {
                @Override
                public RenderType renderType() {
                    return eyes;
                }
            });
        }

        @Override
        protected void scale(T entity, PoseStack pose, float partial) {
            if (entity instanceof Hybrid) pose.scale(1.2f, 1.2f, 1.2f);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return texture;
        }
    }
}
