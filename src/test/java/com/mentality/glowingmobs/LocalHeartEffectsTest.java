package com.mentality.glowingmobs;

import java.util.HashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalHeartEffectsTest {
    @Test void onlyEnabledTrueSingleplayerOnLocalTransportAndNotPublishedOpensTheBridge(){
        for(int i=0;i<16;i++){
            boolean en=(i&1)!=0,sp=(i&2)!=0,local=(i&4)!=0,pub=(i&8)!=0;
            assertEquals(i==7,LocalHeartEffects.privateLocal(en,sp,local,pub));
        }
    }
    @Test void exactAbsenceIsNotMistakenForMissingOrStaleEvidence(){
        assertEquals(0,LocalHeartEffects.preferKnown(0,true,true));
        assertEquals(1,LocalHeartEffects.preferKnown(-1,true,false));
        assertEquals(2,LocalHeartEffects.preferKnown(-1,false,true));
        assertEquals(3,LocalHeartEffects.preferKnown(-1,true,true));
    }
    @Test void immutableSnapshotMatchesUuidAndRuntimeIdOnlyAndExpires(){
        var u=UUID.randomUUID();var other=UUID.randomUUID();
        var map=new HashMap<UUID,LocalHeartEffects.Value>();map.put(u,new LocalHeartEffects.Value(73,1));
        var sample=new LocalHeartEffects.Snapshot(100,map);map.clear();
        assertEquals(1,sample.lookup(100,73,u));assertEquals(1,sample.lookup(100+LocalHeartEffects.TTL-1,73,u));
        assertEquals(-1,sample.lookup(100,74,u));assertEquals(-1,sample.lookup(100,73,other));
        assertEquals(-1,sample.lookup(99,73,u));assertEquals(-1,sample.lookup(100+LocalHeartEffects.TTL,73,u));
    }
}
