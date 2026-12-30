package com.mintmachine.grudge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mintmachine.grudge.client.MotionView;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

/** A nemesis's roll, for any model. The name above it stays level. */
@Mixin(LivingEntityRenderer.class)
abstract class RollMixin {
    @Inject(
            method =
                    "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL"))
    private void grudge$roll(
            LivingEntity mob,
            PoseStack pose,
            float age,
            float bodyYaw,
            float partialTick,
            float scale,
            CallbackInfo call) {
        MotionView.turn(mob, pose, bodyYaw, partialTick);
    }
}
