package com.mentality.glowingmobs;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/** Record the real model's transformed quads and UVs during its original submission; never render an entity twice. */
public final class ShaderFill {
    static final int MAX_QUADS=16384, MAX_TEXTURES=128, STRIDE=8;
    private static final Map<Identifier,Batch> batches=new LinkedHashMap<>();
    private static final Matrix4f projection=new Matrix4f();
    // Aggregate bound also covers a succession of different large textures across frames.
    private static final int MAX_FLOATS=MAX_QUADS*4*STRIDE*2;
    private static int quads, allocated;
    private static boolean active;
    private static java.lang.ref.WeakReference<ClientWorld> world=new java.lang.ref.WeakReference<>(null);
    private ShaderFill() {}
    static final class Batch {
        float[] data=new float[0];
        int size;
        boolean append(float[] quad) {
            if(size+quad.length>data.length) {
                int next=Math.min(MAX_QUADS*4*STRIDE,Math.max(4*STRIDE*4,data.length*2));
                int needed=next-data.length;
                if(needed>MAX_FLOATS-allocated)return false;
                data=Arrays.copyOf(data,next);allocated+=needed;
            }
            System.arraycopy(quad,0,data,size,quad.length);size+=quad.length;return true;
        }
    }
    static void begin(ClientWorld w,Matrix4f proj) {
        active=Settings.enabled() && Settings.displayMode()==Settings.DisplayMode.SHADER && w!=null;
        quads=0;
        if(!active || w!=world.get()) {batches.clear(); allocated=0; ShaderSurface.release();}
        else batches.values().removeIf(b->{if(b.size==0){allocated-=b.data.length;return true;}b.size=0;return false;});
        if(w!=world.get())world=new java.lang.ref.WeakReference<>(w);
        projection.set(proj);
    }
    /** Dynamic scope restricts the invisible mesh hook to this selected entity in the actual world
     * submission. GUI previews, nested entity renders and vanilla feature passes are not redirected. */
    private record Hidden(LivingEntity entity,int rgb){}
    private static Hidden hidden;
    public static boolean capturing(){return active;}
    public static void submit(Entity e,VertexConsumerProvider provider,java.util.function.Consumer<VertexConsumerProvider> original){
        final var previous=hidden;hidden=null;
        try{
            MinecraftClient client=MinecraftClient.getInstance();
            int rgb=MentalityGM.outlineColor(client,e);
            if(rgb<0){original.accept(provider);return;}
            CullingCompat.selected(e);
            Hidden selectedHidden=e instanceof LivingEntity living && MentalityGM.allowHidden(living)
                && living.isInvisibleTo(client.player)?new Hidden(living,rgb):null;
            hidden=selectedHidden;
            original.accept(layer->{
                VertexConsumer live=provider.getBuffer(layer);
                if(quads>=MAX_QUADS)return live;
                Identifier tex=LayerTexture.of(layer);
                // Naturally glowing invisible targets already emit their model to an outline-only
                // layer. Tee those existing quads, preserving vanilla's original outline color.
                if(tex==null && selectedHidden!=null && layer.isOutline())tex=LayerTexture.outlineSkin(layer);
                VertexConsumer copy=recorder(tex,rgb);
                return copy==null?live:VertexConsumers.union(live,copy);
            });
        }finally{hidden=previous;}
    }
    private static VertexConsumer recorder(Identifier texture,int rgb){
        if(texture==null || quads>=MAX_QUADS)return null;
        Batch b=batches.get(texture);
        if(b==null){if(batches.size()>=MAX_TEXTURES)return null;b=new Batch();batches.put(texture,b);}
        return new Capture(b,rgb);
    }
    /** Called exactly where a fully posed LivingEntity model would get its skin. If vanilla
     * chose no layer there will be NO normal render call: submit that same base model only to
     * our bounded CPU recorder. No world vertex provider, flags, feature passes or rerender. */
    public static <T extends LivingEntity> void hiddenBody(LivingEntityRenderer<T,?> renderer,T mob,
            MatrixStack pose,int light,boolean hasVanillaLayer,boolean visible,boolean translucent){
        Hidden current=hidden;
        if(!HiddenMobPolicy.needsPrivateBody(current!=null && current.entity()==mob,hasVanillaLayer,visible,translucent))return;
        VertexConsumer copy=recorder(renderer.getTexture(mob),current.rgb());
        if(copy!=null)renderer.getModel().render(pose,copy,light,OverlayTexture.DEFAULT_UV,1f,1f,1f,1f);
    }
    public static void flush() {
        if(!active || quads==0 || MinecraftClient.getInstance().world!=world.get()
                || !Settings.enabled() || Settings.displayMode()!=Settings.DisplayMode.SHADER) return;
        active=false;
        ShaderSurface.draw(projection,batches);
    }
    private static final class Capture implements VertexConsumer {
        final Batch batch; final float[] face=new float[4*STRIDE]; final float red,green,blue;
        float x,y,z,u,v; int index;
        Capture(Batch batch,int color){this.batch=batch;red=(color>>16&255)/255f;green=(color>>8&255)/255f;blue=(color&255)/255f;}
        public VertexConsumer vertex(double x,double y,double z){this.x=(float)x;this.y=(float)y;this.z=(float)z;return this;}
        public VertexConsumer texture(float u,float v){this.u=u;this.v=v;return this;}
        public VertexConsumer color(int r,int g,int b,int a){return this;}
        public VertexConsumer light(int u,int v){return this;}
        public VertexConsumer overlay(int u,int v){return this;}
        public VertexConsumer normal(float x,float y,float z){return this;}
        public void fixedColor(int r,int g,int b,int a){} public void unfixColor(){}
        public void next(){
            int i=index*STRIDE;face[i]=x;face[i+1]=y;face[i+2]=z;face[i+3]=u;face[i+4]=v;
            face[i+5]=red;face[i+6]=green;face[i+7]=blue;
            if(++index==4){index=0;if(quads<MAX_QUADS && batch.append(face))quads++;}
        }
    }
}
