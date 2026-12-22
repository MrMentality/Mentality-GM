package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class InvisibleStyleSettingsTest {
    @TempDir Path temp;
    private static final Set<String> NEW=Set.of("showInvisiblePlayers","invisibleColorEnabled","invisibleColor","invisibleNameSuffix");
    private void assertNewDefaults() {
        assertFalse(Settings.showInvisiblePlayers()); assertFalse(Settings.invisibleColorEnabled());
        assertFalse(Settings.invisibleNameSuffix()); assertEquals(0xB88BFF,Settings.invisibleColor());
    }
    @Test void newAnd051FilesDoNotSilentlyEnableFeaturesOrLoseMobOptIn() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);assertNewDefaults();
        assertFalse(Settings.showInvisibleMobs());assertFalse(Files.exists(f));
        Settings.select(4);Settings.rule(Settings.Kind.PLAYER,"Alex",0x235678);
        Settings.showInvisibleMobs(true);Settings.allowServer("example.test",true);
        String old=Files.readString(f).lines().filter(line->!NEW.contains(line.split("=",2)[0]))
            .collect(java.util.stream.Collectors.joining("\n","","\n"));
        Files.writeString(f,old);Settings.load(f);assertNewDefaults();
        assertTrue(Settings.showInvisibleMobs());assertFalse(Settings.readOnly());assertEquals(old,Files.readString(f));
        assertEquals(4,Settings.active()); assertTrue(Settings.serverAllowed("example.test"));
        assertEquals(0x235678,Settings.rule(Settings.Kind.PLAYER,"Alex"));
    }
    @Test void editingColorDoesNotChangeSelectionOrOptInAndOtherFieldsRoundTripIndependently() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);
        Settings.rule(Settings.Kind.PLAYER,"Alex",0x235678);Settings.invisibleColor(0xA1B2C3);
        assertFalse(Settings.showInvisibleMobs());assertFalse(Settings.showInvisiblePlayers());assertFalse(Settings.invisibleColorEnabled());
        Settings.invisibleNameSuffix(true);assertFalse(Settings.showNames());  // suffix cannot enable name labels
        Settings.showInvisiblePlayers(true);Settings.invisibleColorEnabled(true);Settings.showNames(true);Settings.load(f);
        assertTrue(Settings.showInvisiblePlayers());assertFalse(Settings.showInvisibleMobs());assertTrue(Settings.invisibleNameSuffix());
        assertTrue(Settings.invisibleColorEnabled());assertEquals(0xA1B2C3,Settings.invisibleColor());
        assertFalse(Settings.serverAllowed("unlisted.test"));assertEquals(0x235678,Settings.rule(Settings.Kind.PLAYER,"Alex"));
        Settings.invisibleColorEnabled(false); Settings.invisibleNameSuffix(false); Settings.showInvisiblePlayers(false);Settings.load(f);
        assertFalse(Settings.invisibleColorEnabled());assertFalse(Settings.invisibleNameSuffix());assertFalse(Settings.showInvisiblePlayers());
        assertTrue(Settings.showNames());assertEquals(0xA1B2C3,Settings.invisibleColor());
    }
    @Test void invalidStyleIsNeverInterpretedAsPermission() throws Exception {
        Path f=temp.resolve("mentalitygl.properties");Settings.load(f);Settings.showInvisiblePlayers(true);
        assertThrows(IllegalArgumentException.class,()->Settings.invisibleColor(-1));
        assertThrows(IllegalArgumentException.class,()->Settings.invisibleColor(0x1000000));
        String valid=Files.readString(f);
        for(String invalid:new String[]{valid.replace("invisibleColor=B88BFF","invisibleColor=off"),valid.replace("showInvisiblePlayers=true","showInvisiblePlayers=yes"),valid.replace("invisibleNameSuffix=false","invisibleNameSuffix=y")}){
            assertNotEquals(valid,invalid);Files.writeString(f,invalid);Settings.load(f);
            assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertNewDefaults();
            assertEquals(invalid,Files.readString(f));
        }
    }
}
