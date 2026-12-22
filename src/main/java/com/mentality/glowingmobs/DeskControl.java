package com.mentality.glowingmobs;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** A native keyboard/narration-aware button with our own control surface. */
final class DeskControl extends ButtonWidget {
    enum Style { ACTION, PRIMARY, ROW, TAB, CHIP, COLOR, SWITCH, DANGER }
    static final int PAPER=0xFF151721, INK=0xFFF1F1F6, SOFT=0xFFB4B5CB, EDGE=0xFF444553,
            PANEL=0xFF1F212E, TILE=0xFF2C2E3D, VIOLET=0xFFCAB6FF, LIVE=0xFFB7EE9C;
    static int mix(int from,int to,float how){
        int a=0;
        for(int i=0;i<24;i+=8){
            int x=(from>>>i)&255,y=(to>>>i)&255;a|=(Math.round(x+(y-x)*how)&255)<<i;
        }
        return 0xFF000000|a;
    }
    // Preserve the exact swatch but lift dark accents on dark surfaces for legibility.
    static int accent(){
        int rgb=Settings.accentColor();
        int l=(54*(rgb>>16&255)+183*(rgb>>8&255)+19*(rgb&255))/256;
        return l>=154?(0xFF000000|rgb):mix(rgb,0xFFFFFF,(154-l)/(float)(255-l));
    }
    private static final String[][] ICONS={
        {"0111110","1100011","1001001","1011101","1001001","1100011","0111110"},
        {"0011100","0100010","0100010","0011100","0111110","1000001","1000001"},
        {"1111100","1000100","1011111","1010001","1110001","0010001","0011111"},
        {"0100010","0101111","1111010","0100010","0100010","0101111","0100010"}
    };
    private final TextRenderer font;
    private Style style=Style.ACTION;
    private boolean chosen, rail;
    private long lastPaint;
    private float hoverEase;
    private int index=-1, tint=-1;
    DeskControl(TextRenderer f,int x,int y,int w,int h,Text message,Runnable action) {
        super(x,y,w,h,message,b->action.run(),DEFAULT_NARRATION_SUPPLIER);
        font=f;
    }
    DeskControl style(Style s) {style=s;return this;}
    DeskControl selected(boolean value) {chosen=value;return this;}
    DeskControl nav(int n,boolean vertical) {index=n;rail=vertical;return style(Style.TAB);}
    DeskControl tint(int rgb) {tint=rgb;return this;}
    private static void box(DrawContext c,int x,int y,int w,int h,int rgb) {
        c.fill(x+1,y,x+w-1,y+h,rgb);
        if(h>2)c.fill(x,y+1,x+w,y+h-1,rgb);
    }
    private void glyph(DrawContext c,int x,int y,int color) {
        if(index<0||index>=ICONS.length)return;
        String[] pattern=ICONS[index];
        for(int j=0;j<pattern.length;j++)for(int i=0;i<pattern[j].length();i++)
            if(pattern[j].charAt(i)=='1')c.fill(x+i,y+j,x+i+1,y+j+1,color);
    }
    @Override protected void renderButton(DrawContext c,int mx,int my,float delta) {
        int x=getX(),y=getY(),w=getWidth(),h=getHeight(),cy=y+h/2;
        boolean over=active&&(isHovered()||isFocused());
        long now=System.nanoTime();float target=over?1:0;
        float step=lastPaint==0?1:Math.min(1,(now-lastPaint)/100000000f);lastPaint=now;
        hoverEase=Settings.menuAnimations()?hoverEase+(target-hoverEase)*step:target;
        int accent=accent(), chosenTile=mix(PANEL,accent,0.22f);
        int bg=!active?0xFF232431:mix(TILE,0xFF414052,hoverEase);
        if(style==Style.ROW||style==Style.TAB)bg=chosen?chosenTile:mix(PANEL,0xFF323241,hoverEase);
        if(style==Style.CHIP&&chosen)bg=chosenTile;
        if(style==Style.PRIMARY&&active)bg=mix(accent,0xFFFFFFFF,hoverEase*.27f);
        if(style==Style.DANGER&&active)bg=over?0xFF563746:0xFF382A38;
        c.fill(x+1,y+h-1,x+w-1,y+h,EDGE);
        box(c,x,y,w,h,bg);
        int color=style==Style.PRIMARY&&active?0xFF21162F:!active?0xFF9293A7:chosen?accent:INK;
        if(style==Style.DANGER&&active)color=0xFFFFB8BD;
        if(style==Style.COLOR){
            box(c,x+3,y+3,w-6,h-6,0xFF000000|tint);
            if(chosen)c.drawBorder(x+1,y+1,w-2,h-2,INK);
        } else {
            int start=x+3,end=x+w-3;
            boolean alignLeft=style==Style.ROW||style==Style.SWITCH||style==Style.TAB&&rail;
            if(style==Style.TAB) {
                if(chosen) {
                    if(rail)c.fill(x,y+3,x+2,y+h-3,accent); else c.fill(x+3,y+h-2,x+w-3,y+h,accent);
                }
                if(rail){glyph(c,x+8,cy-4,chosen?accent:SOFT);start=x+21;}
            }
            if(style==Style.ROW) {
                c.fill(x+3,cy-3,x+5,cy+3,chosen?accent:tint>=0?(0xFF000000|tint):EDGE);
                start=x+9;
            }
            if(style==Style.SWITCH) {
                int sx=x+w-24; box(c,sx,cy-4,18,9,!active?EDGE:chosen?mix(EDGE,accent,.45f):EDGE);
                box(c,sx+(chosen?10:2),cy-3,6,7,chosen?accent:SOFT);start=x+6;end=sx-2;
            }
            String label=getMessage().getString();
            if(font.getWidth(label)>end-start)label=font.trimToWidth(label,Math.max(0,end-start-font.getWidth("…")))+"…";
            int tx=alignLeft?start:Math.max(start,(start+end-font.getWidth(label))/2);
            c.drawText(font,label,tx,cy-4,color,false);
        }
        if(isFocused()&&active)c.drawBorder(x,y,w,h,accent);
    }
}
