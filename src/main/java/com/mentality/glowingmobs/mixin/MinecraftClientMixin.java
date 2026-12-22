package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.MarkerOverlay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
abstract class MinecraftClientMixin {
    @Inject(method="tick",at=@At("HEAD"))
    private void mentalitygm$cullingApi(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        com.mentality.glowingmobs.CullingCompat.initIfPresent((MinecraftClient)(Object)this);
    }

    @Inject(method = "hasOutline", at = @At("RETURN"), cancellable = true)
    private void mentalitygl$includeSelected(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && MarkerOverlay.nativeColor((MinecraftClient)(Object)this, entity) >= 0)
            cir.setReturnValue(true);
    }
}
