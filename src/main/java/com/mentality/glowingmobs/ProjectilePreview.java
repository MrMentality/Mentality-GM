package com.mentality.glowingmobs;

import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/** Minecraft 1.20.1 central game paths, not a probability or damage estimate. No game state is mutated. */
final class ProjectilePreview {
    static final int MAX_TICKS = 120;
    private static final double MAX_PATH = 256;
    private static final float RAD = (float) Math.PI / 180;
    enum Flight {
        ARROW(.05f, .6f), TRIDENT(.05f, .99f), THROW(.03f, .8f), POTION(.05f, .8f),
        EXPERIENCE(.07f, .8f), ROCKET(0, 1), HOOK(0, 0);
        final float gravity, wetDrag;
        Flight(float gravity, float wetDrag) { this.gravity = gravity; this.wetDrag = wetDrag; }
        Vec3d advance(Vec3d v, boolean inWater) {
            if (this == ROCKET) return v;
            if (this == HOOK) return v.add(0, -.03, 0).multiply(.92);
            return v.multiply(inWater ? wetDrag : .99f).add(0, -gravity, 0);
        }
    }

    record Shot(Settings.Projectile kind, Flight flight, Vec3d origin, Vec3d velocity, int ticks) {}
    interface Scene<T> {
        boolean loaded(Vec3d from, Vec3d to);
        // Null means no collision with a solid block.
        Vec3d block(Vec3d from, Vec3d to);
        T entity(Vec3d from, Vec3d to, boolean hook);
        boolean water(Vec3d pos, boolean hook);
    }

    // 1.20.1 uses indices into a 65,536-value sine table. Sample its exact bin
    // directly (a few calls per player tick); no extra table or global game bootstrap needed.
    private static float bin(int i) { return (float)Math.sin((i & 65535) * Math.PI * 2.0 / 65536.0); }
    private static float sin(float r) { return bin((int)(r * 10430.378f)); }
    private static float cos(float r) { return bin((int)(r * 10430.378f + 16384f)); }

    static Vec3d throwVelocity(float yaw, float pitch, float pitchOffset, float speed, Vec3d ownerMotion, boolean grounded) {
        // ProjectileEntity#setVelocity(owner,...): the offset on potions/bottles modifies *only* Y.
        float y = yaw * RAD, p = pitch * RAD;
        return new Vec3d(-sin(y) * cos(p), -sin((pitch + pitchOffset) * RAD),
                cos(y) * cos(p)).normalize().multiply(speed)
                .add(ownerMotion.x, grounded ? 0 : ownerMotion.y, ownerMotion.z);
    }

    static Vec3d crossbowVelocity(Vec3d look, Vec3d up, int slot, float speed) {
        float degrees = switch (slot) { case 0 -> 0; case 1 -> -10; case 2 -> 10; default -> throw new IllegalArgumentException(); };
        var rotation = new Quaternionf().setAngleAxis(degrees * RAD, up.x, up.y, up.z);
        var rotated = look.toVector3f().rotate(rotation);
        return new Vec3d(rotated.x(), rotated.y(), rotated.z()).normalize().multiply(speed);
    }

    static Shot hook(Vec3d eye, float yaw, float pitch) {
        float angle = -yaw * RAD - (float)Math.PI;
        float z = -cos(angle), x = -sin(angle);
        float vertical = Math.max(-5f, Math.min(5f, sin(-pitch * RAD) / cos(-pitch * RAD)));
        Vec3d direction = new Vec3d(x, vertical, z);
        return new Shot(Settings.Projectile.FISHING_BOBBER, Flight.HOOK, eye.add(.3*x, 0, .3*z),
                direction.multiply(.6 / direction.length() + .5), MAX_TICKS);
    }

    // Only the guaranteed portion of vanilla's random fuse is shown. No guess about splash or the fuse RNG.
    static int rocketTicks(int flight) {
        return flight < 0 || flight > 3 ? 0 : 10 * (1 + flight);
    }

    static <T> T firstContact(Shot shot, Scene<T> scene) {
        Vec3d pos = shot.origin(), v = shot.velocity();
        Flight flight = shot.flight();
        double path = 0;
        for (int tick = 0; tick < Math.min(MAX_TICKS, shot.ticks()); tick++) {
            double length = v.length();
            path += length;
            if (!Double.isFinite(path) || length > 8 || path > MAX_PATH) return null;
            boolean hook = flight == Flight.HOOK;
            if (hook && pos.squaredDistanceTo(shot.origin()) > 32*32) return null;
            Vec3d next = pos.add(v);
            if (!scene.loaded(pos, next)) return null;
            boolean wet = scene.water(pos, hook);
            if (hook && wet) return null; // Vanilla switches to bobbing; the cast can no longer hit a mob.
            Vec3d block = scene.block(pos, next);
            // An angled rocket moves before checking forward along its velocity; don't invent a launch-point hit.
            if (flight != Flight.ROCKET || tick != 0) {
                T first = scene.entity(pos, block == null ? next : block, hook);
                if (first != null) return first;
            }
            if (block != null) return null;
            // The hook probes its original velocity, then applies gravity before physically moving.
            if (hook) {
                Vec3d moved = next.add(0, -.03, 0);
                if (!scene.loaded(pos, moved) || scene.block(pos, moved) != null) return null;
                next = moved;
            }
            pos = next;
            v = flight.advance(v, wet);
        }
        return null;
    }
    private ProjectilePreview() {}
}
