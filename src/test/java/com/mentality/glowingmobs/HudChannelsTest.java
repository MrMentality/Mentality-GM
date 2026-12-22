package com.mentality.glowingmobs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class HudChannelsTest {
    @TempDir Path temp;
    @BeforeEach void fresh(){Settings.load(temp.resolve("hud.properties"));}
    private static int at(boolean marker,double x){return HudChannels.at(marker,0,0,0,x,0,0);}
    @Test void nearMiddleFarAndPastComeFromDifferentChannelsAndNeverExtendModel() throws Exception {
        Settings.showNames(true);Settings.showHealthHearts(true);
        Settings.distance(8);Settings.labelRangeLinked(false);Settings.labelDistance(16);
        Settings.healthRangeLinked(false);Settings.healthDistance(96);
        assertEquals(7,at(true,8));assertEquals(6,at(true,16));
        assertEquals(4,at(true,95.5));assertEquals(0,at(true,96.001));
        assertEquals(new HudChannels.Volume(96,false),HudChannels.volume(true));
        assertEquals(HudChannels.HEALTH,at(false,60));
        assertTrue(Settings.selectedColor("minecraft:pig",null,"passive",false,null)>=0);
        assertEquals(-1,Settings.color("minecraft:pig",null,"passive",false,null,0,0,0,60,0,0));
    }
    @Test void linkedAndIndependentHeartsWithoutAnyName() throws Exception {
        Settings.showHealthHearts(true);Settings.labelRangeLinked(false);Settings.labelDistance(80);
        assertFalse(Settings.showNames());assertEquals(4,at(false,80));assertEquals(0,at(false,81));
        assertEquals(4,at(false,80));
        Settings.healthRangeLinked(false);Settings.healthDistance(128);
        assertEquals(4,at(false,90));assertEquals(0,at(false,128.01));
        Settings.healthDistance(2);assertEquals(new HudChannels.Volume(2,false),HudChannels.volume(false));
    }
    @Test void independentChunkBroadPhaseRetainsAltitudeAndNegativeBoundary() throws Exception {
        Settings.showNames(true);Settings.labelRangeLinked(false);Settings.labelDistanceMode(Settings.DistanceMode.CHUNKS);
        Settings.labelChunkRadius(2);Settings.distance(8);
        assertEquals(new HudChannels.Volume(48,true),HudChannels.volume(false));
        // From x just below zero the far left edge of chunk -3 is almost 48 blocks away.
        assertEquals(2,HudChannels.at(false,-.001,0,0,-47.999,299,0));
        assertEquals(0,HudChannels.at(false,-.001,0,0,-48.001,299,0));
    }
    @Test void fullyLinkedTrackedHudAt125NeedsNoSubmittedMeshAndDropsStaleIdentity() throws Exception {
        Settings.showNames(true);Settings.showHealthHearts(true);Settings.distance(180);
        var expected=new java.util.UUID(123,456);
        int requested=at(false,125);
        assertEquals(HudChannels.HEALTH|HudChannels.NAME,HudChannels.live(requested,expected,expected,true));
        assertEquals(0,HudChannels.live(requested,expected,new java.util.UUID(123,999),true));
        assertEquals(0,HudChannels.live(requested,expected,expected,false));
        assertEquals(0,HudChannels.live(requested,expected,null,false));
        assertEquals(0,at(false,181));
    }
    @Test void presetAndServerPrivacyDoNotDisappearOutsideHighlightRange() throws Exception {
        assertEquals(-1,Settings.selectedColor("minecraft:pig",null,"passive",true,"remote.example"));
        Settings.rule(Settings.Kind.MOB,"minecraft:pig",-1);
        assertEquals(-1,Settings.selectedColor("minecraft:pig",null,"passive",false,null));
        Settings.enabled(false);assertEquals(0,at(true,0));
    }
}
