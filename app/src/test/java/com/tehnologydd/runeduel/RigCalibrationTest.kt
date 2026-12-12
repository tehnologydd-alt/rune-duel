package com.tehnologydd.runeduel
import org.junit.Assert.*
import org.junit.Test
class RigCalibrationTest {
    @Test fun weaponOffsetFollowsParentRotation(){
        val p=RigPart("hammer",100f,100f,40f,80f)
        val calibration=RigCalibration(mapOf("guardian/hammer" to RigAdjustment(dx=10f)))
        val result=calibration.adjust("guardian/hammer",p,parentAngle=90f)
        assertEquals(100f,result.x,.001f)
        assertEquals(110f,result.y,.001f)
    }
    @Test fun neutralProfilePreservesDefaultPose(){
        val p=RigPart("staff_ice",30f,80f,30f,120f,angle=12f,mirror=true)
        assertEquals(p,RigCalibration().adjust("mage/staff_ice",p))
    }
    @Test fun adjustmentUsesReferenceUnitsAndLimits(){
        val a=RigAdjustment(dx=300f,scale=0f,angle=300f,pivotX=3f).bounded()
        assertEquals(150f,a.dx,.001f)
        assertEquals(.35f,a.scale,.001f)
        assertEquals(180f,a.angle,.001f)
        val p=RigPart("staff_ice",100f,80f,30f,120f)
        val result=RigCalibration(mapOf("mage/staff_ice" to a)).adjust("mage/staff_ice",p,unit=2f)
        assertEquals(400f,result.x,.001f)
        assertEquals(1f,result.px,.001f)
    }
}
