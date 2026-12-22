package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.RenderCompatibility;
import net.minecraft.client.render.RenderPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Identify the two 1.20.1 lambdas that bind and unbind RenderPhase.OUTLINE_TARGET. */
@Mixin(RenderPhase.class)
abstract class RenderPhaseMixin {
    @Inject(method = "method_34556", at = @At("RETURN"), require = 0)
    private static void mentalitygl$beginOutlineTarget(CallbackInfo ci) {
        RenderCompatibility.setOutlinePhase(true);
    }

    @Inject(method = "method_23524", at = @At("HEAD"), require = 0)
    private static void mentalitygl$endOutlineTarget(CallbackInfo ci) {
        RenderCompatibility.setOutlinePhase(false);
    }
}
