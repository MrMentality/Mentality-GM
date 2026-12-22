package com.mentality.glowingmobs;
import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatHintsTest {
    @Test void vanillaArrowDragAndDownwardTickAreDifferentInAirAndWater(){
        Vec3d v=new Vec3d(0,0.2,3);
        Vec3d air=CombatHints.advance(v,false),water=CombatHints.advance(v,true);
        assertEquals(2.97,air.z,.000001);assertEquals(.148,air.y,.000001);
        assertEquals(1.8,water.z,.000001);assertEquals(.07,water.y,.000001);
        assertEquals(3,v.z);assertEquals(0,water.x);
    }
}
