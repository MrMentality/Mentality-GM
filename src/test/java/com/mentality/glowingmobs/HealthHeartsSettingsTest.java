package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class HealthHeartsSettingsTest {
    @TempDir Path temp;

    @Test void newAnd06ConfigurationsDefaultOffWithoutMigrationWrites() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);
        assertFalse(Settings.showHealthHearts()); assertFalse(Files.exists(f));
        Settings.select(4); Settings.showNames(true); Settings.invisibleNameSuffix(true);
        Settings.invisibleColor(0x24B7EC); Settings.rule(Settings.Kind.PLAYER,"Alex",0xAB9012);
        String old=Files.readString(f).replace("showHealthHearts=false"+System.lineSeparator(),"");
        assertFalse(old.contains("showHealthHearts")); Files.writeString(f,old);Settings.load(f);
        assertFalse(Settings.showHealthHearts());assertEquals(old,Files.readString(f));
        assertEquals(4,Settings.active()); assertTrue(Settings.showNames()); assertTrue(Settings.invisibleNameSuffix());
        assertEquals(0x24B7EC,Settings.invisibleColor()); assertEquals(0xAB9012,Settings.rule(Settings.Kind.PLAYER,"Alex"));
    }

    @Test void optInPersistsButNeverEnablesNamesRangeOverridesOrServerAccess() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);
        Settings.select(3);Settings.showHealthHearts(true);Settings.load(f); assertTrue(Settings.showHealthHearts());
        assertFalse(Settings.showNames());assertFalse(Settings.labelIncludes(0,0,0,1,0,0));
        assertFalse(Settings.serverAllowed("private.test"));assertEquals(-1,Settings.color("minecraft:pig",null,"passive",false,null,0,0,0,1,0,0));
        Settings.showNames(true); Settings.labelRangeLinked(false);Settings.labelDistance(8);Settings.load(f);
        assertTrue(Settings.showHealthHearts());assertTrue(Settings.labelIncludes(0,0,0,2,0,0));
        assertFalse(Settings.labelIncludes(0,0,0,9,0,0));
        Settings.showHealthHearts(false);Settings.load(f);assertFalse(Settings.showHealthHearts());assertTrue(Settings.showNames());
    }

    @Test void malformedOptInPreservesPreviousFileAndDisablesOverlay() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);Settings.showHealthHearts(true);
        String invalid=Files.readString(f).replace("showHealthHearts=true","showHealthHearts=enabled");
        Files.writeString(f,invalid);Settings.load(f);
        assertFalse(Settings.showHealthHearts());assertTrue(Settings.readOnly());assertFalse(Settings.enabled());
        assertThrows(IOException.class,()->Settings.showHealthHearts(true));assertEquals(invalid,Files.readString(f));
    }
}
