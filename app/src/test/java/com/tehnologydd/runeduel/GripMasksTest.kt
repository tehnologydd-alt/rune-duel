package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class GripMasksTest {
    @Test fun allWeaponHandsHaveIndependentFingerMasks(){
        for((actor,id) in listOf("mage" to "grip_hand_basic","mage" to "grip_hand_gold","guardian" to "arm_01","witch" to "arm_01")){
            val polygon=GripMasks.forPart(actor,id)!!
            assertTrue(polygon.size>=3)
            assertTrue(polygon.all{it.first in 0f..1f && it.second in 0f..1f})
        }
        assertNull(GripMasks.forPart("witch","staff_ice"))
    }
    @Test fun independentFingerOffsetRotatesWithWrist(){
        val part=RigPart("arm_01_fingers",30f,40f,60f,120f)
        val result=RigCalibration(mapOf("witch/arm_01_fingers" to RigAdjustment(dx=5f))).adjust("witch/arm_01_fingers",part,parentAngle=90f)
        assertEquals(30f,result.x,.001f)
        assertEquals(45f,result.y,.001f)
    }
}
