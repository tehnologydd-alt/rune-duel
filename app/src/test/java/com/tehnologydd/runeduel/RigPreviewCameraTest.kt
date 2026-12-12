package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class RigPreviewCameraTest {
    private val center=Offset(180f,300f)
    @Test fun projectionDoesNotModifyRigPosition(){
        val camera=RigPreviewCamera(3f,Offset(15f,-50f))
        val original=Offset(80f,220f)
        assertEquals(original,camera.unproject(camera.project(original,center),center))
    }
    @Test fun pinchPreservesPointUnderFingers(){
        val camera=RigPreviewCamera(2f,Offset(20f,40f))
        val anchor=Offset(140f,190f)
        val point=camera.unproject(anchor,center)
        val next=camera.transform(1.5f,Offset(12f,6f),anchor,center)
        val projected=next.project(point,center)
        assertEquals(anchor.x+12f,projected.x,.001f)
        assertEquals(anchor.y+6f,projected.y,.001f)
    }
    @Test fun fitCentersBoundsAndRespectsViewport(){
        val bounds=Rect(100f,400f,240f,650f)
        val cam=RigPreviewCamera.fit(bounds,360f,600f)
        assertEquals(center.x,cam.project(bounds.center,center).x,.001f)
        assertEquals(center.y,cam.project(bounds.center,center).y,.001f)
        assertTrue(bounds.width*cam.zoom<=360f)
        assertTrue(bounds.height*cam.zoom<=600f)
    }
    @Test fun lockedDetailsCannotBeEditedOrReset(){
        val key="mage/staff_ice_tip"
        val original=mapOf(key to RigAdjustment(dx=7f,locked=true),"mage/staff_ice_tail" to RigAdjustment(dx=4f))
        assertEquals(original,RigEditLocks.change(original,key,RigAdjustment(dx=30f)))
        assertEquals(setOf(key),RigEditLocks.resetUnlocked(original).keys)
        val unlocked=RigEditLocks.toggle(original,key)
        assertFalse(unlocked.getValue(key).locked)
        assertEquals(30f,RigEditLocks.change(unlocked,key,RigAdjustment(dx=30f)).getValue(key).dx,.001f)
    }
    @Test fun weaponTipDragsIndependentlyEvenInPoseMode(){
        val key="mage/staff_ice_tip"
        val hand="mage/grip_hand_basic"
        val handles=mapOf(key to RigHandle(key,Offset(30f,40f),1f,0f),hand to RigHandle(hand,Offset.Zero,1f,0f))
        val result=RigPoseEditing.drag(emptyMap(),key,handles,Offset(4f,9f),1f)
        assertEquals(setOf(key),result.keys)
        assertEquals(4f,result.getValue(key).dx,.001f)
        assertEquals(9f,result.getValue(key).dy,.001f)
        val locked=RigEditLocks.toggle(result,key)
        assertEquals(locked,RigPoseEditing.drag(locked,key,handles,Offset(8f,8f),1f))
    }
    @Test fun ikDoesNotChangeLockedParent(){
        val keys=listOf("guardian/arm_01","guardian/arm_01_lower","guardian/arm_01_hand")
        val points=listOf(Offset.Zero,Offset(30f,40f),Offset(80f,40f))
        val handles=keys.zip(points).associate{(key,p)->key to RigHandle(key,p,1f,0f)}
        val profile=mapOf(keys[0] to RigAdjustment(locked=true))
        assertEquals(profile,RigPoseEditing.drag(profile,keys.last(),handles,Offset(-12f,20f),1f))
    }
}
