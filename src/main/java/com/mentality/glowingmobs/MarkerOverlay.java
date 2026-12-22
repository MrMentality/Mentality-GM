package com.mentality.glowingmobs;

import java.lang.ref.WeakReference;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import java.util.UUID;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Independent HUD alternative: no entity-model rerender, depth bypass, custom FBO, or shader changes. */
public final class MarkerOverlay {
    private static final int CAP = 128;
    private static final Marker[] markers = new Marker[CAP];
    private static final Matrix4f projectionView = new Matrix4f();
    private static final Vector4f clip = new Vector4f();
    private static RenderCompatibility.ShaderState shaders = RenderCompatibility.ShaderState.OFF;
    private static boolean useMarkers;
    private static boolean queuedNativeOutline;
    private static final WeakReference<ClientWorld> NO_WORLD = new WeakReference<>(null);
    private static WeakReference<ClientWorld> sourceWorld = NO_WORLD;
    private static int used;

    private record Marker(float x, float y, int color, double range, String name, boolean invisibleSuffix, int entityId, UUID uuid, int channels) {}
    private MarkerOverlay() {}

    /** Called at the start of the actual world pass, not during shader-owned HUD draws. */
    public static void beginWorld(MatrixStack matrices, float tickDelta, Camera camera, Matrix4f projection) {
        labelIds.clear();
        used = 0;
        queuedNativeOutline = false;
        RenderCompatibility.setOutlinePhase(false);
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        sourceWorld = NO_WORLD;
        shaders = Settings.enabled() ? RenderCompatibility.shaderState() : RenderCompatibility.ShaderState.OFF;
        useMarkers = RenderCompatibility.useMarker(Settings.displayMode(), shaders);
        CombatHints.update(client);
        CullingCompat.beginFrame(client);
        ShaderFill.begin(world, projection);
        if ((!useMarkers && !Settings.showNames() && !Settings.showHealthHearts()) || !Settings.enabled()
                || world == null || client.player == null || client.options.hudHidden) return;
        var endpoint=client.getCurrentServerEntry();
        if(!client.isInSingleplayer() && (endpoint==null || !Settings.serverAllowed(endpoint.address)))return;
        projectionView.set(projection).mul(matrices.peek().getPositionMatrix());
        Vec3d eye=camera.getPos();
        double px=client.player.getX(), py=client.player.getY(), pz=client.player.getZ();
        var v=HudChannels.volume(useMarkers);
        int r=v.horizontal(); if(r==0)return;
        // The entity section index iterates existing sections only. All valid packed section
        // Y coordinates fit the tall slab, without loading chunks or iterating their blocks.
        var bounds=new Box(px-r-1,v.allHeights()?-1.0e8:py-r-1,pz-r-1,px+r+1,v.allHeights()?1.0e8:py+r+1,pz+r+1);
        for (Entity entity : world.getOtherEntities(client.player,bounds)) {
            int channels=HudChannels.at(useMarkers,px,py,pz,entity.getX(),entity.getY(),entity.getZ());
            if(!(entity instanceof MobEntity) && !(entity instanceof PlayerEntity))channels&=~HudChannels.HEALTH;
            if((channels&(HudChannels.NAME|HudChannels.HEALTH))!=0 && !labelAllowed(client,entity))channels&=HudChannels.MARKER;
            if(channels==0)continue;
            Vec3d pos=entity.getLerpedPos(tickDelta);
            if(!MarkerProjection.project(projectionView,pos.x-eye.x,pos.y+entity.getHeight()+0.14-eye.y,pos.z-eye.z,clip))continue;
            // Do not suppress a vanilla name for an anchor the HUD would clip at its margins.
            if(!onScreen(Math.round(clip.x*client.getWindow().getScaledWidth()),Math.round(clip.y*client.getWindow().getScaledHeight()),
                    client.getWindow().getScaledWidth(),client.getWindow().getScaledHeight()))continue;
            int color=MentalityGL.selectedColor(client,entity);
            if(color<0)continue;
            String name=(channels&HudChannels.NAME)!=0 ? entity.getName().getString():null;
            if(name!=null && name.codePointCount(0,name.length())>80)name=name.substring(0,name.offsetByCodePoints(0,80));
            boolean suffix=name!=null && HiddenMobPolicy.annotate(entity.isInvisible(),entity instanceof MobEntity || entity instanceof PlayerEntity,Settings.invisibleNameSuffix());
            retainNearest(clip.x,clip.y,color,entity.squaredDistanceTo(client.player),name,suffix,entity.getId(),entity.getUuid(),channels);
        }
        if(used>0) {
            sourceWorld=new WeakReference<>(world);
            for(int i=0;i<used;i++){
                var m=markers[i];
                if(m.name()!=null)labelIds.put(m.entityId(),m);
            }
        }
    }

    private static boolean onScreen(int x,int y,int width,int height){return x>=6 && y>=5 && x<width-6 && y<height-5;}
    private static final java.util.Map<Integer,Marker> labelIds=new java.util.HashMap<>();
    private static boolean labelAllowed(MinecraftClient client,Entity entity) {
        var team=entity.getScoreboardTeam();
        if(team==null)return true;
        boolean same=team.isEqual(client.player.getScoreboardTeam());
        return switch(team.getNameTagVisibilityRule()) {
            case ALWAYS->true; case NEVER->false; case HIDE_FOR_OTHER_TEAMS->same; case HIDE_FOR_OWN_TEAM->!same;
        };
    }
    /** Suppress only the duplicate vanilla name. Scoreboard lines and labels on other entities remain intact. */
    public static boolean replacesLabel(Entity entity, net.minecraft.text.Text label) {
        Marker m=labelIds.get(entity.getId());
        return m!=null && Settings.showNames() && m.uuid().equals(entity.getUuid()) && entity.getWorld()==sourceWorld.get()
            && !entity.isRemoved() && entity.isAlive() && !entity.isSpectator()
            && (label.equals(entity.getDisplayName()) || label.equals(entity.getName()));
    }

    private static void retainNearest(float x, float y, int color, double range, String name, boolean invisibleSuffix, int entityId,UUID uuid,int channels) {
        if (used < CAP) {
            markers[used++] = new Marker(x, y, color, range, name, invisibleSuffix, entityId,uuid,channels);
            return;
        }
        int farthest = 0;
        for (int i = 1; i < used; i++) if (markers[i].range() > markers[farthest].range()) farthest = i;
        if (range < markers[farthest].range()) markers[farthest] = new Marker(x, y, color, range, name, invisibleSuffix, entityId,uuid,channels);
    }

    public static int nativeColor(MinecraftClient client, Entity entity) {
        return useMarkers || Settings.displayMode() == Settings.DisplayMode.SHADER ? -1 : MentalityGL.outlineColor(client, entity);
    }

    public static void recordNativeOutline() {
        queuedNativeOutline = true;
    }

    static boolean mayCorrectOutlineViewport() {
        return queuedNativeOutline;
    }

    private record Label(String name,int left,int top,int width,HeartLayout.Rect bounds) {}
    private record Hearts(HeartLayout.Health health,HeartLayout.Rect box,String number) {}
    private static final Label[] names=new Label[CAP];
    private static final Hearts[] hearts=new Hearts[CAP];
    private static final int[] drawable=new int[CAP];
    private static final Integer[] priority=new Integer[CAP];
    static{for(int i=0;i<CAP;i++)priority[i]=i;}

    private static boolean healthFits(HeartLayout.Rect box,int mine){
        if(box==null)return false;
        for(int j=0;j<used;j++){
            if(j!=mine && names[j]!=null && box.touches(names[j].bounds()))return false;
            if(hearts[j]!=null && box.touches(hearts[j].box()))return false;
        }
        return true;
    }
    private static void plan(MinecraftClient client,int width,int height){
        java.util.Arrays.fill(names,null);java.util.Arrays.fill(hearts,null);
        java.util.Arrays.fill(drawable,0);
        if(client.player==null || client.world==null)return;
        var font=client.textRenderer;
        for(int i=0;i<used;i++){
            Marker m=markers[i];int x=Math.round(m.x()*width), y=Math.round(m.y()*height);
            if(!onScreen(x,y,width,height))continue;
            Entity target=client.world.getEntityById(m.entityId());
            if(target==null)continue;
            drawable[i]=HudChannels.live(m.channels(),m.uuid(),target.getUuid(),!target.isRemoved() && target.isAlive() && !target.isSpectator());
            if((drawable[i]&HudChannels.NAME)==0)continue;
            String suffix=m.invisibleSuffix()?I18n.translate("mentalitygl.ui.invisible.suffix"):"";
            String text=HighlightLabel.fit(m.name(),suffix,width,font::getWidth,font::trimToWidth);
            int tw=font.getWidth(text), left=Math.max(2,Math.min(width-tw-2,x-tw/2));
            int top=Math.max(1,y-font.fontHeight-((m.channels()&HudChannels.MARKER)!=0?6:1));
            names[i]=new Label(text,left,top,tw,new HeartLayout.Rect(left-2,top-1,tw+4,font.fontHeight+1));
        }
        if(!Settings.showHealthHearts() || client.player==null || client.world==null)return;
        // Preserve the name specifically authorized for each entity. If a health panel would
        // cover another name/panel, use a compact numeric readout or omit health for that frame.
        for(int i=0;i<used;i++)priority[i]=i;
        java.util.Arrays.sort(priority,0,used,(a,b)->{
            int distance=Double.compare(markers[a].range(),markers[b].range());
            return distance!=0?distance:Integer.compare(markers[a].entityId(),markers[b].entityId());
        });
        for(int k=0;k<used;k++){
            int i=priority[k];if((drawable[i]&HudChannels.HEALTH)==0)continue;
            Marker m=markers[i];Label name=names[i];
            var h=HeartOverlay.read(client.world.getEntityById(m.entityId()));if(h==null)continue;
            // Without a mod label reserve one text row for any legitimate vanilla/third-party
            // name tag, but do not replace or draw it. Anchor to this live entity, not a stale name.
            int center=name!=null?name.left()+name.width()/2:Math.round(m.x()*width);
            int top=name!=null?name.bounds().y():Math.round(m.y()*height)-font.fontHeight-((m.channels()&HudChannels.MARKER)!=0?7:2);
            if(!h.numeric()){
                var rect=HeartLayout.above(center,top,h.width(),h.height(),width);
                if(healthFits(rect,i)){hearts[i]=new Hearts(h,rect,null);continue;}
            }
            String number=HeartOverlay.number(h);var rect=HeartLayout.above(center,top,font.getWidth(number)+14,Math.max(9,font.fontHeight)+2,width);
            if(healthFits(rect,i))hearts[i]=new Hearts(h,rect,number);
        }
    }

    public static void drawHud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        LocalHeartEffects.begin(client, used!=0 && client.world==sourceWorld.get() && Settings.enabled()
                && Settings.showHealthHearts() && !client.options.hudHidden);
        if (used == 0 || client.world != sourceWorld.get() || !Settings.enabled() || (!useMarkers && !Settings.showNames() && !Settings.showHealthHearts()) || client.options.hudHidden) {
            used = 0;
            sourceWorld = NO_WORLD;
            return;
        }
        int width = context.getScaledWindowWidth(), height = context.getScaledWindowHeight();
        plan(client,width,height);
        LocalHeartEffects.end();
        context.draw(() -> {
            for (int i = 0; i < used; i++) {
                Marker marker = markers[i];
                int x = Math.round(marker.x() * width), y = Math.round(marker.y() * height);
                if(drawable[i]==0)continue;
                int rgb = marker.color();
                boolean dark = ((rgb >>> 16) * 3 + ((rgb >>> 8) & 255) * 6 + (rgb & 255)) < 650;
                int border = dark ? 0xFFE0E6EB : 0xFF151B26;
                int color = 0xFF000000 | rgb;
                Hearts hp=hearts[i];
                if(hp!=null)HeartOverlay.draw(context,client.textRenderer,hp.health(),hp.box(),hp.number());
                Label name=names[i];if(name!=null){
                    int left=name.left(),top=name.top(),tw=name.width();var font=client.textRenderer;
                    context.fill(left-2,top-1,left+tw+2,top+font.fontHeight,0xBF111923);
                    context.fill(left-2,top-1,left-1,top+font.fontHeight,color);
                    context.drawTextWithShadow(font,name.name(),left,top,0xFFF3F5FA);
                }
                if ((drawable[i]&HudChannels.MARKER)==0) continue;
                context.fill(x - 5, y - 3, x + 6, y + 1, border);
                context.fill(x - 3, y + 1, x + 4, y + 3, border);
                context.fill(x - 1, y + 3, x + 2, y + 4, border);
                context.fill(x - 4, y - 2, x + 5, y, color);
                context.fill(x - 2, y, x + 3, y + 2, color);
                context.fill(x, y + 2, x + 1, y + 3, color);
            }
        });
        used = 0;
        sourceWorld = NO_WORLD;
    }
}
