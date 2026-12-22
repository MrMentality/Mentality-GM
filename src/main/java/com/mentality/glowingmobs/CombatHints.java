package com.mentality.glowingmobs;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/** Read-only indicators. Never change aim, input, game objects, or network traffic. */
final class CombatHints {
    private static WeakReference<PlayerEntity> sampledPlayer = new WeakReference<>(null);
    private static WeakReference<ItemStack> sampledHand = new WeakReference<>(null);
    private static int sampledTick = Integer.MIN_VALUE;
    private static float sampledYaw, sampledPitch;
    private static boolean sampledUse, aiming;
    private record Target(Settings.Projectile kind, WeakReference<Entity> entity) {}
    private static final List<Target> targets = new ArrayList<>(3);

    static void update(MinecraftClient client) {
        var p = client.player; var world = client.world;
        boolean allowed = client.isInSingleplayer() || (client.getCurrentServerEntry() != null
                && Settings.serverAllowed(client.getCurrentServerEntry().address));
        if (!Settings.enabled() || !Settings.anyProjectileEnabled() || !allowed || p == null || world == null
                || client.getCameraEntity() != p || client.currentScreen != null || p.isSpectator() || !p.isAlive()) {
            invalidate(); return;
        }
        ItemStack hand = ProjectileLoadout.hand(p);
        if (sampledPlayer.get() == p && sampledTick == p.age) {
            // Bound work even at high FPS; invalidate rather than displaying a result for a previous pose or hand.
            if (sampledHand.get() != hand || sampledUse != p.isUsingItem() || Math.abs(p.getPitch()-sampledPitch) > .5f
                    || Math.abs(MathHelper.wrapDegrees(p.getYaw()-sampledYaw)) > .5f) { targets.clear(); aiming = false; }
            return;
        }
        if (sampledPlayer.get() != p) sampledPlayer = new WeakReference<>(p);
        sampledTick = p.age; sampledYaw = p.getYaw(); sampledPitch = p.getPitch(); sampledUse = p.isUsingItem();
        if (sampledHand.get() != hand) sampledHand = new WeakReference<>(hand);
        targets.clear();
        List<ProjectilePreview.Shot> shots = ProjectileLoadout.resolve(p, hand);
        // Keep the established bow behavior even before its minimum draw or if ammo is unavailable.
        aiming = !shots.isEmpty() || (sampledUse && hand.isOf(net.minecraft.item.Items.BOW) && Settings.bowIndicator());
        if (shots.isEmpty()) return;
        var scene = new ClientScene(world, p);
        for (var shot : shots) {
            Entity first = ProjectilePreview.firstContact(shot, scene);
            if (first != null) targets.add(new Target(shot.kind(), new WeakReference<>(first)));
        }
    }

    private static void invalidate() {
        targets.clear(); sampledTick = Integer.MIN_VALUE; sampledPlayer.clear(); sampledHand.clear(); aiming = false;
    }

    static int color(MinecraftClient client, Entity entity, int base) {
        if (base < 0 || client.player == null || client.currentScreen != null || client.getCameraEntity() != client.player
                || client.player.isSpectator() || !client.player.isAlive()) return base;
        if (entity instanceof PlayerEntity player && !client.player.shouldDamagePlayer(player)) return base;
        if (aiming) {
            for (var target : targets)
                if (entity == target.entity.get() && Settings.projectileEnabled(target.kind)) return Settings.bowColor();
            return base;
        }
        return Settings.meleeIndicator() && entity.isAttackable()
                && client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == entity ? Settings.meleeColor() : base;
    }

    private record ClientScene(World world, PlayerEntity owner) implements ProjectilePreview.Scene<Entity> {
        public boolean loaded(Vec3d from, Vec3d to) {
            int x0=MathHelper.floor(from.x)>>4, z0=MathHelper.floor(from.z)>>4;
            int x1=MathHelper.floor(to.x)>>4, z1=MathHelper.floor(to.z)>>4;
            // Each accepted tick is <=8 blocks; at most one chunk boundary per axis.
            return world.isChunkLoaded(x0,z0) && (x0==x1 || world.isChunkLoaded(x1,z0))
                    && (z0==z1 || world.isChunkLoaded(x0,z1)) && (x0==x1 || z0==z1 || world.isChunkLoaded(x1,z1));
        }
        public Vec3d block(Vec3d from, Vec3d to) {
            var hit = world.raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,owner));
            return hit.getType() == HitResult.Type.MISS ? null : hit.getPos();
        }
        public Entity entity(Vec3d from, Vec3d to, boolean hook) {
            // First collision is tested against *all* eligible entities, not just those selected in the palette.
            var hit = ProjectileUtil.getEntityCollision(world, owner, from, to, new Box(from,to).expand(1.3),
                    e -> !e.isConnectedThroughVehicle(owner) && (e.canBeHitByProjectile() || (hook && e instanceof ItemEntity && e.isAlive())));
            return hit == null ? null : hit.getEntity();
        }
        public boolean water(Vec3d pos, boolean hook) {
            var block = BlockPos.ofFloored(pos); var fluid = world.getFluidState(block);
            return fluid.isIn(FluidTags.WATER) && (hook || pos.y < block.getY()+fluid.getHeight(world,block));
        }
    }

    // Kept for the original arrow regression.
    static Vec3d advance(Vec3d v, boolean wet) { return ProjectilePreview.Flight.ARROW.advance(v,wet); }
    private CombatHints() {}
}
