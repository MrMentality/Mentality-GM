package com.mentality.glowingmobs;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;

/** A visual overlay only: never changes entity flags, teams, effects or server state. */
public final class MentalityGL implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Settings.load(FabricLoader.getInstance().getConfigDir().resolve("mentalitygl.properties"));
    }

    static boolean allowHidden(Entity entity) {
        return HiddenMobPolicy.allowHidden(entity instanceof MobEntity,entity instanceof PlayerEntity,
                Settings.showInvisibleMobs(),Settings.showInvisiblePlayers());
    }

    /** Shared selection and authorization for both display modes. */
    public static int outlineColor(MinecraftClient client, Entity entity) {
        if (client==null || client.player==null || entity==null || !Settings.highlightIncludes(
                client.player.getX(),client.player.getY(),client.player.getZ(),entity.getX(),entity.getY(),entity.getZ()))return -1;
        return selectedColor(client,entity);
    }

    /** Applies every non-range gate equally to screen overlays and actual model highlights. */
    static int selectedColor(MinecraftClient client, Entity entity) {
        if (!Settings.enabled() || client == null || client.player == null || client.world == null || entity == null
                || entity.getWorld() != client.world || entity == client.player || entity == client.getCameraEntity()
                || entity.isRemoved() || !entity.isAlive() || entity.isSpectator()) return -1;
        PlayerEntity player = entity instanceof PlayerEntity p ? p : null;
        boolean mob = entity instanceof MobEntity;
        boolean allowKind=allowHidden(entity);
        if (!HiddenMobPolicy.visibleToOverlay(entity.isInvisibleTo(client.player),allowKind)) return -1;
        if (!mob && player == null && !Settings.hasEntityTypeRules()) return -1;
        String id = Registries.ENTITY_TYPE.getId(entity.getType()).toString();
        String group = player != null ? "players" : mob ? SpeciesGroups.category(id, entity.getType().getSpawnGroup().getName())
                : Settings.EXACT_ENTITY_CATEGORY;
        var server = client.getCurrentServerEntry();
        int baseColor=Settings.selectedColor(id, player == null ? null : player.getGameProfile().getName(), group,
                !client.isInSingleplayer(), server == null ? null : server.address);
        if (baseColor>=0 && mob && Settings.usesTextureColor(id,null,group))
            baseColor=EntityTextureColor.resolve(client,entity,baseColor);
        baseColor=HiddenMobPolicy.chooseColor(baseColor,entity.isInvisible(),allowKind,Settings.invisibleColorEnabled(),Settings.invisibleColor());
        return CombatHints.color(client,entity,baseColor);
    }
}
