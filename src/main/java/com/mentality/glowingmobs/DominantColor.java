package com.mentality.glowingmobs;


/** Perceptual family vote on a bounded ARGB sample, not the arithmetic mean of different hues. */
final class DominantColor {
    static final int GRID=64, NONE=-1;
    private static final int HUES=24, GRAYS=5;
    private DominantColor(){}
    static int from(int[] pixels,int w,int h) {
        if(w<1||h<1||w>GRID||h>GRID||pixels.length!=w*h)return NONE;
        boolean[] pad=padding(pixels,w,h);
        long[] weight=new long[HUES+GRAYS],rr=new long[weight.length],gg=rr.clone(),bb=rr.clone();
        int neutralWeight=0;
        for(int i=0;i<pixels.length;i++){
            int p=pixels[i],a=p>>>24;if(a<40 || (pad!=null && pad[i]))continue;
            int r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),span=max-min;
            int bin;
            if(span<16||span*7<max||max<24) {
                int y=(54*r+183*g+19*b)>>8;
                bin=HUES+Math.min(GRAYS-1,y*GRAYS/256);
                neutralWeight+=a;
            }else{
                double sector=max==r?(double)(g-b)/span : max==g?2.0+(double)(b-r)/span : 4.0+(double)(r-g)/span;
                bin=Math.floorMod((int)Math.round(sector*4),HUES);
            }
            weight[bin]+=a;rr[bin]+=(long)a*r;gg[bin]+=(long)a*g;bb[bin]+=(long)a*b;
        }
        int hue=0,gray=HUES;
        long hs=0,gs=0;
        for(int i=0;i<HUES;i++){
            long s=2*weight[i]+weight[(i+HUES-1)%HUES]+weight[(i+1)%HUES];
            if(s>hs){hue=i;hs=s;}
        }
        for(int i=HUES;i<HUES+GRAYS;i++){
            long s=2*weight[i]+(i>HUES?weight[i-1]:0)+(i+1<weight.length?weight[i+1]:0);
            if(s>gs){gray=i;gs=s;}
        }
        // Keep a mostly neutral animal neutral, even when it has tiny, highly saturated eyes.
        boolean useHue=hs>0 && hs>=Math.max(gs,neutralWeight);
        int[] bins=useHue ? new int[]{hue,(hue+HUES-1)%HUES,(hue+1)%HUES}
            :new int[]{gray,gray>HUES?gray-1:-1,gray+1<weight.length?gray+1:-1};
        long n=0,r=0,g=0,b=0;
        for(int j=0;j<bins.length;j++){
            int i=bins[j];if(i<0)continue;int scale=j==0?2:1;
            n+=scale*weight[i];r+=scale*rr[i];g+=scale*gg[i];b+=scale*bb[i];
        }
        if(n==0)return NONE;
        int R=(int)((r+n/2)/n),G=(int)((g+n/2)/n),B=(int)((b+n/2)/n);
        return (R<<16)|(G<<8)|B;
    }

    /** Ignore conventional completely flat dark/chroma-key padding connected to matching corners.
     * Never delete the only color, textured dark fur, or infer the background from the screen. */
    private static boolean[] padding(int[] p,int w,int h){
        int[] corners={p[0],p[w-1],p[(h-1)*w],p[p.length-1]};
        int c=corners[0],votes=0;for(int v:corners){int n=0;for(int o:corners)if(o==v)n++;if(n>votes){votes=n;c=v;}}
        if(votes<3 || c>>>24<245)return null;
        int r=c>>16&255,g=c>>8&255,b=c&255;
        if(!(Math.max(r,Math.max(g,b))<=8 || (r>248&&g<8&&b>248)))return null;
        boolean[] seen=new boolean[p.length];int[] q=new int[p.length];int end=0;
        for(int k:new int[]{0,w-1,(h-1)*w,p.length-1})if(p[k]==c&&!seen[k]){seen[k]=true;q[end++]=k;}
        for(int at=0;at<end;at++){
            int i=q[at],x=i%w;
            if(x>0)end=add(i-1,c,p,q,seen,end);if(x+1<w)end=add(i+1,c,p,q,seen,end);
            if(i>=w)end=add(i-w,c,p,q,seen,end);if(i+w<p.length)end=add(i+w,c,p,q,seen,end);
        }
        int other=0;for(int i=0;i<p.length;i++)if(!seen[i]&&(p[i]>>>24)>=40)other++;
        return end>=p.length/6 && other>=Math.max(4,p.length/8)?seen:null;
    }
    private static int add(int k,int c,int[] p,int[] q,boolean[] seen,int end){if(!seen[k]&&p[k]==c){seen[k]=true;q[end++]=k;}return end;}
}
