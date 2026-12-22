package com.mentality.glowingmobs;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;

/** Only client-available skins/resources. No network request, screenshot, GL readback, or texture modification. */
public final class EntityTextureColor {
    private static final ThreadPoolExecutor WORKER=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),r->{Thread t=new Thread(r,"MentalityGM palette");t.setDaemon(true);return t;});
    private static final PaletteCache<Identifier> FILES=new PaletteCache<>(256,WORKER);
    private static final Identifier WOOL=new Identifier("minecraft","textures/entity/sheep/sheep_fur.png");
    private static final WeakHashMap<Entity,Seen> LAST_LAYER=new WeakHashMap<>();
    private static final Map<Identifier,Dynamic> GENERATED=new LinkedHashMap<>(16,.75f,true);
    private static volatile long generation;
    private static long seenGeneration,dynamicBudget;
    private static boolean resolving;
    private static final class Seen {Identifier reported,actual;int age;}
    private record Dynamic(java.lang.ref.WeakReference<NativeImageBackedTexture> texture,int color,long expire){}
    private EntityTextureColor(){}
    public static void reload(){
        // Atomic with cache.get(): don't strand a new entry in a cleared work queue.
        synchronized(FILES){WORKER.getQueue().clear();FILES.clear();generation++;}
    }
    /** Optional observation of the actual base-model layer (e.g. variant chosen by a renderer).
     * Do not pick a glint/armor/emissive overlay as the mob's primary skin. */
    public static void observe(LivingEntity entity,RenderLayer layer){
        if(layer==null||!RenderSystem.isOnRenderThread()||LAST_LAYER.isEmpty())return;
        Seen seen=LAST_LAYER.get(entity);
        if(seen!=null){seen.actual=LayerTexture.of(layer);seen.age=entity.age;}
    }
    static int resolve(MinecraftClient client,Entity entity,int fallback){
        if(resolving||!RenderSystem.isOnRenderThread())return fallback;
        resolving=true;
        try{
            if(seenGeneration!=generation){LAST_LAYER.clear();GENERATED.clear();dynamicBudget=0;seenGeneration=generation;}
            if(entity.getType()==EntityType.SHEEP && entity instanceof SheepEntity sheep && !sheep.isSheared()){
                int wool=color(client,WOOL);
                if(wool>=0){
                    float[] tint=SheepEntity.getRgbColor(sheep.getColor());
                    float r=tint[0],g=tint[1],b=tint[2];
                    if(sheep.hasCustomName() && "jeb_".equals(sheep.getName().getString())){
                        int band=Math.floorMod(sheep.age/25+sheep.getId(),16);
                        float[] a=SheepEntity.getRgbColor(DyeColor.byId(band)),z=SheepEntity.getRgbColor(DyeColor.byId((band+1)%16));
                        float f=(sheep.age%25+client.getTickDelta())/25f;
                        r=a[0]+(z[0]-a[0])*f;g=a[1]+(z[1]-a[1])*f;b=a[2]+(z[2]-a[2])*f;
                    }
                    return (Math.round((wool>>16&255)*r)<<16)|(Math.round((wool>>8&255)*g)<<8)|Math.round((wool&255)*b);
                }
            }
            Identifier base=client.getEntityRenderDispatcher().getRenderer(entity).getTexture(entity);
            // Bound even the weak-key map on unusually large or rapidly changing worlds.
            if(LAST_LAYER.size()>=4096&&!LAST_LAYER.containsKey(entity))LAST_LAYER.clear();
            Seen s=LAST_LAYER.computeIfAbsent(entity,k->new Seen());
            if(!Objects.equals(base,s.reported)){s.reported=base;s.actual=null;}
            int since=entity.age-s.age;
            Identifier selected=s.actual!=null&&since>=0&&since<=2?s.actual:base;
            int color=color(client,selected);
            return color<0?fallback:color;
        }catch(RuntimeException ignored){return fallback;}finally{resolving=false;}
    }
    private static int color(MinecraftClient client,Identifier id){
        if(id==null||id.getPath().contains("/atlas/")||id.getPath().startsWith("atlas/")||id.getPath().startsWith("atlases/"))return -1;
        var texture=client.getTextureManager().getOrDefault(id,null); // lookup only; don't cause a texture load
        if(texture instanceof SpriteAtlasTexture)return -1;
        if(texture instanceof NativeImageBackedTexture nativeTexture){
            long now=System.nanoTime();Dynamic d=GENERATED.get(id);
            if(d!=null&&d.texture().get()==nativeTexture&&now-d.expire()<0)return d.color();
            if(dynamicBudget!=0&&now-dynamicBudget<0)return d!=null&&d.texture().get()==nativeTexture?d.color():-1;
            dynamicBudget=now+50_000_000L;
            int value=sample(nativeTexture.getImage());
            if(GENERATED.size()>=64&&!GENERATED.containsKey(id))GENERATED.remove(GENERATED.keySet().iterator().next());
            GENERATED.put(id,new Dynamic(new java.lang.ref.WeakReference<>(nativeTexture),value,now+2_000_000_000L));
            return value;
        }
        if(!id.getPath().endsWith(".png"))return -1;
        var resources=client.getResourceManager();
        return FILES.get(id,()->{
            try(var in=resources.open(id)){return TexturePng.dominant(in);}
            catch(IOException|RuntimeException ignored){return -1;}
        });
    }
    private static int sample(NativeImage n){
        if(n==null||n.getFormat()!=NativeImage.Format.RGBA)return -1;
        int w=Math.min(DominantColor.GRID,n.getWidth()),h=Math.min(DominantColor.GRID,n.getHeight());
        if(w<=0||h<=0)return -1;
        int[] pixels=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int p=n.getColor((int)((x+.5)*n.getWidth()/w),(int)((y+.5)*n.getHeight()/h));
            pixels[y*w+x]=(p&0xff00ff00)|((p&255)<<16)|((p>>16)&255);
        }
        return DominantColor.from(pixels,w,h);
    }
}
