package com.mintmachine.grudge.client;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.nemesis.Scar;
import com.mintmachine.grudge.nemesis.Scars;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;

/**
 * Paints the scars over the monster's own model, so they move with whatever moves it. Only on zombies, skeletons,
 * illagers and piglins, whose faces and chests are always at the same place in their texture.
 */
final class ScarLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    ScarLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T mob, float swing, float swingAmount,
            float partialTick, float age, float headYaw, float headPitch) {
        int scars = Scars.of(mob);
        if (scars == 0 || mob.isInvisible()) {
            return;
        }
        // skeletons have a texture half as high
        boolean flat = mob instanceof AbstractSkeleton;
        if (!flat
                && !(mob instanceof Zombie)
                && !(mob instanceof AbstractIllager)
                && !(mob instanceof AbstractPiglin)) {
            return;
        }
        for (Scar scar : Scar.values()) {
            if ((scars & scar.bit()) != 0) {
                ResourceLocation texture =
                        Grudge.id("textures/entity/scars/" + scar.key() + (flat ? "_flat" : "") + ".png");
                getParentModel().renderToBuffer(pose, buffers.getBuffer(getParentModel().renderType(texture)),
                        scar == Scar.HEXED ? LightTexture.FULL_BRIGHT : light,
                        LivingEntityRenderer.getOverlayCoords(mob, 0.0F));
            }
        }
    }
}
