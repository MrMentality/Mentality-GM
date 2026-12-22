package com.mentality.glowingmobs;

import java.util.Set;

/** Stable categories, not a claim about a particular mob's current AI target. */
final class SpeciesGroups {
    private static final Set<String> NEUTRAL = Set.of("minecraft:bee", "minecraft:cave_spider", "minecraft:dolphin",
            "minecraft:enderman", "minecraft:goat", "minecraft:iron_golem", "minecraft:llama", "minecraft:panda",
            "minecraft:piglin", "minecraft:polar_bear", "minecraft:spider", "minecraft:trader_llama", "minecraft:wolf",
            "minecraft:zombified_piglin", "minecraft:pufferfish");
    private SpeciesGroups() {}
    static String category(String id, String spawnGroup) {
        if (NEUTRAL.contains(id)) return "neutral";
        if ("monster".equals(spawnGroup) || "minecraft:ender_dragon".equals(id) || "minecraft:wither".equals(id)
                || "minecraft:shulker".equals(id) || "minecraft:illusioner".equals(id)) return "hostile";
        return "passive";
    }
}
