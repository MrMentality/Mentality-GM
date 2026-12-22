package com.mentality.glowingmobs;

import net.minecraft.entity.Entity;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/** HP, absorption and frozen state always come from the client. Private singleplayer may supply
 * exact poison/wither style bits; network games use only actually received client effects. */
final class HeartOverlay {
    private static final Identifier ICONS=new Identifier("minecraft","textures/gui/icons.png");
    private static final RenderLayer LAYER=RenderLayer.getTextSeeThrough(ICONS);
    private HeartOverlay(){}
    static HeartLayout.Health read(Entity entity){
        if(!(entity instanceof LivingEntity e) || (!(e instanceof MobEntity)&&!(e instanceof PlayerEntity)) || !e.isAlive()||e.isRemoved())return null;
        int flags=LocalHeartEffects.preferKnown(LocalHeartEffects.read(e),e.hasStatusEffect(StatusEffects.POISON),e.hasStatusEffect(StatusEffects.WITHER));
        var style=HeartLayout.style((flags&LocalHeartEffects.POISON)!=0,(flags&LocalHeartEffects.WITHER)!=0,e.isFrozen());
        return HeartLayout.of(e.getHealth(),e.getMaxHealth(),e.getAbsorptionAmount(),style,e.getWorld().getLevelProperties().isHardcore());
    }
    static String number(HeartLayout.Health h){
        String text=I18n.translate("mentalitygm.ui.health.exact",HeartLayout.amount(h.current()),HeartLayout.amount(h.max()));
        return h.absorption()>0?text+" +"+HeartLayout.amount(h.absorption()):text;
    }
    static void draw(DrawContext ctx,net.minecraft.client.font.TextRenderer font,HeartLayout.Health health,HeartLayout.Rect box,String number){
        var pose=ctx.getMatrices().peek().getPositionMatrix();
        if(number!=null){
            ctx.fill(box.x(),box.y(),box.x()+box.w(),box.y()+box.h(),0xBF111923);
            var vertices=ctx.getVertexConsumers().getBuffer(LAYER);
            int y=box.y()+(box.h()-9)/2;
            icon(vertices,pose,box.x()+1,y,16,health.atlasV());
            icon(vertices,pose,box.x()+1,y,health.style().atlasU(false),health.atlasV());
            ctx.drawTextWithShadow(font,number,box.x()+12,box.y()+(box.h()-font.fontHeight)/2,0xFFF3F5FA);
            return;
        }
        // One GUI batch per group rather than a GPU draw / texture bind for each heart.
        var vertices=ctx.getVertexConsumers().getBuffer(LAYER);
        for(int row=0;row<health.rows();row++){
            int length=health.inRow(row);
            int start=box.x()+(box.w()-(length*8+1))/2, y=box.y()+(health.rows()-1-row)*9;
            // Last-to-first like the HUD; a 9px sprite shares one column with its neighbour.
            for(int col=length-1;col>=0;col--){
                int index=row*10+col, x=start+col*8;icon(vertices,pose,x,y,16,health.atlasV());
                var fill=health.fillAt(index);
                if(fill!=HeartLayout.Fill.EMPTY)icon(vertices,pose,x,y,health.typeAt(index).atlasU(fill==HeartLayout.Fill.HALF),health.atlasV());
            }
        }
    }
    private static void icon(VertexConsumer b,Matrix4f m,int x,int y,int u,int v){
        float u0=u/256f,u1=(u+9)/256f,v0=v/256f,v1=(v+9)/256f;
        vertex(b,m,x,y+9,u0,v1);vertex(b,m,x+9,y+9,u1,v1);
        vertex(b,m,x+9,y,u1,v0);vertex(b,m,x,y,u0,v0);
    }
    private static void vertex(VertexConsumer b,Matrix4f m,int x,int y,float u,float v){
        b.vertex(m,x,y,0).color(255,255,255,255).texture(u,v).light(LightmapTextureManager.MAX_LIGHT_COORDINATE).next();
    }
}
