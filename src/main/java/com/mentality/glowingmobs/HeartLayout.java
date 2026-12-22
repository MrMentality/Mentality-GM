package com.mentality.glowingmobs;

/** Vanilla Java 1.20.1 uses half-heart (1 HP) increments, 9x9 sprites, spaced 8 px apart.
 * Do not fabricate a normal bar for an unavailable attribute or guess an absorption amount. */
final class HeartLayout {
    static final int COLUMNS=10, MAX_ROWS=4;
    enum Style {
        NORMAL(52), POISON(88), WITHER(124), GOLD(160), FROZEN(178);
        final int u;
        Style(int u){this.u=u;}
        int atlasU(boolean half){return u+(half?9:0);}
    }
    static Style style(boolean poison,boolean wither,boolean frozen){return poison?Style.POISON:wither?Style.WITHER:frozen?Style.FROZEN:Style.NORMAL;}
    enum Fill {EMPTY,HALF,FULL}
    record Health(float current,float max,float absorption,Style style,boolean hardcore,int hearts,int baseSlots) {
        boolean numeric(){return hearts==0;}
        int rows(){return (hearts+COLUMNS-1)/COLUMNS;}
        int inRow(int row){return Math.max(0,Math.min(COLUMNS,hearts-row*COLUMNS));}
        int width(){return Math.min(hearts,COLUMNS)*8+1;}
        int height(){return rows()*9;}
        int atlasV(){return hardcore?45:0;}
        Style typeAt(int index){return index<baseSlots?style:style==Style.WITHER?Style.WITHER:Style.GOLD;}
        Fill fillAt(int index){
            if(index<0||index>=hearts)return Fill.EMPTY;
            float amount=index<baseSlots?current:absorption;int n=index<baseSlots?index:index-baseSlots;
            int units=(int)Math.ceil(amount)-2*n;
            return units>=2?Fill.FULL:units==1?Fill.HALF:Fill.EMPTY;
        }
    }
    static Health of(float current,float max,float absorption,Style style,boolean hardcore){
        if(!Float.isFinite(current)||!Float.isFinite(max)||current<0||max<=0)return null;
        if(!Float.isFinite(absorption)||absorption<0)absorption=0; // omit unknowable extras, not base HP
        // Check before narrowing (modded attributes may be extremely large).
        double base=Math.ceil(max/2.0), total=base+Math.ceil(absorption/2.0);
        if(total>MAX_ROWS*COLUMNS || current>max)return new Health(current,max,absorption,style,hardcore,0,0);
        return new Health(current,max,absorption,style,hardcore,(int)total,(int)base);
    }
    static String amount(float hp){
        String x=Float.toString(hp);return x.endsWith(".0")?x.substring(0,x.length()-2):x;
    }
    record Rect(int x,int y,int w,int h){
        boolean touches(Rect o){return x<o.x+o.w+1 && x+w+1>o.x && y<o.y+o.h+1 && y+h+1>o.y;}
    }
    static Rect above(int nameCenterX,int nameTop,int w,int h,int viewportWidth){
        // Keep the entire panel above its own name or don't place it; never pin orphan hearts to the screen edge.
        if(w<=0||h<=0||w>viewportWidth-4||nameTop<h+3)return null;
        return new Rect(Math.max(2,Math.min(viewportWidth-w-2,nameCenterX-w/2)),nameTop-2-h,w,h);
    }
}
