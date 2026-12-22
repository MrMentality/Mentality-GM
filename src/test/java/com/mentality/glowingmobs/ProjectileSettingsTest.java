package com.mentality.glowingmobs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;

import static com.mentality.glowingmobs.Settings.Projectile.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectileSettingsTest {
    @TempDir Path temp;
    Path file;
    @BeforeEach void start(){file=temp.resolve("mentalitygl.properties");Settings.load(file);}

    @Test void pristineConfigIsUntouchedAndPredictionsDefaultOff(){
        assertFalse(Files.exists(file));assertFalse(Settings.anyProjectileEnabled());assertEquals(0,Settings.projectileCount());
        for(var kind:Settings.Projectile.values())assertFalse(Settings.projectileEnabled(kind));
    }
    @Test void oldBowSettingAndSharedColorKeepExactMeaningWithoutAWrite() throws Exception {
        Settings.bowColor(0x005500);Settings.showHealthHearts(true);Settings.select(2);
        // Synthesize the precise old key set: the only 0.8 keys added have the projectile. prefix.
        for(boolean value: new boolean[]{true,false}){
            Settings.bowIndicator(value);
            String old=Files.readString(file).lines().filter(s->!s.startsWith("projectile.")).collect(Collectors.joining("\n"))+"\n";
            Files.writeString(file,old);Settings.load(file);
            assertEquals(old,Files.readString(file));assertFalse(Settings.readOnly());
            assertEquals(value,Settings.projectileEnabled(BOW));assertEquals(value,Settings.anyProjectileEnabled());
            assertEquals(value?1:0,Settings.projectileCount());
            for(var k:Settings.Projectile.values())if(k!=BOW)assertFalse(Settings.projectileEnabled(k));
            assertEquals(0x005500,Settings.bowColor());assertTrue(Settings.showHealthHearts());assertEquals(2,Settings.active());
        }
    }
    @Test void everyTypeRoundTripsIndependentlyAndDoesNotAuthorizeOrEnableMelee() throws Exception {
        for(var kind:Settings.Projectile.values()){
            Settings.projectileEnabled(kind,true);Settings.load(file);assertFalse(Settings.readOnly());
            assertTrue(Settings.anyProjectileEnabled());assertEquals(1,Settings.projectileCount());
            for(var k:Settings.Projectile.values())assertEquals(k==kind,Settings.projectileEnabled(k));
            assertEquals(kind==BOW,Settings.bowIndicator());assertFalse(Settings.meleeIndicator());assertFalse(Settings.serverAllowed("private.test"));
            Settings.projectileEnabled(kind,false);Settings.load(file);assertFalse(Settings.anyProjectileEnabled());
        }
    }
    @Test void bowAliasDoesNotToggleOtherTypesAndCopiesRetainTheSet() throws Exception {
        Settings.projectileEnabled(SNOWBALL,true);Settings.projectileEnabled(CROSSBOW_ARROW,true);
        Settings.bowIndicator(true);assertEquals(3,Settings.projectileCount());
        Settings.bowIndicator(false);Settings.duplicate("Personal");Settings.bowColor(0x6400EB);Settings.showNames(true);Settings.load(file);
        assertEquals(2,Settings.projectileCount());assertTrue(Settings.projectileEnabled(SNOWBALL));assertFalse(Settings.projectileEnabled(BOW));
        assertTrue(Settings.projectileEnabled(CROSSBOW_ARROW));assertFalse(Settings.projectileEnabled(CROSSBOW_FIREWORK));
        assertEquals("Personal",Settings.activeName());assertEquals(0x6400EB,Settings.bowColor());assertTrue(Settings.showNames());
    }
    @Test void invalidKnownTypeValuePreservesFileAndDisablesPredictions() throws Exception {
        Settings.projectileEnabled(TRIDENT,true);String old=Files.readString(file);
        String bad=old.replace("projectile.trident=true","projectile.trident=perhaps");assertNotEquals(old,bad);
        Files.writeString(file,bad);Settings.load(file);assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertFalse(Settings.anyProjectileEnabled());
        assertThrows(IOException.class,()->Settings.projectileEnabled(TRIDENT,false));assertEquals(bad,Files.readString(file));
    }
}
