package com.mentality.glowingmobs.mixin;

import java.util.concurrent.CompletableFuture;
import com.mentality.glowingmobs.EntityTextureColor;
import net.minecraft.client.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureManager.class)
abstract class TextureManagerMixin {
    @Inject(method="reload",at=@At("HEAD"))
    private void mentalitygm$invalidatePalettes(CallbackInfoReturnable<CompletableFuture<Void>> ci){EntityTextureColor.reload();}
}
