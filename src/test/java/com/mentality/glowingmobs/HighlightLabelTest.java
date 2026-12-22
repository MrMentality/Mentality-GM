package com.mentality.glowingmobs;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HighlightLabelTest {
    private static String label(String n,String s,int width){return HighlightLabel.fit(n,s,width,x->x.length()*6,(x,w)->x.substring(0,Math.min(x.length(),w/6)));}
    @Test void keepsEntireRussianTagWhenLongNameMustBeShortened(){
        String s="(невидимый)",n="Странствующий торговец с очень длинным именем";
        String x=label(n,s,150);assertTrue(x.endsWith("… "+s));assertTrue(x.startsWith("Странств"));assertTrue(x.length()*6<=142);
    }
    @Test void roomForOrdinaryNameAndSuffixOnWiderScreens(){
        assertEquals("Странствующий торговец (невидимый)",label("Странствующий торговец","(невидимый)",360));
        assertEquals("Player",label("Player","",360));
    }
}
