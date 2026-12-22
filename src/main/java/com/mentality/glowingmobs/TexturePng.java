package com.mentality.glowingmobs;

import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** PNG preview with bounded input bytes, source dimensions, sampled output and no disk-cache files. */
final class TexturePng {
    private static final long BYTE_LIMIT=8L*1024*1024, PIXEL_LIMIT=16_777_216;
    private TexturePng(){}
    static int dominant(InputStream stream) throws IOException {
        var readers=ImageIO.getImageReadersByFormatName("png");if(!readers.hasNext())return -1;
        ImageReader reader=readers.next();
        try(var in=new MemoryCacheImageInputStream(new FilterInputStream(stream){
            private long left=BYTE_LIMIT;
            @Override public int read() throws IOException{if(left<=0)throw new IOException("PNG limit");int b=super.read();if(b!=-1)left--;return b;}
            @Override public int read(byte[] b,int off,int len)throws IOException{if(len==0)return 0;if(left<=0)throw new IOException("PNG limit");
                int n=super.read(b,off,(int)Math.min(left,len));if(n>0)left-=n;return n;}
        })){
            reader.setInput(in,true,true);
            int w=reader.getWidth(0),h=reader.getHeight(0);
            if(w<=0||h<=0||w>8192||h>8192||(long)w*h>PIXEL_LIMIT)return -1;
            var param=reader.getDefaultReadParam();
            int sx=(w+63)/64,sy=(h+63)/64;
            param.setSourceSubsampling(sx,sy,sx/2,sy/2);
            BufferedImage result=reader.read(0,param);int rw=result.getWidth(),rh=result.getHeight();
            return DominantColor.from(result.getRGB(0,0,rw,rh,null,0,rw),rw,rh);
        }finally{reader.dispose();}
    }
}
