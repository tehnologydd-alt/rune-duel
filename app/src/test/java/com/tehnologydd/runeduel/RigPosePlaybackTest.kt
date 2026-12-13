package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class RigPosePlaybackTest {
    private val arm="witch/arm_02_lower"
    private val book=RigPoseBook(mapOf(
        arm to RigAdjustment(dx=2f,dy=-3f),
        "witch/pose/idle_0/arm_02_lower" to RigAdjustment(angle=-39.982421875f),
        "witch/pose/attack_50/arm_02_lower" to RigAdjustment(angle=-103.43170166015625f),
        "witch/pose/guard_50/arm_02_lower" to RigAdjustment(angle=80.177490234375f),
        "witch/pose/hit_50/arm_02_lower" to RigAdjustment(angle=-39.982421875f)
    ))
    private fun angle(action:RigAction,p:Float)=book.resolve("witch",action,book.playbackPhase("witch",action,p)).getValue(arm).angle
    @Test fun userAttackIsHeldDuringReleaseAndContact(){
        assertEquals(-103.4317f,angle(RigAction.ATTACK,.28f),.001f)
        assertEquals(-103.4317f,angle(RigAction.ATTACK,.59f),.001f)
        assertEquals(-39.98242f,angle(RigAction.ATTACK,1f),.001f)
    }
    @Test fun userGuardIsHeldAcrossImpact(){
        assertEquals(80.17749f,angle(RigAction.GUARD,.40f),.001f)
        assertEquals(80.17749f,angle(RigAction.GUARD,.75f),.001f)
        assertEquals(-39.98242f,angle(RigAction.GUARD,1f),.001f)
    }
    @Test fun customHitBeginsAtActualContact(){
        assertEquals(0f,book.playbackPhase("witch",RigAction.HIT,.3f),.001f)
        assertEquals(0f,book.playbackPhase("witch",RigAction.HIT,SpellVisuals.CONTACT),.001f)
        assertEquals(.5f,book.playbackPhase("witch",RigAction.HIT,.75f),.001f)
        assertEquals(1f,book.playbackPhase("witch",RigAction.HIT,1f),.001f)
    }
    @Test fun otherActorsKeepProceduralFallback(){
        assertFalse(book.hasAction("guardian",RigAction.ATTACK))
        assertEquals(.42f,book.playbackPhase("guardian",RigAction.ATTACK,.42f),.001f)
    }
    @Test fun multipleAuthoredKeysKeepTheirTimeline(){
        val multi=RigPoseBook(mapOf(
            "witch/pose/attack_25/arm_02_lower" to RigAdjustment(angle=20f),
            "witch/pose/attack_75/arm_02_lower" to RigAdjustment(angle=60f)
        ))
        assertEquals(.5f,multi.playbackPhase("witch",RigAction.ATTACK,.5f),.001f)
        assertEquals(40f,multi.resolve("witch",RigAction.ATTACK,.5f).getValue(arm).angle,.001f)
    }
}
