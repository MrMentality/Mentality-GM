package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.MarkerOverlay;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
abstract class InGameHudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void mentalitygm$drawMarkers(DrawContext context, float tickDelta, CallbackInfo ci) {
        MarkerOverlay.drawHud(context);
    }
}
