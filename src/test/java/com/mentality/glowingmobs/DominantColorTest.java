package com.mentality.glowingmobs;

import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DominantColorTest {
    @Test void noOpaquePixelsUsesFallbackEvenWithStrongHiddenRgb(){
        int[] p=new int[64];Arrays.fill(p,0x1AFF0080);
        assertEquals(-1,DominantColor.from(p,8,8));
    }
    @Test void distinctFamiliesDoNotAverageToBrownOrGray(){
        int[] p=new int[100];Arrays.fill(p,0,60,0xFFFF4500);Arrays.fill(p,60,100,0xFF0092FF);
        assertEquals(0xFF4500,DominantColor.from(p,10,10));
    }
    @Test void redVotesSpanCircularHueBoundary(){
        int[] p=new int[100];Arrays.fill(p,0,34,0xFFED0038);Arrays.fill(p,34,72,0xFFED2800);Arrays.fill(p,72,100,0xFF00CC00);
        int d=DominantColor.from(p,10,10);assertTrue((d>>16)>205);assertTrue((d>>8&255)<60);
    }
    @Test void transparentApronAndNearlyInvisibleLuminousSpeckDontVote(){
        int[] p=new int[64];Arrays.fill(p,0x010000FF);p[25]=0xFF22CC44;
        assertEquals(0x22CC44,DominantColor.from(p,8,8));
    }
    @Test void conservativeFlatCornerPaddingDoesNotHideUniformOrDarkAnimals(){
        int[] p=new int[64];Arrays.fill(p,0xFF040404);
        assertEquals(0x040404,DominantColor.from(p,8,8));
        p[23]=0xFFFF3377;assertEquals(0x040404,DominantColor.from(p,8,8));
        for(int y=2;y<6;y++)for(int x=2;x<6;x++)p[8*y+x]=0xFFDDA022;
        assertEquals(0xDDA022,DominantColor.from(p,8,8));
    }
    @Test void monochromeDominanceAndBounds(){
        int[] p=new int[36];Arrays.fill(p,0xFFF4F4F4);p[0]=0xFF0088FF;
        assertEquals(0xF4F4F4,DominantColor.from(p,6,6));
        assertEquals(-1,DominantColor.from(new int[4225],65,65));
    }
    @Test void realPngDecodesOddNonSquareHiResAndRejectsJunk() throws Exception{
        BufferedImage im=new BufferedImage(129,257,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<im.getHeight();y++)for(int x=0;x<im.getWidth();x++)im.setRGB(x,y,0xFF1537AC);
        ByteArrayOutputStream out=new ByteArrayOutputStream();assertTrue(ImageIO.write(im,"PNG",out));
        assertEquals(0x1537AC,TexturePng.dominant(new ByteArrayInputStream(out.toByteArray())));
        assertThrows(IOException.class,()->TexturePng.dominant(new ByteArrayInputStream(new byte[]{1,2,3})));
    }
    @Test void cacheDeduplicatesAndDoesNotPublishStaleReloadResults(){
        Queue<Runnable> jobs=new ArrayDeque<>();PaletteCache<String> c=new PaletteCache<>(2,jobs::add);
        assertEquals(-1,c.get("fox",()->1));assertEquals(-1,c.get("fox",()->8));assertEquals(1,jobs.size());
        Runnable old=jobs.remove();c.clear();c.get("fox",()->2);jobs.remove().run();old.run();
        assertEquals(2,c.get("fox",()->8));assertTrue(jobs.isEmpty());
    }
    @Test void cacheHandlesEvictionFailureAndBusyWorker(){
        Queue<Runnable> jobs=new ArrayDeque<>();PaletteCache<String> c=new PaletteCache<>(1,jobs::add);
        c.get("a",()->10);c.get("b",()->20);jobs.remove().run();jobs.remove().run();
        assertEquals(20,c.get("b",()->42));assertEquals(-1,c.get("a",()->{throw new IllegalStateException();}));
        jobs.remove().run();assertEquals(-1,c.get("a",()->42));assertTrue(jobs.isEmpty());
        final boolean[] full={false};PaletteCache<String> tiny=new PaletteCache<>(1,r->{if(full[0])throw new RejectedExecutionException();r.run();});
        tiny.get("a",()->1);full[0]=true;assertEquals(-1,tiny.get("b",()->2));assertEquals(1,tiny.get("a",()->3));
    }
}
