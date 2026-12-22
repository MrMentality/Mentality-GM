package com.mentality.glowingmobs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import static com.mentality.glowingmobs.ProjectilePreview.*;
import static com.mentality.glowingmobs.Settings.Projectile;

/** Resolve only known vanilla use actions. Never use an item, consume ammo, or call a modded spawn hook. */
final class ProjectileLoadout {
    private static boolean vanillaArrow(ItemStack stack) {
        return stack.isOf(Items.ARROW) || stack.isOf(Items.SPECTRAL_ARROW) || stack.isOf(Items.TIPPED_ARROW);
    }
    static ItemStack hand(PlayerEntity p) {
        if (p.isUsingItem()) return p.getActiveItem();
        ItemStack main = p.getMainHandStack();
        if (main.isEmpty() || (type(main) == null && (main.getItem() instanceof ToolItem
                || main.getItem().getClass() == Item.class) && main.getUseAction() == net.minecraft.util.UseAction.NONE))
            return p.getOffHandStack();
        return main;
    }

    static Projectile type(ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.isOf(Items.BOW)) return Projectile.BOW;
        if (s.isOf(Items.CROSSBOW)) return Projectile.CROSSBOW_ARROW; // actual type resolved from loaded ammo below
        if (s.isOf(Items.TRIDENT)) return Projectile.TRIDENT;
        if (s.isOf(Items.SNOWBALL)) return Projectile.SNOWBALL;
        if (s.isOf(Items.EGG)) return Projectile.EGG;
        if (s.isOf(Items.ENDER_PEARL)) return Projectile.ENDER_PEARL;
        if (s.isOf(Items.SPLASH_POTION)) return Projectile.SPLASH_POTION;
        if (s.isOf(Items.LINGERING_POTION)) return Projectile.LINGERING_POTION;
        if (s.isOf(Items.EXPERIENCE_BOTTLE)) return Projectile.EXPERIENCE_BOTTLE;
        if (s.isOf(Items.FISHING_ROD)) return Projectile.FISHING_BOBBER;
        return null; // An eye of ender seeks structures; fire charges aren't thrown by hand.
    }

    static List<Shot> resolve(PlayerEntity p, ItemStack stack) {
        Projectile kind = type(stack);
        if (kind == null || p.getItemCooldownManager().isCoolingDown(stack.getItem())) return List.of();
        if (kind == Projectile.CROSSBOW_ARROW) return crossbow(p, stack);
        if (!Settings.projectileEnabled(kind)) return List.of();
        float speed = 1.5f, pitchOffset = 0;
        Flight flight = Flight.THROW;
        switch (kind) {
            case BOW -> {
                if (!p.isUsingItem()) return List.of();
                ItemStack ammo = p.getProjectileType(stack);
                if (ammo.isEmpty() ? !p.getAbilities().creativeMode : !vanillaArrow(ammo)) return List.of();
                float pull = BowItem.getPullProgress(p.getItemUseTime());
                if (pull < .1f) return List.of();
                flight = Flight.ARROW; speed = 3f * pull;
            }
            case TRIDENT -> {
                if (!p.isUsingItem() || p.getItemUseTime() < 10 || EnchantmentHelper.getRiptide(stack) != 0
                        || stack.getDamage() >= stack.getMaxDamage() - 1) return List.of();
                flight = Flight.TRIDENT; speed = 2.5f;
            }
            case SPLASH_POTION, LINGERING_POTION -> { flight = Flight.POTION; speed = .5f; pitchOffset = -20f; }
            case EXPERIENCE_BOTTLE -> { flight = Flight.EXPERIENCE; speed = .7f; pitchOffset = -20f; }
            case FISHING_BOBBER -> { return p.fishHook == null ? List.of(hook(p.getEyePos(), p.getYaw(), p.getPitch())) : List.of(); }
            default -> { }
        }
        return List.of(new Shot(kind, flight, p.getEyePos().add(0, -.1f, 0),
                throwVelocity(p.getYaw(), p.getPitch(), pitchOffset, speed, p.getVelocity(), p.isOnGround()), MAX_TICKS));
    }

    record Load(Projectile kind, int slot, int ticks) {}
    static List<Load> readLoads(NbtCompound tag) {
        if (tag == null || !tag.getBoolean("Charged")) return List.of();
        var list = tag.getList("ChargedProjectiles", NbtElement.COMPOUND_TYPE);
        // Vanilla produces one or three. Refuse non-vanilla overflow rather than scanning arbitrary NBT every tick.
        if (list.isEmpty() || list.size() > 3) return List.of();
        List<Load> loads = new ArrayList<>(list.size());
        for (int i=0; i<list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            if (entry.getByte("Count") <= 0) continue;
            String id = entry.getString("id");
            if (id.equals("minecraft:firework_rocket")) {
                int ticks = rocketTicks(entry.getCompound("tag").getCompound("Fireworks").getByte("Flight"));
                if (ticks > 0) loads.add(new Load(Projectile.CROSSBOW_FIREWORK, i, ticks));
                else return List.of(); // Unknown fuse; also affects the speed of mixed payloads.
            } else if (id.equals("minecraft:arrow") || id.equals("minecraft:spectral_arrow") || id.equals("minecraft:tipped_arrow"))
                loads.add(new Load(Projectile.CROSSBOW_ARROW, i, MAX_TICKS));
        }
        return loads;
    }
    private static List<Shot> crossbow(PlayerEntity p, ItemStack stack) {
        List<Load> loads = readLoads(stack.getNbt());
        if (loads.isEmpty()) return List.of();
        float speed = loads.stream().anyMatch(a -> a.kind == Projectile.CROSSBOW_FIREWORK) ? 1.6f : 3.15f;
        List<Shot> shots = new ArrayList<>(loads.size());
        for (Load load : loads) {
            if (!Settings.projectileEnabled(load.kind)) continue;
            boolean rocket = load.kind == Projectile.CROSSBOW_FIREWORK;
            shots.add(new Shot(load.kind, rocket ? Flight.ROCKET : Flight.ARROW, p.getEyePos().add(0, rocket ? -.15f : -.1f, 0),
                    crossbowVelocity(p.getRotationVec(1f), p.getOppositeRotationVector(1f), load.slot, speed), load.ticks));
        }
        return shots;
    }
    private ProjectileLoadout() {}
}
