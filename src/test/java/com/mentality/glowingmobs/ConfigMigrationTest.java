package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ConfigMigrationTest {
    @TempDir Path temp;
    private Path old(){return temp.resolve(Settings.LEGACY_CONFIG_NAME);}
    private Path current(){return temp.resolve(Settings.CONFIG_NAME);}
    private byte[] writeLegacy() throws Exception {
        Settings.load(old());
        Settings.duplicate("Мой пресет");Settings.showHealthHearts(true);Settings.healthRangeLinked(false);
        Settings.healthDistance(119);Settings.rule(Settings.Kind.PLAYER,"Builder",0x142368);
        Files.writeString(old(),"# Разметка владельца: é\r\n",StandardOpenOption.APPEND);
        return Files.readAllBytes(old());
    }
    @Test void newInstallDoesNotWriteUntilEditAndNeverCreatesLegacy() throws Exception {
        Settings.loadConfigDir(temp);assertFalse(Files.exists(current()));assertFalse(Files.exists(old()));
        assertFalse(Settings.readOnly());Settings.showNames(true);assertTrue(Files.exists(current()));assertFalse(Files.exists(old()));
    }
    @Test void byteExactMigrationKeepsIndependentOldFileAndAllOptions() throws Exception {
        byte[] source=writeLegacy();Settings.loadConfigDir(temp);
        assertArrayEquals(source,Files.readAllBytes(current()));assertArrayEquals(source,Files.readAllBytes(old()));
        assertFalse(Files.isSameFile(current(),old()));assertEquals("Мой пресет",Settings.activeName());
        assertTrue(Settings.showHealthHearts());assertEquals(119,Settings.healthDistance());
        assertEquals(0x142368,Settings.rule(Settings.Kind.PLAYER,"Builder"));
        Settings.healthDistance(57);assertArrayEquals(source,Files.readAllBytes(old()));
        Settings.loadConfigDir(temp);assertEquals(57,Settings.healthDistance());assertFalse(Settings.readOnly());
    }
    @Test void newFileWinsEvenWhenInvalidNeverOverwrittenByLegacy() throws Exception {
        byte[] source=writeLegacy();Settings.load(current());Settings.enabled(false);
        byte[] existing=Files.readAllBytes(current());Settings.loadConfigDir(temp);assertFalse(Settings.enabled());
        assertFalse(Settings.readOnly());assertArrayEquals(existing,Files.readAllBytes(current()));
        Files.writeString(current(),"format=8888\n");Settings.loadConfigDir(temp);
        assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertEquals("format=8888\n",Files.readString(current()));
        assertArrayEquals(source,Files.readAllBytes(old()));
    }
    @Test void invalidLegacyPreservedAndWritesDisabled() throws Exception {
        Files.writeString(old(),"format=8888\n");Settings.loadConfigDir(temp);
        assertFalse(Files.exists(current()));assertEquals("format=8888\n",Files.readString(old()));
        assertFalse(Settings.enabled());assertTrue(Settings.readOnly());assertThrows(IOException.class,()->Settings.showNames(true));
    }
    @Test void readOnlyLegacyUsedWithoutMovingOrSaving() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"));
        byte[] source=writeLegacy();Files.setPosixFilePermissions(old(),PosixFilePermissions.fromString("r--r--r--"));
        Settings.loadConfigDir(temp);assertTrue(Settings.readOnly());assertTrue(Settings.showHealthHearts());
        assertFalse(Files.exists(current()));assertArrayEquals(source,Files.readAllBytes(old()));assertThrows(IOException.class,()->Settings.showNames(true));
    }
    @Test void cannotOverwriteDestinationEvenWhenTwoClientsPublish() throws Exception {
        var gate=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        byte[] a="first complete file".getBytes(), b="second complete file".getBytes();
        try {
            var results=java.util.stream.Stream.of(a,b).map(payload->pool.submit(()->{
                gate.await();try {Settings.publishCopy(current(),payload);return true;}
                catch(FileAlreadyExistsException lost){return false;}
            })).toList();
            gate.countDown();
            assertNotEquals(results.get(0).get(5,TimeUnit.SECONDS),results.get(1).get(5,TimeUnit.SECONDS));
            byte[] winner=Files.readAllBytes(current());assertTrue(Arrays.equals(a,winner)||Arrays.equals(b,winner));
            assertThrows(FileAlreadyExistsException.class,()->Settings.publishCopy(current(),new byte[0]));
            assertArrayEquals(winner,Files.readAllBytes(current()));try(var files=Files.list(temp)){assertEquals(1,files.count());}
        } finally {pool.shutdownNow();}
    }
}
