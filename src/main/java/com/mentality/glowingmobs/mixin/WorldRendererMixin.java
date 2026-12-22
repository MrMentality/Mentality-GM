package com.mentality.glowingmobs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mentality.glowingmobs.MarkerOverlay;
import com.mentality.glowingmobs.ShaderFill;
import com.mentality.glowingmobs.RenderCompatibility;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla silhouette integration; all global render state touched here is restored. */
@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void mentalitygl$beginWorld(MatrixStack matrices, float tickDelta, long limitTime, boolean renderBlockOutline,
                                        Camera camera, GameRenderer gameRenderer, LightmapTextureManager lightmap,
                                        Matrix4f projection, CallbackInfo ci) {
        MarkerOverlay.beginWorld(matrices, tickDelta, camera, projection);
    }

    @Inject(method="render",at=@At("RETURN"))
    private void mentalitygm$publishSelected(MatrixStack matrices, float tick, long limit, boolean outline,
            Camera camera, GameRenderer game, LightmapTextureManager light, Matrix4f projection, CallbackInfo ci) {
        com.mentality.glowingmobs.CullingCompat.finishFrame();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;renderEntity(Lnet/minecraft/entity/Entity;DDDFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;)V"))
    private void mentalitygl$captureModel(WorldRenderer renderer, Entity entity, double x, double y, double z, float tick,
            MatrixStack stack, net.minecraft.client.render.VertexConsumerProvider provider, Operation<Void> original) {
        if(!ShaderFill.capturing()){original.call(renderer,entity,x,y,z,tick,stack,provider);return;}
        ShaderFill.submit(entity,provider,vertices->original.call(renderer,entity,x,y,z,tick,stack,vertices));
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getTeamColorValue()I"))
    private int mentalitygl$outlineColor(Entity entity, Operation<Integer> vanilla) {
        int color = MarkerOverlay.nativeColor(MinecraftClient.getInstance(), entity);
        if (color < 0) return vanilla.call(entity);
        MarkerOverlay.recordNativeOutline();
        return color;
    }

    @WrapOperation(method = "drawEntityOutlinesFramebuffer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gl/Framebuffer;draw(IIZ)V"), require = 0)
    private void mentalitygl$compositeOutline(Framebuffer outline, int width, int height, boolean disableBlend, Operation<Void> vanilla) {
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        if (RenderCompatibility.matchesReducedMainTarget(outline, main, width, height)) {
            vanilla.call(outline, main.viewportWidth, main.viewportHeight, disableBlend);
        } else {
            vanilla.call(outline, width, height, disableBlend);
        }
    }
}
