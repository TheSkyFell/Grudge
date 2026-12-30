package com.mintmachine.grudge.mixin;

import com.mintmachine.grudge.invasion.StormAreas;
import com.mintmachine.grudge.nemesis.NemesisSystem;

import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The storm over an invasion keeps the sun off the undead, as a real thunderstorm does ({@link StormAreas}). A nemesis
 * has got over it.
 */
@Mixin(Mob.class)
abstract class MobSunBurnMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void grudge$storm(CallbackInfoReturnable<Boolean> callback) {
        Mob self = (Mob) (Object) this;
        if (StormAreas.shade(self) || NemesisSystem.isNemesis(self)) {
            callback.setReturnValue(false);
        }
    }
}
