package com.mentality.glowingmobs;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

/**
 * EntityCulling 1.12.x has an asynchronous dynamic-whitelist API. Never read world/registry/config
 * or invoke render functions from its worker. Publish only UUIDs actually selected in the world pass.
 * This changes neither vanilla glow flags nor the user's culling settings.
 */
public final class CullingCompat {
    private static boolean probed,installed,collect;
    private static long next;
    private static final Set<UUID> frame=new HashSet<>();
    private static volatile Set<UUID> visible=Set.of();
    private CullingCompat(){}
    public static void initIfPresent(MinecraftClient client){
        if(!probed){
            probed=true;
            if(FabricLoader.getInstance().isModLoaded("entityculling")) {
                try{
                    // Register on the first client tick, before joining a world/starting an occlusion pass.
                    Class<?> type=Class.forName("dev.tr7zw.entityculling.EntityCullingModBase");
                    Object instance=type.getField("instance").get(null);
                    if(instance==null){probed=false;return;}
                    Function<Entity,Boolean> accept=e->visible.contains(e.getUuid());
                    type.getMethod("addDynamicEntityWhitelist",Function.class).invoke(instance,accept);
                    installed=true;
                }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){
                    Logger.getLogger("MentalityGM").warning("Optional EntityCulling dynamic whitelist API unavailable");
                }
            }
        }
        if(installed&&(client.world==null || !Settings.enabled() || Settings.displayMode()!=Settings.DisplayMode.SHADER)){
            visible=Set.of();collect=false;frame.clear();next=0;
        }
    }
    static void beginFrame(MinecraftClient client){
        collect=false;
        if(!installed || client.world==null || !Settings.enabled() || Settings.displayMode()!=Settings.DisplayMode.SHADER)return;
        long now=System.nanoTime();
        if(next!=0 && now-next<0)return;
        collect=true;frame.clear();next=now+50_000_000L;
    }
    static void selected(Entity entity){if(collect && frame.size()<16384)frame.add(entity.getUuid());}
    public static void finishFrame(){
        if(!collect)return;
        collect=false;if(!frame.equals(visible))visible=Set.copyOf(frame);
    }
}
