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
    @Test fun socketRotationPreservesDistanceFromJoint(){
        val pivot=androidx.compose.ui.geometry.Offset(10f,20f)
        val point=androidx.compose.ui.geometry.Offset(30f,20f)
        val rotated=rotatePoint(point,pivot,90f)
        assertEquals(10f,rotated.x,.001f)
        assertEquals(40f,rotated.y,.001f)
        val restored=rotatePoint(rotated,pivot,-90f)
        assertEquals(point.x,restored.x,.001f)
        assertEquals(point.y,restored.y,.001f)
    }
    @Test fun releaseAndRecoilTimingMatchesVisualImpact(){
        val charge=RigMotion.pose(0f,.15f,true,false,false)
        val flight=RigMotion.pose(0f,.40f,true,false,false)
        val hit=RigMotion.pose(0f,.68f,false,true,false)
        assertTrue(charge.anticipation>0f)
        assertTrue(flight.release>0f)
        assertTrue(hit.recoil>0f)
        assertEquals(0f,RigMotion.pose(0f,.40f,false,true,false).recoil,.001f)
    }
    @Test fun defenseDoesNotTriggerWeaponSwing(){
        val pose=RigMotion.pose(0f,.5f,false,false,false,true)
        assertEquals(1f,pose.guard,.001f)
        assertEquals(0f,pose.release,.001f)
        assertEquals(0f,RigMotion.pose(0f,1f,false,false,false,true).guard,.001f)
    }
}
