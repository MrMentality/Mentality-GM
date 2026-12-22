package com.mentality.glowingmobs;
import static org.junit.jupiter.api.Assertions.*;
import static com.mentality.glowingmobs.Settings.Kind.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

class TexturePresetTest {
    @TempDir Path temp;
    Path file;
    @BeforeEach void fresh(){file=temp.resolve("profile.properties");Settings.load(file);}
    private static boolean textured(String id,String group){return Settings.usesTextureColor(id,null,group);}
    private static int base(String id,String group){return Settings.color(id,null,group,false,null,0,20,0,1,20,0);}
    @Test void newTemplateIsOptionalLocalizedAndNotNameDriven() throws Exception{
        assertEquals("Classic",Settings.activeName());assertFalse(textured("minecraft:cow","passive"));
        Settings.select(4);
        assertTrue(Settings.hasLocalizedTextureTitle(Settings.activeName()));
        for(String g:List.of("passive","neutral","hostile")){
            assertTrue(textured("mod:critter",g));assertTrue(base("mod:critter",g)>=0);
        }
        assertFalse(textured("minecraft:player","players"));assertEquals(0xFFFFFF,base("minecraft:player","players"));
        assertFalse(textured("minecraft:arrow","other"));assertEquals(-1,base("minecraft:arrow","other"));
        Settings.rule(MOB,"minecraft:arrow",0xABCDFF);assertEquals(0xABCDFF,base("minecraft:arrow","other"));
        Settings.rename("World textures");Settings.createEmpty("Texture colors");Settings.load(file);
        assertFalse(Settings.hasLocalizedTextureTitle("Texture colors"));assertFalse(textured("mod:critter","neutral"));
        Settings.select(4);assertTrue(textured("mod:critter","neutral"));
    }
    @Test void typeAndGroupOverridesRemainIndependentAfterReload() throws Exception{
        Settings.select(4);Settings.rule(MOB,"minecraft:cow",0);
        Settings.rule(MOB,"minecraft:zombie",-1); Settings.rule(GROUP,"neutral",0xF5AABB);
        Settings.load(file);assertFalse(textured("minecraft:cow","passive"));assertEquals(0,base("minecraft:cow","passive"));
        assertFalse(textured("minecraft:zombie","hostile"));assertEquals(-1,base("minecraft:zombie","hostile"));
        assertTrue(textured("minecraft:pig","passive"));assertFalse(textured("mod:fox","neutral"));assertEquals(0xF5AABB,base("mod:fox","neutral"));
        Settings.rule(MOB,"minecraft:cow",null);assertTrue(textured("minecraft:cow","passive"));
        Settings.rule(GROUP,"neutral",-1);assertEquals(-1,base("mod:fox","neutral"));Settings.enableGroupTexture("neutral");Settings.load(file);
        assertTrue(textured("mod:fox","neutral"));assertEquals(Settings.defaultGroupRgb("neutral"),base("mod:fox","neutral"));
        assertThrows(IllegalArgumentException.class,()->Settings.enableGroupTexture("players"));
        assertThrows(IllegalArgumentException.class,()->Settings.enableGroupTexture("other"));
    }
    @Test void copyRenameDeletionDoNotChangeOrResurrectTemplate() throws Exception{
        Settings.select(4);Settings.duplicate("Pale");Settings.rule(GROUP,"hostile",0xCAFE02);Settings.load(file);
        assertTrue(textured("minecraft:pig","passive"));assertFalse(textured("minecraft:zombie","hostile"));assertFalse(Settings.hasLocalizedTextureTitle("Pale"));
        Settings.select(4);assertTrue(textured("minecraft:zombie","hostile"));Settings.rename("Original");Settings.load(file);
        assertEquals(6,Settings.names().size());assertFalse(Settings.names().contains("Texture colors"));
        Settings.delete();Settings.load(file);assertEquals(5,Settings.names().size());assertFalse(Settings.names().contains("Texture colors"));
        assertEquals("Pale",Settings.activeName());
    }
    @Test void previousFullLibraryMigratesInMemoryWithoutStealingExistingNameOrIndex() throws Exception{
        Properties old=new Properties();old.setProperty("format","1");old.setProperty("active","31");old.setProperty("profiles","32");old.setProperty("enabled","true");old.setProperty("distance","80");old.setProperty("servers","0");
        for(int i=0;i<32;i++){
            String pre="p."+i+".";old.setProperty(pre+"name",switch(i){case 0->"Texture colors";case 1->"Цвет текстуры (2)";default->"Slot "+i;});
            for(String g:Settings.GROUPS)old.setProperty(pre+"group."+g,"010203");
        }
        old.setProperty("p.31.mob.mod:ant","84FF12");
        try(Writer out=Files.newBufferedWriter(file)){old.store(out,"old library");}
        byte[] before=Files.readAllBytes(file);Settings.load(file);
        assertArrayEquals(before,Files.readAllBytes(file));assertEquals(33,Settings.names().size());assertEquals(31,Settings.active());assertEquals("Slot 31",Settings.activeName());
        assertEquals(0x84FF12,base("mod:ant","passive"));assertFalse(Settings.hasLocalizedTextureTitle("Texture colors"));assertFalse(textured("mod:passive","passive"));
        assertEquals("Texture colors (3)",Settings.names().get(32));Settings.select(32);Settings.load(file);
        assertEquals(32,Settings.active());assertTrue(textured("mod:passive","passive"));assertThrows(IllegalArgumentException.class,()->Settings.duplicate("one too many"));
        Settings.delete();Settings.load(file);assertEquals(32,Settings.names().size());assertEquals(31,Settings.active());assertEquals(0x84FF12,base("mod:ant","passive"));
    }
    @Test void invalidTextureGroupFailsClosedAndDoesNotRewrite() throws Exception{
        Settings.select(4);String corrupt=Files.readString(file).replace("textureGroups.4=hostile,neutral,passive","textureGroups.4=players");
        assertNotEquals(Files.readString(file),corrupt);Files.writeString(file,corrupt);
        Settings.load(file);assertTrue(Settings.readOnly());assertFalse(Settings.enabled());assertEquals(corrupt,Files.readString(file));
    }
}
