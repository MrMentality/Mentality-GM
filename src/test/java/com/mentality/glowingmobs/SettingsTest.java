package com.mentality.glowingmobs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;
import static com.mentality.glowingmobs.Settings.Kind.*;

class SettingsTest {
    @TempDir Path temp;
    Path file;
    @BeforeEach void fresh() {file=temp.resolve("mentalitygl.properties");Settings.load(file);}
    private static int colorAtDistance(String id,String nick,String category,boolean multiplayer,double x,String address) {
        return Settings.color(id,nick,category,multiplayer,address,0,0,0,x,0,0);
    }
    int color(String id,String group) {return colorAtDistance(id,null,group,false,4,null);}
    int player(String name) {return colorAtDistance("minecraft:player",name,"players",false,4,null);}
    @Test void shaderAndNamesPersistIndependentlyAndOldNamesDefaultOff() throws IOException {
        Path path=java.nio.file.Files.createTempFile("gm-label-test-", ".properties");
        try {
            java.nio.file.Files.delete(path); Settings.load(path);
            assertFalse(Settings.showNames());
            Settings.showNames(true); Settings.displayMode(Settings.DisplayMode.SHADER); Settings.load(path);
            assertTrue(Settings.showNames()); assertEquals(Settings.DisplayMode.SHADER, Settings.displayMode());
            Settings.showNames(false); assertEquals(Settings.DisplayMode.SHADER, Settings.displayMode());
            java.nio.file.Files.writeString(path,java.nio.file.Files.readString(path).replace("showNames=false",""));
            Settings.load(path); assertFalse(Settings.showNames()); assertFalse(Settings.readOnly());
        } finally {java.nio.file.Files.deleteIfExists(path);}
    }
    @Test void classicDefaultsAreDistinctAndPlayerColorIsWhite() {
        assertEquals(0x59E391,color("minecraft:cow","passive"));assertEquals(0xFF606B,color("minecraft:zombie","hostile"));
        assertEquals(-1,color("minecraft:wolf","neutral"));assertEquals(0xFFFFFF,player("Alex"));
        assertEquals(java.util.List.of("Classic","Fauna","Hostiles","Players","Texture colors"),Settings.names());assertFalse(Files.exists(file));
    }
    @Test void rangeAndGlobalSwitchAreHardGates() throws Exception {
        assertEquals(0xFF606B,colorAtDistance("minecraft:zombie",null,"hostile",false,64,null));
        for(double invalid:new double[]{64.001,-64.001,Double.NaN,Double.POSITIVE_INFINITY})
            assertEquals(-1,colorAtDistance("minecraft:zombie",null,"hostile",false,invalid,null));
        Settings.distance(128);assertNotEquals(-1,colorAtDistance("minecraft:zombie",null,"hostile",false,100,null));
        assertThrows(IllegalArgumentException.class,()->Settings.distance(257));assertEquals(128,Settings.distance());
        Settings.enabled(false);assertEquals(-1,player("Alex"));
    }
    @Test void multiplayerIsExplicitlyOffUntilEnabled() throws Exception {
        assertEquals(-1,colorAtDistance("minecraft:cow",null,"passive",true,1,"play.example:25565"));
        Settings.allowServer("Play.Example:25565",true);assertEquals(0x59E391,colorAtDistance("minecraft:cow",null,"passive",true,1,"play.example:25565"));
        assertEquals(-1,colorAtDistance("minecraft:cow",null,"passive",true,1,"other.example:25565"));
        assertEquals(-1,colorAtDistance("minecraft:cow",null,"passive",true,1,"play.example:25566"));
        assertEquals(-1,colorAtDistance("minecraft:cow",null,"passive",true,1,null));
        Settings.allowServer("play.example:25565",false);assertEquals(-1,colorAtDistance("minecraft:cow",null,"passive",true,1,"play.example:25565"));
    }
    @Test void oldConfigDefaultsToAutoAndModeChangesPreserveRules() throws Exception {
        Settings.duplicate("Мой пресет");Settings.rule(MOB,"minecraft:pig",0x112233);
        Settings.allowServer("Play.Example:25565",true);Settings.distance(104);
        // Recreate a genuine format-1 file written by 0.1.0, which did not contain displayMode.
        String old=Files.readString(file).replace("displayMode=AUTO\n","");Files.writeString(file,old);
        Settings.load(file);assertEquals(Settings.DisplayMode.AUTO,Settings.displayMode());
        assertEquals(old,Files.readString(file));assertEquals("Мой пресет",Settings.activeName());
        Settings.displayMode(Settings.DisplayMode.MARKER);Settings.load(file);
        assertEquals(Settings.DisplayMode.MARKER,Settings.displayMode());
        assertEquals(0x112233,color("minecraft:pig","passive"));assertTrue(Settings.serverAllowed("play.example:25565"));
        assertEquals(104,Settings.distance());assertEquals("Мой пресет",Settings.activeName());
        Settings.displayMode(Settings.DisplayMode.NATIVE);Settings.load(file);
        assertEquals(Settings.DisplayMode.NATIVE,Settings.displayMode());
    }
    @Test void renderModesCycleAndReadOnlyIsRespected() throws Exception {
        assertEquals(Settings.DisplayMode.NATIVE,Settings.DisplayMode.AUTO.next());
        assertEquals(Settings.DisplayMode.SHADER,Settings.DisplayMode.NATIVE.next());
        assertEquals(Settings.DisplayMode.MARKER,Settings.DisplayMode.SHADER.next());
        assertEquals(Settings.DisplayMode.AUTO,Settings.DisplayMode.MARKER.next());
        Settings.rule(MOB,"minecraft:pig",0x123456);
        String unrecognized=Files.readString(file).replace("displayMode=AUTO","displayMode=EXPERIMENTAL");
        Files.writeString(file,unrecognized);Settings.load(file);assertTrue(Settings.readOnly());
        assertThrows(IOException.class,()->Settings.displayMode(Settings.DisplayMode.NATIVE));assertEquals(unrecognized,Files.readString(file));
    }
    @Test void perMobOverridesCanEnableDisableAndInherit() throws Exception {
        Settings.rule(GROUP,"hostile",-1);Settings.rule(MOB,"minecraft:zombie",0x000000);
        assertEquals(0,color("minecraft:zombie","hostile"));assertEquals(-1,color("minecraft:skeleton","hostile"));
        Settings.rule(MOB,"minecraft:cow",-1);assertEquals(-1,color("minecraft:cow","passive"));
        Settings.rule(MOB,"minecraft:cow",null);assertEquals(0x59E391,color("minecraft:cow","passive"));
    }
    @Test void nicknameRuleIsExactCaseInsensitiveNotAnEntityRule() throws Exception {
        Settings.rule(PLAYER,"AlEx_1",0xB977FF);Settings.rule(MOB,"minecraft:player",0x000001);
        assertEquals(0xB977FF,player("aLEX_1"));assertEquals(0xFFFFFF,player("Alex"));assertEquals(0xFFFFFF,player("Alex_12"));
        Settings.rule(PLAYER,"Alex_1",-1);assertEquals(-1,player("Alex_1"));
        Settings.rule(PLAYER,"Alex_1",null);assertEquals(0xFFFFFF,player("Alex_1"));
    }
    @Test void explicitlySelectedObjectsNeverInheritMobDefaults() throws Exception {
        for (String id : new String[]{"minecraft:arrow","minecraft:spectral_arrow","minecraft:minecart","examplemod:moving_crystal"})
            assertEquals(-1,color(id,"other"));
        Settings.rule(MOB,"minecraft:arrow",0x44BBEE);
        Settings.rule(MOB,"examplemod:moving_crystal",0x000000);
        assertEquals(0x44BBEE,color("minecraft:arrow","other"));
        assertEquals(0,color("examplemod:moving_crystal","other"));
        assertEquals(-1,color("minecraft:spectral_arrow","other"));
        assertEquals(-1,color("minecraft:minecart","other"));
        assertThrows(IllegalArgumentException.class,()->Settings.rule(GROUP,"other",0xFFFFFF));
        Settings.rule(MOB,"minecraft:arrow",null);
        assertEquals(-1,color("minecraft:arrow","other"));
        Settings.load(file);
        assertEquals(0,color("examplemod:moving_crystal","other"));
    }
    @Test void exactObjectRulesUseTheSameServerAndRangeGates() throws Exception {
        Settings.rule(MOB,"minecraft:arrow",0x11AAEE);
        assertEquals(-1,colorAtDistance("minecraft:arrow",null,"other",true,5,"server.example"));
        Settings.allowServer("server.example",true);
        assertEquals(0x11AAEE,colorAtDistance("minecraft:arrow",null,"other",true,5,"server.example"));
        assertEquals(-1,colorAtDistance("minecraft:arrow",null,"other",true,5,"different.example"));
        assertEquals(-1,colorAtDistance("minecraft:arrow",null,"other",true,68,"server.example"));
        Settings.distanceMode(Settings.DistanceMode.CHUNKS); Settings.chunkRadius(0);
        assertEquals(0x11AAEE,Settings.color("minecraft:arrow",null,"other",true,"server.example", -16,64,15,-15,400,0));
        assertEquals(-1,Settings.color("minecraft:arrow",null,"other",true,"server.example", -16,64,15,-17,64,15));
        assertEquals(-1,colorAtDistance("minecraft:arrow",null,"other",false,16,null));
        Settings.rule(MOB,"minecraft:arrow",-1);
        assertEquals(-1,colorAtDistance("minecraft:arrow",null,"other",true,5,"server.example"));
    }
    @Test void independentDistanceModesPersistAndOldPropertiesLoadWithoutWrite() throws Exception {
        Settings.distance(71); Settings.rule(MOB,"minecraft:pig",0x112233);
        String old=Files.readString(file).replaceAll("(?m)^(distanceMode|chunkRadius)=.*\\R","");
        Files.writeString(file,old);Settings.load(file);
        assertEquals(Settings.DistanceMode.BLOCKS,Settings.distanceMode());
        assertEquals(71,Settings.distance());assertEquals(4,Settings.chunkRadius());assertEquals(old,Files.readString(file));
        Settings.chunkRadius(16);Settings.distanceMode(Settings.DistanceMode.CHUNKS);Settings.load(file);
        assertEquals(71,Settings.distance());assertEquals(16,Settings.chunkRadius());assertEquals(Settings.DistanceMode.CHUNKS,Settings.distanceMode());
        Settings.distance(8);Settings.distanceMode(Settings.DistanceMode.BLOCKS);Settings.load(file);
        assertEquals(8,Settings.distance());assertEquals(16,Settings.chunkRadius());assertEquals(0x112233,color("minecraft:pig","passive"));
        byte[] before=Files.readAllBytes(file);
        assertThrows(IllegalArgumentException.class,()->Settings.chunkRadius(-1));
        assertThrows(IllegalArgumentException.class,()->Settings.chunkRadius(17));
        assertArrayEquals(before,Files.readAllBytes(file));
    }
    @Test void corruptOptionalRangePolicyIsRetainedAndFailsClosed() throws Exception {
        Settings.distance(71);
        String corrupt=Files.readString(file).replace("distanceMode=BLOCKS","distanceMode=MANHATTAN");
        Files.writeString(file,corrupt);Settings.load(file);
        assertTrue(Settings.readOnly());assertEquals(-1,color("minecraft:pig","passive"));
        assertThrows(IOException.class,()->Settings.distanceMode(Settings.DistanceMode.BLOCKS));
        assertEquals(corrupt,Files.readString(file));
    }
    @Test void unknownCategoryNeverGetsArbitraryRules() throws Exception {
        Settings.rule(MOB,"minecraft:boat",123);
        assertEquals(-1,color("minecraft:boat","misc"));assertEquals(-1,color("minecraft:boat",null));
    }
    @Test void blankPresetOnlyHighlightsExplicitChoicesAcrossRestart() throws Exception {
        Settings.createEmpty("Только друзья");for(String g:Settings.GROUPS)assertEquals(-1,colorAtDistance("minecraft:cow",null,g,false,2,null));
        Settings.rule(PLAYER,"Alex",0xDEBEEF);Settings.rule(MOB,"minecraft:allay",0xFFC040);Settings.load(file);
        assertEquals(0xDEBEEF,player("Alex"));assertEquals(-1,player("Alex_2"));
        assertEquals(0xFFC040,color("minecraft:allay","passive"));assertEquals(-1,color("minecraft:cow","passive"));
    }
    @Test void duplicateIsIndependentAndActiveSelectionPersists() throws Exception {
        Settings.rule(MOB,"example:crystal.golem",0x0102FE);Settings.duplicate("Мой • пресет");
        Settings.rule(MOB,"example:crystal.golem",3);Settings.rule(PLAYER,"Someone",4);Settings.allowServer("Play.Example:25565",true);Settings.distance(120);
        Settings.load(file);assertEquals("Мой • пресет",Settings.activeName());assertTrue(Settings.serverAllowed("play.example:25565"));assertEquals(120,Settings.distance());
        assertEquals(3,color("example:crystal.golem","passive"));assertEquals(4,player("sOmEoNe"));
        Settings.select(0);assertEquals(0x0102FE,color("example:crystal.golem","passive"));assertEquals(0xFFFFFF,player("Someone"));
    }
    @Test void canonicalNamesAndRejectedInputDoNotMutateDisk() throws Exception {
        Settings.duplicate("  Сafé  ");byte[] good=Files.readAllBytes(file);
        assertThrows(IllegalArgumentException.class,()->Settings.duplicate("Сafe\u0301"));
        assertThrows(IllegalArgumentException.class,()->Settings.rename("\n"));
        assertThrows(IllegalArgumentException.class,()->Settings.rename("bad\u202ename"));
        assertThrows(IllegalArgumentException.class,()->Settings.rule(PLAYER,"Bob*",1));
        assertThrows(IllegalArgumentException.class,()->Settings.rule(PLAYER,"Bob",0x1000000));
        assertThrows(IllegalArgumentException.class,()->Settings.rule(GROUP,"hostile",null));
        assertArrayEquals(good,Files.readAllBytes(file));
    }
    @Test void hexValidationSupportsBlackWhiteAndRejectsBadForms() {
        assertEquals(0,Settings.parseInputColor("#000000"));assertEquals(0xA1BCFF,Settings.parseInputColor(" a1bcFF "));
        for(String bad:new String[]{"#fff","-1","#ABABAB12","wrong","",null}) assertThrows(IllegalArgumentException.class,()->Settings.parseInputColor(bad));
    }
    @Test void renameDeleteAndLastPresetGuardSurviveRestart() throws Exception {
        Settings.rename("Мои мобы");assertEquals("Мои мобы",Settings.activeName());
        Settings.select(4);Settings.delete();Settings.delete();Settings.delete();Settings.delete();assertEquals("Мои мобы",Settings.activeName());
        assertThrows(IllegalArgumentException.class,Settings::delete);
        Settings.load(file);assertEquals(1,Settings.names().size());assertEquals("Мои мобы",Settings.activeName());
    }
    @Test void incompatibleOrBrokenFileNeverOverwritten() throws Exception {
        byte[] source="format=99\nactive=0\n".getBytes(StandardCharsets.UTF_8); Files.write(file,source);
        Settings.load(file);assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertEquals(-1,player("Test"));
        assertThrows(IOException.class,()->Settings.enabled(true));assertArrayEquals(source,Files.readAllBytes(file));
    }
    @Test void malformedColorPreservesConfigAndDisablesRendering() throws Exception {
        Settings.rule(MOB,"minecraft:slime",0x112233);
        String src=Files.readString(file).replace("112233","bad");Files.writeString(file,src);Settings.load(file);
        assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertEquals(src,Files.readString(file));
    }
    @Test void writeFailureNeverPublishesNewState() throws Exception {
        Path parent=temp.resolve("folder");Files.createDirectories(parent);Settings.load(parent.resolve("prefs"));
        Files.delete(parent);Files.writeString(parent,"block directory");
        assertThrows(IOException.class,()->Settings.allowServer("Play.Example:25565",true));assertFalse(Settings.serverAllowed("play.example:25565"));
    }
    @Test void limitsAndBuiltinProfilesHaveUsefulDifferences() throws Exception {
        Settings.select(1); assertNotEquals(-1,color("minecraft:cow","passive"));assertEquals(-1,color("minecraft:zombie","hostile"));assertEquals(-1,player("Test"));
        Settings.select(2); assertEquals(-1,color("minecraft:cow","passive"));assertNotEquals(-1,color("minecraft:zombie","hostile"));
        Settings.select(3);assertEquals(0xFFFFFF,player("Test"));assertEquals(-1,color("minecraft:zombie","hostile"));
        for(int i=Settings.names().size();i<Settings.MAX_PROFILES;i++)Settings.duplicate("Preset "+i);
        assertThrows(IllegalArgumentException.class,()->Settings.duplicate("Extra"));assertEquals(Settings.MAX_PROFILES,Settings.names().size());
    }
    @Test void localeNeutralPlayerIdComparison() throws Exception {
        Locale original=Locale.getDefault();
        try {Locale.setDefault(Locale.forLanguageTag("tr-TR"));Settings.rule(PLAYER,"ILLAGER",123);
            assertEquals(123,player("illager"));Settings.load(file);assertEquals(123,player("ILLAGER"));}
        finally {Locale.setDefault(original);}
    }
    @Test void movedFilesSupportModdedNamesAndUnicodePresetNames() throws Exception {
        Settings.duplicate("Белые + феи");Settings.rule(MOB,"anothermod:forest/fairy",0xC0FFEE);
        Path moved=temp.resolve("second directory/prefs");Files.createDirectories(moved.getParent());Files.copy(file,moved);Settings.load(moved);
        assertEquals("Белые + феи",Settings.activeName());assertEquals(0xC0FFEE,color("anothermod:forest/fairy","neutral"));
    }
}
