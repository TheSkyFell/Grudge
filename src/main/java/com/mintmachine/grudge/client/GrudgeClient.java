package com.mintmachine.grudge.client;

import com.mintmachine.grudge.Grudge;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws a nemesis's scars. */
@Mod(value = Grudge.MOD_ID, dist = Dist.CLIENT)
public final class GrudgeClient {
    public GrudgeClient(IEventBus modBus) {
        modBus.addListener(GrudgeClient::addLayers);
    }

    private static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : event.getEntityTypes()) {
            EntityRenderer<?> renderer = event.getRenderer(type);
            if (renderer instanceof LivingEntityRenderer<?, ?> living
                    && (living.getModel() instanceof HumanoidModel<?>
                            || living.getModel() instanceof IllagerModel<?>)) {
                add(living);
            }
        }
    }

    private static <T extends LivingEntity, M extends EntityModel<T>> void add(LivingEntityRenderer<T, M> renderer) {
        renderer.addLayer(new ScarLayer<>(renderer));
    }
}
