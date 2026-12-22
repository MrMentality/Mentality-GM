package com.mentality.glowingmobs.mixin;

import com.mentality.glowingmobs.EntityTextureColor;
import com.mentality.glowingmobs.ShaderFill;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
abstract class LivingLayerMixin {
    @WrapOperation(method="render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/client/render/entity/LivingEntityRenderer;getRenderLayer(Lnet/minecraft/entity/LivingEntity;ZZZ)Lnet/minecraft/client/render/RenderLayer;"))
    private <T extends LivingEntity> RenderLayer mentalitygm$poseHiddenMesh(LivingEntityRenderer<T,?> renderer,T entity,
            boolean body,boolean translucent,boolean outline,Operation<RenderLayer> original,
            @Local(argsOnly=true) MatrixStack matrices,@Local(argsOnly=true) int light){
        RenderLayer vanilla=original.call(renderer,entity,body,translucent,outline);
        if(vanilla==null)ShaderFill.hiddenBody(renderer,entity,matrices,light,false,body,translucent);
        return vanilla;
    }
    @Inject(method="getRenderLayer",at=@At("RETURN"))
    private void mentalitygm$actualSkin(LivingEntity e,boolean body,boolean translucent,boolean outline,
            CallbackInfoReturnable<RenderLayer> ci){EntityTextureColor.observe(e,ci.getReturnValue());}
}
