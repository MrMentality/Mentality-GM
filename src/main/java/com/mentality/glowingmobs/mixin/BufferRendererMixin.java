package com.mentality.glowingmobs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mentality.glowingmobs.RenderCompatibility;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** All normal and Iris-batched outline layers share this GPU draw after their target has been bound. */
@Mixin(BufferRenderer.class)
abstract class BufferRendererMixin {
    @WrapOperation(method = "drawWithGlobalProgramInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gl/VertexBuffer;draw(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/gl/ShaderProgram;)V"), require = 0)
    private static void mentalitygl$targetViewport(VertexBuffer vertices, Matrix4f modelView, Matrix4f projection,
                                                   ShaderProgram shader, Operation<Void> vanilla) {
        if (!RenderCompatibility.inOutlinePhase()) {
            vanilla.call(vertices, modelView, projection, shader);
            return;
        }
        var target = MinecraftClient.getInstance().worldRenderer.getEntityOutlinesFramebuffer();
        RenderCompatibility.drawNativeOutline(target, () -> vanilla.call(vertices, modelView, projection, shader));
    }
}
