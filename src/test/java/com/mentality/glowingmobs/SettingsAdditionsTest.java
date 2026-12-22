package com.mentality.glowingmobs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SettingsAdditionsTest {
    @TempDir Path temp;
    Path file;
    @BeforeEach void fresh() {file=temp.resolve("mentalitygl.properties");Settings.load(file);}
    @Test void linkedInheritsHighlightButIndependentMayExtendIt() throws Exception {
        assertTrue(Settings.labelRangeLinked());
        assertFalse(Settings.labelIncludes(0,0,0,0,0,1));
        Settings.showNames(true); Settings.distance(64);
        assertTrue(Settings.labelIncludes(0,0,0,64,0,0));
        assertFalse(Settings.labelIncludes(0,0,0,64.001,0,0));
        Settings.labelRangeLinked(false);Settings.labelDistance(12);
        assertTrue(Settings.labelIncludes(0,0,0,12,0,0));
        assertFalse(Settings.labelIncludes(0,0,0,12.001,0,0));
        Settings.labelDistance(256);
        assertTrue(Settings.labelIncludes(0,0,0,65,0,0));
        Settings.enabled(false);
        assertFalse(Settings.labelIncludes(0,0,0,1,0,0));
    }
    @Test void independentlyMixedModesRespectNegativeChunkBoundaryAndAltitude() throws Exception {
        Settings.showNames(true); Settings.distanceMode(Settings.DistanceMode.CHUNKS); Settings.chunkRadius(1);
        Settings.labelRangeLinked(false); Settings.labelDistanceMode(Settings.DistanceMode.BLOCKS); Settings.labelDistance(16);
        assertTrue(Settings.labelIncludes(-0.1,10,0,-16,10,0));
        assertTrue(Settings.labelIncludes(-0.1,10,0,-16.01,10,0)); // adjacent negative chunk, still within 16 blocks
        Settings.labelDistance(64);
        assertTrue(Settings.labelIncludes(-0.1,10,0,-32.01,10,0)); // own 64-block sphere, even two chunks away
        Settings.labelDistance(16);
        assertFalse(Settings.labelIncludes(-0.1,10,0,0,27,0));
        Settings.labelDistanceMode(Settings.DistanceMode.CHUNKS); Settings.labelChunkRadius(0);
        assertTrue(Settings.labelIncludes(-0.1,10,0,-15,1000,0));
        assertFalse(Settings.labelIncludes(-0.1,10,0,0,10,0));
        assertFalse(Settings.labelIncludes(0,0,0,Double.NaN,0,0));
    }
    @Test void optionalSettingsRoundTripAndDoNotModifyRules() throws Exception {
        Settings.duplicate("Personal");
        Settings.rule(Settings.Kind.MOB,"minecraft:pig",0x555555);
        Settings.showNames(true); Settings.labelRangeLinked(false);
        Settings.labelDistanceMode(Settings.DistanceMode.CHUNKS); Settings.labelDistance(13); Settings.labelChunkRadius(3);
        Settings.menuAnimations(false); Settings.menuLayout(Settings.MenuLayout.TABS); Settings.accentColor(0xFFFFFF);
        Settings.meleeIndicator(true); Settings.meleeColor(0x010203); Settings.bowIndicator(true); Settings.bowColor(0x112233);
        Settings.load(file);
        assertFalse(Settings.readOnly()); assertTrue(Settings.showNames()); assertFalse(Settings.labelRangeLinked());
        assertEquals(Settings.DistanceMode.CHUNKS,Settings.labelDistanceMode()); assertEquals(13,Settings.labelDistance());
        assertEquals(3,Settings.labelChunkRadius()); assertFalse(Settings.menuAnimations()); assertEquals(Settings.MenuLayout.TABS,Settings.menuLayout());
        assertEquals(0xFFFFFF,Settings.accentColor()); assertTrue(Settings.meleeIndicator());assertEquals(0x010203,Settings.meleeColor());
        assertTrue(Settings.bowIndicator()); assertEquals(0x112233,Settings.bowColor());
        assertEquals("Personal",Settings.activeName()); assertEquals(0x555555,Settings.rule(Settings.Kind.MOB,"minecraft:pig"));
    }
    @Test void invalidSettingsNeverOverwriteGoodFile() throws Exception {
        Settings.accentColor(0); String good=Files.readString(file);
        assertThrows(IllegalArgumentException.class,()->Settings.labelDistance(0));
        assertThrows(IllegalArgumentException.class,()->Settings.labelChunkRadius(17));
        assertThrows(IllegalArgumentException.class,()->Settings.accentColor(-1));
        assertThrows(IllegalArgumentException.class,()->Settings.meleeColor(0x1000000));
        assertThrows(IllegalArgumentException.class,()->Settings.bowColor(-1));
        assertEquals(good,Files.readString(file));
        Files.writeString(file,good.replace("labelDistance=32","labelDistance=257"));
        Settings.load(file);
        assertTrue(Settings.readOnly()); assertFalse(Settings.enabled());
    }
    @Test void pre04ConfigRemainsUntouchedWithSafeDefaults() throws Exception {
        Settings.showNames(true);
        var keys=java.util.Set.of("labelRangeLinked","labelDistanceMode","labelDistance","labelChunkRadius",
            "menuAnimations","menuLayout","accentColor","meleeIndicator","meleeColor","bowIndicator","bowColor");
        String old=Files.readString(file).lines().filter(line->!keys.contains(line.split("=",2)[0])).collect(java.util.stream.Collectors.joining("\n"))+"\n";
        Files.writeString(file,old);Settings.load(file);
        assertEquals(old,Files.readString(file)); assertTrue(Settings.showNames());assertTrue(Settings.labelRangeLinked());
        assertEquals(32,Settings.labelDistance()); assertEquals(2,Settings.labelChunkRadius());assertTrue(Settings.menuAnimations());
        assertEquals(Settings.MenuLayout.AUTO,Settings.menuLayout());assertEquals(0xCAB6FF,Settings.accentColor());
        assertFalse(Settings.meleeIndicator());assertFalse(Settings.bowIndicator());
    }
}
