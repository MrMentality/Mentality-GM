package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class InvisibleMobSettingsTest {
    @TempDir Path temp;

    @Test void newAndLegacyFilesDoNotOptInOrRewriteOnLoad() throws Exception {
        Path file=temp.resolve("mentalitygl.properties");
        Settings.load(file);
        assertFalse(Settings.showInvisibleMobs());
        assertFalse(Files.exists(file));

        Settings.select(4); // keep the old active texture profile, its overrides, and server opt-ins
        Settings.rule(Settings.Kind.MOB,"minecraft:pig",0x123456);
        Settings.allowServer("example.test",true);
        String old=Files.readString(file).replace("showInvisibleMobs=false\n","");
        assertFalse(old.contains("showInvisibleMobs"));
        Files.writeString(file,old);
        Settings.load(file);
        assertFalse(Settings.readOnly());
        assertFalse(Settings.showInvisibleMobs());
        assertEquals(old,Files.readString(file));
        assertEquals(4,Settings.active());
        assertEquals(0x123456,Settings.rule(Settings.Kind.MOB,"minecraft:pig"));
        assertTrue(Settings.serverAllowed("example.test"));
    }

    @Test void explicitOptInAndOptOutPersistIndependentlyOfRulesAndModes() throws Exception {
        Path file=temp.resolve("mentalitygl.properties");
        Settings.load(file); Settings.showInvisibleMobs(true);
        Settings.displayMode(Settings.DisplayMode.SHADER);
        Settings.showNames(false); Settings.select(2);
        Settings.load(file);
        assertTrue(Settings.showInvisibleMobs());
        assertFalse(Settings.showNames());
        assertEquals(Settings.DisplayMode.SHADER,Settings.displayMode());
        assertEquals(2,Settings.active());
        assertFalse(Settings.serverAllowed("unlisted.test"));
        assertEquals(-1,Settings.color("minecraft:pig",null,"passive",false,null,0,0,0,2,0,0));
        Settings.showInvisibleMobs(false); Settings.load(file);
        assertFalse(Settings.showInvisibleMobs());
        assertEquals(2,Settings.active());
    }

    @Test void malformedOptInIsNeverTreatedAsPermissionOrOverwritten() throws Exception {
        Path file=temp.resolve("mentalitygl.properties");
        Settings.load(file);Settings.showInvisibleMobs(true);
        String invalid=Files.readString(file).replace("showInvisibleMobs=true","showInvisibleMobs=yes");
        Files.writeString(file,invalid);Settings.load(file);
        assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertFalse(Settings.showInvisibleMobs());
        assertThrows(IOException.class,()->Settings.showInvisibleMobs(true));
        assertEquals(invalid,Files.readString(file));
    }
}
