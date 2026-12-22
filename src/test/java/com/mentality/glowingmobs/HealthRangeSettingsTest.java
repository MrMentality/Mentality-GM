package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HealthRangeSettingsTest {
    @TempDir Path temp;
    private static boolean health(double x,double y,double z){return Settings.healthIncludes(0,0,0,x,y,z);}
    private static boolean name(double x,double y,double z){return Settings.labelIncludes(0,0,0,x,y,z);}
    private Path fresh(){Path f=temp.resolve("mentalitygm.properties");Settings.load(f);return f;}

    @Test void linkedLegacyConfigPreservesEveryByteAndInheritsEffectiveRangeNotToggle() throws Exception {
        Path f=fresh();assertFalse(Files.exists(f));
        assertTrue(Settings.healthRangeLinked()); assertEquals(Settings.DistanceMode.BLOCKS,Settings.healthDistanceMode());
        assertEquals(32,Settings.healthDistance());assertEquals(2,Settings.healthChunkRadius());
        Settings.showHealthHearts(true);assertTrue(health(3,0,0));Settings.showNames(true);Settings.select(4);
        Settings.labelRangeLinked(false);Settings.labelDistance(14);
        Set<String> keys=Set.of("healthRangeLinked","healthDistanceMode","healthDistance","healthChunkRadius");
        String old=Files.readString(f).lines().filter(line->!keys.contains(line.split("=",2)[0]))
                .collect(java.util.stream.Collectors.joining("\n","","\n"));
        Files.writeString(f,old);Settings.load(f);
        assertEquals(old,Files.readString(f));assertFalse(Settings.readOnly());assertEquals(4,Settings.active());
        assertTrue(Settings.healthRangeLinked());assertTrue(health(14,0,0));assertFalse(health(14.01,0,0));
        Settings.labelRangeLinked(true);Settings.distance(8);assertTrue(health(8,0,0));assertFalse(health(8.01,0,0));
        Settings.showHealthHearts(false);assertFalse(health(0,0,0));assertTrue(name(0,0,0));
        Settings.showHealthHearts(true);Settings.showNames(false);assertTrue(health(0,0,0));
        Settings.showNames(true);Settings.enabled(false);assertFalse(health(0,0,0));
    }

    @Test void independentSphereCanExtendBeyondNameAndModelWithoutExpandingEither() throws Exception {
        fresh();Settings.showNames(true);Settings.showHealthHearts(true);
        Settings.distance(64);Settings.labelRangeLinked(false);Settings.labelDistance(32);
        Settings.healthRangeLinked(false);Settings.healthDistance(5);
        assertTrue(health(0,3,4));assertFalse(health(0,3,4.1));assertTrue(name(0,3,4.1));
        assertTrue(name(32,0,0));assertFalse(health(32,0,0));
        Settings.healthDistance(256);assertTrue(health(32.01,0,0));assertFalse(name(32.01,0,0));
        Settings.labelDistance(256);assertTrue(health(64.01,0,0));assertFalse(Settings.highlightIncludes(0,0,0,64.01,0,0));
        assertFalse(health(Double.NaN,0,0));assertFalse(health(0,Double.POSITIVE_INFINITY,0));
    }

    @Test void chunkAndBlockModesMixAndRememberValuesAcrossRelinkAndRestart() throws Exception {
        Path f=fresh();Settings.showNames(true);Settings.showHealthHearts(true);
        Settings.distanceMode(Settings.DistanceMode.CHUNKS);Settings.chunkRadius(2);
        Settings.labelRangeLinked(false);Settings.labelDistance(24);
        Settings.healthRangeLinked(false);Settings.healthDistance(4);
        Settings.healthDistanceMode(Settings.DistanceMode.CHUNKS);Settings.healthChunkRadius(0);
        assertTrue(Settings.healthIncludes(-.01,16,0,-15.99,16,0));
        assertFalse(Settings.healthIncludes(-.01,16,0,0,16,0));
        assertTrue(Settings.healthIncludes(-.01,16,0,-.01,41,0));  // independent chunks ignore altitude
        Settings.healthChunkRadius(1); assertTrue(Settings.healthIncludes(-.01,16,0,0,16,0));
        Settings.healthRangeLinked(true);Settings.load(f);
        assertTrue(Settings.healthRangeLinked());assertEquals(Settings.DistanceMode.CHUNKS,Settings.healthDistanceMode());
        assertEquals(4,Settings.healthDistance());assertEquals(1,Settings.healthChunkRadius());assertEquals(24,Settings.labelDistance());
        Settings.healthRangeLinked(false);Settings.healthDistanceMode(Settings.DistanceMode.BLOCKS);
        assertTrue(health(4,0,0));assertFalse(health(4.01,0,0));
        Settings.healthDistance(32);Settings.labelDistanceMode(Settings.DistanceMode.CHUNKS);Settings.labelChunkRadius(0);
        assertTrue(Settings.healthIncludes(-.01,16,0,0,16,0));           // own sphere crosses label chunk boundary
        assertTrue(Settings.healthIncludes(-.01,16,0,-.02,47,0));
    }

    @Test void invalidRangesFailSafelyWithoutWriting() throws Exception {
        Path f=fresh();Settings.healthRangeLinked(false);String good=Files.readString(f);
        for(int bad:new int[]{0,257})assertThrows(IllegalArgumentException.class,()->Settings.healthDistance(bad));
        for(int bad:new int[]{-1,17})assertThrows(IllegalArgumentException.class,()->Settings.healthChunkRadius(bad));
        assertEquals(good,Files.readString(f));
        for(String bad:new String[]{good.replace("healthDistance=32","healthDistance=257"),good.replace("healthChunkRadius=2","healthChunkRadius=-1"),
               good.replace("healthDistanceMode=BLOCKS","healthDistanceMode=BAD"),good.replace("healthRangeLinked=false","healthRangeLinked=maybe")}){
            assertNotEquals(good,bad);Files.writeString(f,bad);Settings.load(f);
            assertTrue(Settings.readOnly());assertFalse(health(0,0,0));assertEquals(bad,Files.readString(f));
        }
    }
}
