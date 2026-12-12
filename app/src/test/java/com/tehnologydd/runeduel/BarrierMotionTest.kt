package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class BarrierMotionTest {
    @Test fun barrierAppearsAndDisappearsWithAction(){
        assertEquals(0f,barrierEnvelope(0f),.001f)
        assertEquals(1f,barrierEnvelope(.35f),.001f)
        assertEquals(1f,barrierEnvelope(.59f),.001f)
        assertEquals(0f,barrierEnvelope(1f),.001f)
    }
    @Test fun barrierOpacityIsBounded(){
        for(i in -10..110)assertTrue(barrierEnvelope(i/100f) in 0f..1f)
    }
    @Test fun idleNeverRaisesShieldArm(){
        val p=RigMotion.pose(2f,.5f,false,false,false)
        assertEquals(0f,p.guard,.001f)
        assertEquals(0f,p.release,.001f)
    }
}
