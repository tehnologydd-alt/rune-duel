package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class JointLayersTest {
    @Test fun visibleHumanoidLimbsHaveSeparateJoints(){
        for(id in listOf("arm_01","arm_03","leg_front_left","leg_front_right")){
            val spec=JointCatalog.spec("guardian",id)!!
            assertTrue(spec.elbowY<spec.wristY)
            assertEquals(listOf(id+"_lower",id+"_hand"),JointCatalog.segments("guardian",id))
        }
        for(id in listOf("arm_01","arm_02"))assertNotNull(JointCatalog.spec("witch",id))
        assertNull(JointCatalog.spec("witch","robe_01"))
        assertTrue(JointCatalog.spec("mage","grip_hand_basic")!!.reverse)
        assertTrue(JointCatalog.segments("mage","grip_hand_basic").isEmpty())
        assertTrue(JointCatalog.HERO_GRIP_TOP<JointCatalog.HERO_GRIP_BOTTOM)
    }
    @Test fun childInheritsParentRotationScaleAndMirror(){
        val root=RigPart("arm_01",10f,20f,60f,100f,.5f,.1f,23f,true)
        val child=attachedPart(root,"arm_01_lower",Offset(25f,60f),.4f,.5f,18f)
        assertEquals(41f,child.angle,.001f)
        assertEquals(60f,child.width,.001f)
        assertEquals(100f,child.height,.001f)
        assertEquals(Offset(25f,60f),child.pivot)
        assertTrue(child.mirror)
        val hand=attachedPart(child,"arm_01_hand",Offset(40f,80f),.6f,.8f,-7f)
        assertEquals(34f,hand.angle,.001f)
    }
    @Test fun weaponsHaveTwoEditableHalvesAndFixedGrip(){
        for(id in listOf("staff_ice","staff_fire","staff_amethyst","staff_nature","staff_skull","hammer")){
            assertEquals(listOf(id+"_tip",id+"_tail"),JointCatalog.segments("mage",id))
            assertTrue(JointCatalog.gripY(id)-JointCatalog.gripBand(id)>0f)
            assertTrue(JointCatalog.gripY(id)+JointCatalog.gripBand(id)<1f)
        }
    }
}
