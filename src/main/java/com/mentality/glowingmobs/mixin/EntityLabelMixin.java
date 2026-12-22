package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.MarkerOverlay;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class EntityLabelMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="shouldRender",at=@At(value="INVOKE",
            target="Lnet/minecraft/entity/Entity;shouldRender(DDD)Z"))
    private boolean mentalitygm$selectedDistance(Entity entity,double x,double y,double z,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (original.call(entity,x,y,z)) return true;
        com.mentality.glowingmobs.Settings.DisplayMode mode=com.mentality.glowingmobs.Settings.displayMode();
        return mode!=com.mentality.glowingmobs.Settings.DisplayMode.MARKER
            && com.mentality.glowingmobs.MentalityGL.outlineColor(net.minecraft.client.MinecraftClient.getInstance(),entity)>=0;
    }

    @Inject(method="renderLabelIfPresent",at=@At("HEAD"),cancellable=true)
    private void mentalitygm$avoidDuplicateName(Entity entity, Text text, MatrixStack matrices,
            VertexConsumerProvider vertices,int light,CallbackInfo ci){
        if(MarkerOverlay.replacesLabel(entity,text))ci.cancel();
    }
}
