package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SpeciesGroupsTest {
    @Test void neutralOverridesMonsterSpawnGroup() {
        assertEquals("neutral", SpeciesGroups.category("minecraft:enderman", "monster"));
        assertEquals("neutral", SpeciesGroups.category("minecraft:spider", "monster"));
    }
    @Test void monsterAndPassiveDefaultsApplyToModdedTypes() {
        assertEquals("hostile", SpeciesGroups.category("example:beast", "monster"));
        assertEquals("passive", SpeciesGroups.category("minecraft:cow", "creature"));
        assertEquals("passive", SpeciesGroups.category("example:fish", "water_ambient"));
    }
    @Test void unspawnableBossesAndUtilityEntitiesKeepTheirCategory() {
        assertEquals("hostile", SpeciesGroups.category("minecraft:wither", "misc"));
        assertEquals("hostile", SpeciesGroups.category("minecraft:ender_dragon", "misc"));
        assertEquals("passive", SpeciesGroups.category("minecraft:villager", "misc"));
    }
}
