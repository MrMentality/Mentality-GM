package com.mentality.glowingmobs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.Test;
import static com.mentality.glowingmobs.ProjectilePreview.*;
import static com.mentality.glowingmobs.Settings.Projectile;
import static org.junit.jupiter.api.Assertions.*;

class ProjectilePreviewTest {
    private static final Vec3d Z = new Vec3d(0,0,1), Y = new Vec3d(0,1,0);
    // Geometry fixture, not a game client. One optional plane and one target volume per scenario.
    private static class Lane implements Scene<String> {
        double obstacle = 1e4, entity = 1e4, loadedLimit = 1e4, waterAt = 1e4;
        List<Vec3d> from = new ArrayList<>(), to = new ArrayList<>();
        public boolean loaded(Vec3d a,Vec3d b) { return a.z <= loadedLimit && b.z <= loadedLimit; }
        public Vec3d block(Vec3d a,Vec3d b) {
            return a.z <= obstacle && obstacle <= b.z ? a.add(b.subtract(a).multiply((obstacle-a.z)/(b.z-a.z))) : null;
        }
        public String entity(Vec3d a, Vec3d b, boolean hook) {
            from.add(a); to.add(b);
            return a.z < entity && entity <= b.z ? "first" : null;
        }
        public boolean water(Vec3d pos,boolean hook) { return pos.z >= waterAt; }
    }
    private static Shot shot(Flight f,double speed,int ticks) { return new Shot(Projectile.SNOWBALL,f,Vec3d.ZERO,Z.multiply(speed),ticks); }
    @Test void firstContactStopsAtSolidAndNeverSeesBeyondUnloadedRegion() {
        var scene = new Lane(); scene.obstacle=3; scene.entity=4;
        assertNull(firstContact(shot(Flight.THROW,1.5,120),scene));
        assertEquals(3,scene.to.get(scene.to.size()-1).z,1e-8);
        scene.entity=2; assertEquals("first",firstContact(shot(Flight.THROW,1.5,120),scene));
        scene.loadedLimit=1; scene.from.clear(); assertNull(firstContact(shot(Flight.THROW,1.5,120),scene));
        assertTrue(scene.from.isEmpty());
    }
    @Test void allThreeArrowSlotsUseGameLocalUpRatherThanFlatWorldYaw() {
        var up = new Vec3d(0,Math.sqrt(.5),-Math.sqrt(.5)); var look=new Vec3d(0,Math.sqrt(.5),Math.sqrt(.5));
        var center=crossbowVelocity(look,up,0,3.15f);var left=crossbowVelocity(look,up,1,3.15f);var right=crossbowVelocity(look,up,2,3.15f);
        assertEquals(3.15,center.length(),1e-6);assertEquals(3.15,left.length(),1e-6);
        assertEquals(0,center.x,1e-6);assertTrue(left.x<-.54);assertTrue(right.x>.54);assertEquals(left.y,right.y,1e-6);
        assertEquals(Math.cos(Math.toRadians(10)),left.normalize().dotProduct(center.normalize()),1e-6);
    }
    @Test void gamePitchOffsetOnlyAffectsVerticalComponentBeforeNormalization() {
        var s=throwVelocity(0,30,-20,.5f,Vec3d.ZERO,true);
        assertEquals(.5,s.length(),1e-7);
        assertEquals(-Math.sin(Math.toRadians(10))/Math.cos(Math.toRadians(30)),s.y/s.z,.0002);
        var moving=throwVelocity(0,30,-20,.5f,new Vec3d(.1,.8,.2),false);
        assertEquals(s.y+.8,moving.y,1e-7);
        assertEquals(s.y,throwVelocity(0,30,-20,.5f,new Vec3d(1,1,1),true).y,1e-7);
    }
    @Test void tridentRetainsHorizontalSpeedInWaterBottlesHaveIndependentGravity() {
        assertEquals(.99,Flight.TRIDENT.advance(Z,true).z,1e-7);
        assertEquals(.6,Flight.ARROW.advance(Z,true).z,1e-7);
        assertEquals(.8,Flight.THROW.advance(Z,true).z,1e-7);
        assertEquals(-.03,Flight.THROW.advance(Z,false).y,1e-7);
        assertEquals(-.05,Flight.POTION.advance(Z,true).y,1e-7);
        assertEquals(-.07,Flight.EXPERIENCE.advance(Z,false).y,1e-7);
    }
    @Test void rocketDoesNotInventEarlyHitOrFlyBeyondConservativeFuse() {
        var s=new Lane();s.entity=.5; var r=shot(Flight.ROCKET,1.6f,rocketTicks(0));
        assertNull(firstContact(r,s));s.entity=3;assertEquals("first",firstContact(r,s));
        s.entity=17; assertNull(firstContact(r,s)); s.entity=4;s.obstacle=1;assertNull(firstContact(r,s));
        assertEquals(40,rocketTicks(3));assertEquals(0,rocketTicks(-1));assertEquals(0,rocketTicks(4));
    }
    @Test void hookStopsAtWaterAndSeparatesQueryVectorFromPhysicalMove() {
        var s=new Lane();s.waterAt=1; s.entity=3;
        var h=hook(Vec3d.ZERO,0,0);
        assertEquals(.3,h.origin().z,1e-6);assertEquals(1.1,h.velocity().z,1e-6);
        assertNull(firstContact(h,s));assertEquals(1,s.from.size());
        s.waterAt=1e4;s.from.clear();s.to.clear();assertEquals("first",firstContact(h,s));
        assertEquals(0,s.to.get(0).y,1e-6);assertEquals(-.03,s.from.get(1).y,1e-6);
    }
    @Test void badVelocityAndEmptyTickBudgetCannotQueryWorld() {
        var s=new Lane(); for (var v:List.of(Double.NaN, Double.POSITIVE_INFINITY,9d)) assertNull(firstContact(shot(Flight.ARROW,v,120),s));
        assertNull(firstContact(shot(Flight.ARROW,1,0),s));assertTrue(s.from.isEmpty());
    }
    private static NbtCompound entry(String id) { var n=new NbtCompound(); n.putString("id",id);n.putByte("Count",(byte)1);return n; }
    @Test void chargedPayloadReadsSlotsReadOnlyAndNeverGuessesCustomArrow() {
        var tag=new NbtCompound();tag.putBoolean("Charged",true);var list=new NbtList();
        var a=entry("minecraft:spectral_arrow");var unknown=entry("example:custom_arrow");var r=entry("minecraft:firework_rocket");
        var metadata=new NbtCompound();var fire=new NbtCompound();fire.putByte("Flight",(byte)2);metadata.put("Fireworks",fire);r.put("tag",metadata);
        list.add(a);list.add(unknown);list.add(r);tag.put("ChargedProjectiles",list);var frozen=tag.copy();
        var loads=ProjectileLoadout.readLoads(tag);
        assertEquals(2,loads.size());assertEquals(Projectile.CROSSBOW_ARROW,loads.get(0).kind());assertEquals(0,loads.get(0).slot());
        assertEquals(Projectile.CROSSBOW_FIREWORK,loads.get(1).kind());assertEquals(2,loads.get(1).slot());assertEquals(30,loads.get(1).ticks());
        assertEquals(frozen,tag);tag.putBoolean("Charged",false);assertTrue(ProjectileLoadout.readLoads(tag).isEmpty());
        tag.putBoolean("Charged",true);list.add(a);assertTrue(ProjectileLoadout.readLoads(tag).isEmpty());
    }
}
