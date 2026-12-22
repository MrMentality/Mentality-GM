package com.mentality.glowingmobs;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.World;

/**
 * Two optional HUD style bits from a PRIVATE integrated server in the same process.
 * No networking, entity enumeration, chunk loading, blocking, or mutation. All server-world
 * access runs on its owning thread; the render thread only reads bounded immutable replies.
 */
final class LocalHeartEffects {
    static final int UNKNOWN=-1, POISON=1, WITHER=2, CAP=128;
    static final long PERIOD=150_000_000L, TTL=750_000_000L; // monotonic nanos
    record Target(int id, UUID uuid) {}
    record Value(int id, int flags) {}
    record Snapshot(long requestTime, Map<UUID,Value> values) {
        Snapshot { values=Map.copyOf(values); }
        int lookup(long now,int id,UUID uuid) {
            if (now-requestTime<0 || now-requestTime>=TTL) return UNKNOWN;
            Value value=values.get(uuid);
            return value!=null && value.id()==id ? value.flags() : UNKNOWN;
        }
    }
    // A ticket belongs to one scope epoch. The server thread never touches the client/world.
    private static final class Ticket {
        final long epoch, time;
        volatile Snapshot reply;
        Ticket(long epoch,long time){this.epoch=epoch;this.time=time;}
    }

    private static WeakReference<IntegratedServer> scopeServer=new WeakReference<>(null);
    private static WeakReference<ClientWorld> scopeWorld=new WeakReference<>(null);
    private static UUID owner;
    private static long epoch, frameTime, nextTime;
    private static boolean active, collecting, hasDeadline;
    private static Snapshot current;
    private static Ticket pending;
    private static final ArrayList<Target> requested=new ArrayList<>(CAP);
    private LocalHeartEffects(){}

    static boolean privateLocal(boolean enabled,boolean singleplayer,boolean localChannel,boolean published) {
        return enabled && singleplayer && localChannel && !published;
    }
    static int flags(boolean poison,boolean wither){return (poison?POISON:0)|(wither?WITHER:0);}
    static int preferKnown(int local,boolean packetPoison,boolean packetWither) {
        return local==UNKNOWN?flags(packetPoison,packetWither):local;
    }
    /** Once per HUD frame, including frames in which hearts are disabled. Client thread only. */
    static void begin(MinecraftClient client,boolean eligible) {
        requested.clear(); collecting=false; frameTime=System.nanoTime();
        IntegratedServer server=client.getServer();
        if (scopeServer.get()!=server) {
            // A stopped server may never consume a pending task; don't pin or wait for it.
            scopeServer=new WeakReference<>(server); pending=null; hasDeadline=false; reset();
        }
        var handler=client.getNetworkHandler();
        if (server==null || client.world==null || client.player==null || handler==null || handler.getWorld()!=client.world
                || !privateLocal(eligible,client.isInSingleplayer(),handler.getConnection().isLocal() && handler.getConnection().isOpen(),server.isRemote())) {
            if(active)reset();
            return;
        }
        if (!active || scopeWorld.get()!=client.world || !client.player.getUuid().equals(owner)) {
            reset(); active=true; scopeWorld=new WeakReference<>(client.world); owner=client.player.getUuid();
        }
        if (pending!=null && pending.reply!=null) {
            if (pending.epoch==epoch) current=pending.reply;
            pending=null;
        }
        if(current!=null && frameTime-current.requestTime()>=TTL)current=null;
        collecting=pending==null && (!hasDeadline || frameTime-nextTime>=0);
    }
    private static void reset() {
        active=false;collecting=false;scopeWorld.clear();owner=null;current=null;epoch++;
        // Keep the outstanding ticket/rate limit for the same server, but never accept its old epoch.
    }
    /** Called only for selected, projected, submitted, in-range mobs/players that can have a health label. */
    static int read(LivingEntity e) {
        if(!active || e.getWorld()!=scopeWorld.get())return UNKNOWN;
        if(collecting && requested.size()<CAP)requested.add(new Target(e.getId(),e.getUuid()));
        return current==null?UNKNOWN:current.lookup(frameTime,e.getId(),e.getUuid());
    }
    static void end() {
        if(!collecting)return;
        collecting=false;
        if(requested.isEmpty()) { current=null; return; }
        var server=scopeServer.get(); var world=scopeWorld.get();
        if(server==null || world==null || server.isRemote()){reset();return;}
        var dim=world.getRegistryKey(); UUID host=owner;
        var ids=List.copyOf(requested);requested.clear();
        var ticket=new Ticket(epoch,frameTime);
        pending=ticket; nextTime=frameTime+PERIOD;hasDeadline=true;
        try {
            server.execute(()->sample(server,dim,host,ids,ticket));
        } catch(java.util.concurrent.RejectedExecutionException stopped) {
            pending=null; current=null;
        }
    }

    private static void sample(IntegratedServer server,RegistryKey<World> dim,UUID host,List<Target> ids,Ticket ticket) {
        Snapshot result=new Snapshot(ticket.time,Map.of());
        try {
            if(!server.isOnThread() || server.isRemote() || server.isStopped() || System.nanoTime()-ticket.time>=TTL)return;
            var world=server.getWorld(dim);
            var manager=server.getPlayerManager();
            var actor=manager==null?null:manager.getPlayer(host);
            if(world==null || actor==null || actor.getWorld()!=world || !server.isHost(actor.getGameProfile())
                    || manager.getPlayerList().size()!=1)return;
            var found=new HashMap<UUID,Value>();
            for(Target t:ids) {
                var e=world.getEntityById(t.id());
                if(e instanceof LivingEntity living && (e instanceof MobEntity || e instanceof PlayerEntity)
                        && e.isAlive() && !e.isRemoved() && t.uuid().equals(e.getUuid()))
                    found.put(t.uuid(),new Value(t.id(),flags(living.hasStatusEffect(StatusEffects.POISON),living.hasStatusEffect(StatusEffects.WITHER))));
            }
            if(!server.isRemote())result=new Snapshot(ticket.time,found);
        } catch(RuntimeException unavailable) {
            // A disappearing/modded world must not make an optional HUD read interrupt the server tick.
            // Discard the whole partial sample; packet-known effects remain available on the client.
        } finally {
            // Volatile assignment publishes a complete immutable reply, even for an empty/obsolete request.
            ticket.reply=result;
        }
    }
}
