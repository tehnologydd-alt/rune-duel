package com.tehnologydd.runeduel
import org.junit.Assert.*
import org.junit.Test
class RigMotionTest {
    @Test fun attackPreparesBeforeRelease(){
        val prep=RigMotion.pose(0f,.15f,true,false,false)
        val release=RigMotion.pose(0f,.55f,true,false,false)
        assertTrue(prep.anticipation>.5f);assertEquals(0f,prep.release,.001f)
        assertTrue(release.release>.5f);assertEquals(0f,release.anticipation,.001f)
    }
    @Test fun reactionStartsAfterImpact(){
        assertEquals(0f,RigMotion.pose(0f,.3f,false,true,false).recoil,.001f)
        assertTrue(RigMotion.pose(0f,.78f,false,true,false).recoil>.9f)
    }
    @Test fun idleAndDead(){
        assertTrue(RigMotion.pose(.5f,0f,false,false,false).breathe>.5f)
        val dead=RigMotion.pose(2f,0f,false,false,true)
        assertEquals(0f,dead.breathe,.001f);assertEquals(1f,dead.fall,.001f)
    }
    @Test fun phaseEndsAtRest(){
        val p=RigMotion.pose(0f,1f,true,true,false)
        assertEquals(0f,p.anticipation,.001f);assertEquals(0f,p.release,.001f);assertEquals(0f,p.recoil,.001f)
    }
}
