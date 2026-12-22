package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.ShaderFill;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    // At this point world post-processing/upscaling has finished. The HUD has not yet started.
    @Inject(method="render", at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/hud/InGameHud;render(Lnet/minecraft/client/gui/DrawContext;F)V"))
    private void mentalitygm$composite(float tick, long time, boolean render, CallbackInfo ci){ShaderFill.flush();}
}
