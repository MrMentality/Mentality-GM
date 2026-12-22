package com.mentality.glowingmobs;
import static org.junit.jupiter.api.Assertions.*;
import static com.mentality.glowingmobs.HeartLayout.Fill.*;
import static com.mentality.glowingmobs.HeartLayout.Style.*;
import org.junit.jupiter.api.Test;
class HeartLayoutTest {
    private static HeartLayout.Health hp(float current,float max,float gold){
        return HeartLayout.of(current,max,gold,NORMAL,false);
    }
    @Test void tenPerRowActualDamageAndFractionUseHalfUnits(){
        var h=hp(15,20,0);assertEquals(10,h.hearts());assertEquals(1,h.rows());assertEquals(81,h.width());
        for(int i=0;i<7;i++)assertEquals(FULL,h.fillAt(i));assertEquals(HALF,h.fillAt(7));assertEquals(EMPTY,h.fillAt(8));
        assertEquals(HALF,hp(.125f,20,0).fillAt(0));assertEquals(EMPTY,hp(0,20,0).fillAt(0));assertEquals(FULL,hp(1.1f,20,0).fillAt(0));
    }
    @Test void rowsAndOddMaxDoNotOverstateRemainingCapacity(){
        var h=hp(31,40,0);assertEquals(2,h.rows());assertEquals(10,h.inRow(1));assertEquals(HALF,h.fillAt(15));assertEquals(EMPTY,h.fillAt(16));
        h=hp(21,21,0);assertEquals(2,h.rows());assertEquals(1,h.inRow(1));assertEquals(HALF,h.fillAt(10));assertEquals(40,hp(80,80,0).hearts());
    }
    @Test void extraGoldStartsAfterMaxNotAfterCurrent(){
        var h=hp(9,11,3);assertEquals(8,h.hearts());assertEquals(EMPTY,h.fillAt(5));assertEquals(NORMAL,h.typeAt(5));
        assertEquals(GOLD,h.typeAt(6));assertEquals(FULL,h.fillAt(6));assertEquals(GOLD,h.typeAt(7));assertEquals(HALF,h.fillAt(7));
    }
    @Test void exactOverflowBoundsWorkEvenForHugeModdedAttributes(){
        assertTrue(hp(193,200,0).numeric());assertTrue(hp(20,80,.5f).numeric());assertTrue(hp(20,Float.MAX_VALUE,0).numeric());
        assertTrue(hp(25,20,0).numeric());assertEquals("193",HeartLayout.amount(193));assertEquals("193.125",HeartLayout.amount(193.125f));
        assertEquals(0,hp(20,20,Float.NaN).absorption());assertNull(hp(Float.NaN,20,0));assertNull(hp(-1,20,0));
        assertNull(hp(1,Float.POSITIVE_INFINITY,0));assertNull(hp(0,0,0));
    }
    @Test void actualVanillaAtlasTexelsAndCombinedEffectPriority(){
        assertEquals(52,NORMAL.atlasU(false));assertEquals(61,NORMAL.atlasU(true));
        assertEquals(88,POISON.atlasU(false));assertEquals(97,POISON.atlasU(true));
        assertEquals(124,WITHER.atlasU(false));assertEquals(160,GOLD.atlasU(false));assertEquals(178,FROZEN.atlasU(false));
        assertEquals(POISON,HeartLayout.style(true,true,true));assertEquals(WITHER,HeartLayout.style(false,true,true));assertEquals(FROZEN,HeartLayout.style(false,false,true));
        var h=HeartLayout.of(9,20,4,WITHER,true);assertEquals(45,h.atlasV());assertEquals(WITHER,h.typeAt(10));assertEquals(0,hp(1,20,0).atlasV());
    }
    @Test void areaCannotDetachFromLabelOrOverlapAnother(){
        var a=HeartLayout.above(0,20,81,9,180);assertEquals(new HeartLayout.Rect(2,9,81,9),a);
        assertNull(HeartLayout.above(70,9,81,9,180));assertNull(HeartLayout.above(70,40,81,9,60));
        assertTrue(a.touches(new HeartLayout.Rect(81,8,7,10)));assertFalse(a.touches(new HeartLayout.Rect(2,20,10,9)));
    }
}
