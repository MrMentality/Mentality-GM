package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.SettingsScreen;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
abstract class KeyboardMixin {
    @Shadow @Final private MinecraftClient client;
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void mentalitygm$open(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (window == client.getWindow().getHandle() && action == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_RIGHT_SHIFT
                && client.world != null && client.currentScreen == null && client.getOverlay() == null) {
            client.setScreen(new SettingsScreen(null));
            ci.cancel();
        }
    }
}
