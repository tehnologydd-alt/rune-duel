package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class RigPoseEditingTest {
    @Test fun ikRetainsLengthsEvenForUnreachableTarget(){
        val points=listOf(Offset.Zero,Offset(30f,40f),Offset(80f,40f))
        for(target in listOf(Offset(50f,55f),Offset(500f,500f),Offset.Zero)){
            val solved=TwoBoneIk.solve(points,target,TwoBoneIk.bendSide(points),BendLimits(0f,145f))
            assertEquals(points[0],solved[0])
            assertEquals(50f,(solved[1]-solved[0]).getDistance(),.01f)
            assertEquals(50f,(solved[2]-solved[1]).getDistance(),.01f)
        }
    }
    @Test fun draggingWristChangesAnglesNotMountOffsets(){
        val keys=listOf("guardian/arm_01","guardian/arm_01_lower","guardian/arm_01_hand")
        val points=listOf(Offset.Zero,Offset(30f,40f),Offset(80f,40f))
        val handles=keys.zip(points).associate{(key,p)->key to RigHandle(key,p,1f,0f)}
        val updated=RigPoseEditing.drag(emptyMap(),keys.last(),handles,Offset(-12f,20f),1f)
        assertEquals(setOf(keys[0],keys[1]),updated.keys)
        assertTrue(updated.values.all{it.dx==0f&&it.dy==0f&&it.scale==1f})
        assertTrue(updated.values.any{kotlin.math.abs(it.angle)>1f})
    }
    @Test fun torsoMotionCarriesShoulderAndScale(){
        val base=RigPart("torso",0f,0f,100f,100f)
        val actual=base.copy(x=10f,y=20f,width=200f,height=200f,angle=90f)
        val limb=RigPart("arm",10f,0f,20f,40f)
        val attached=inheritPart(base,actual,limb)
        assertEquals(10f,attached.x,.001f)
        assertEquals(40f,attached.y,.001f)
        assertEquals(40f,attached.width,.001f)
        assertEquals(90f,attached.angle,.001f)
    }
    @Test fun layerSelectionAndParentKeys(){
        val cal=RigCalibration(mapOf("witch/hood_front" to RigAdjustment(layer=1),"witch/hood_01" to RigAdjustment(layer=-1)))
        assertEquals(1,cal.layer("witch/hood_front"))
        assertEquals(-1,cal.layer("witch/hood_01"))
        val keys=setOf("witch/hood_01","witch/hood_front","witch/head_idle","witch/torso_02")
        assertEquals("witch/hood_01",RigPoseEditing.parent("witch/hood_front",keys))
        assertEquals("witch/head_idle",RigPoseEditing.parent("witch/hood_01",keys))
        assertEquals("witch/torso_02",RigPoseEditing.parent("witch/head_idle",keys))
    }
}
