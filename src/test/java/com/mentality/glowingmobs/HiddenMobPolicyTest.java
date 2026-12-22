package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HiddenMobPolicyTest {
    @Test void switchesAdmitOnlyTheirInvisibleKindNeverProjectilesOrArmorStands(){
        for(boolean m:new boolean[]{false,true})for(boolean p:new boolean[]{false,true}){
            assertEquals(m,HiddenMobPolicy.visibleToOverlay(true,HiddenMobPolicy.allowHidden(true,false,m,p)));
            assertEquals(p,HiddenMobPolicy.visibleToOverlay(true,HiddenMobPolicy.allowHidden(false,true,m,p)));
            assertFalse(HiddenMobPolicy.visibleToOverlay(true,HiddenMobPolicy.allowHidden(false,false,m,p)));
            assertTrue(HiddenMobPolicy.visibleToOverlay(false,HiddenMobPolicy.allowHidden(false,true,m,p)));
        }
    }
    @Test void colorRequiresSelectionRealInvisibilityOptInAndExplicitOverride(){
        for(int base:new int[]{-1,0x444444})for(boolean actual : new boolean[]{true,false})
        for(boolean allow : new boolean[]{true,false})for(boolean color : new boolean[]{true,false})
            assertEquals(base>=0&&actual&&allow&&color ? 0x020304:base,HiddenMobPolicy.chooseColor(base,actual,allow,color,0x020304));
    }
    @Test void suffixIndependentOfOverrideAndAlreadyViewableTeammatesMayBeAnnotated(){
        assertFalse(HiddenMobPolicy.annotate(false,true,true));assertFalse(HiddenMobPolicy.annotate(true,false,true));
        assertFalse(HiddenMobPolicy.annotate(true,true,false));assertTrue(HiddenMobPolicy.annotate(true,true,true));
    }
    @Test void cannotSupplyOrdinaryBodyOrDuplicateSomethingVanillaAlreadyRenders(){
        for(boolean selected : new boolean[]{true,false})for(boolean layer : new boolean[]{true,false})
        for(boolean visible : new boolean[]{true,false})for(boolean translucent : new boolean[]{true,false})
            assertEquals(selected && !layer && !visible && !translucent,
                HiddenMobPolicy.needsPrivateBody(selected,layer,visible,translucent));
    }
}
