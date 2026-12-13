package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class GuardianGaitTest {
    @Test fun plantedFootDoesNotSlideAsBodyMoves(){
        val first=GuardianGait.sample(.1f,0f,0f,0f,false)
        val second=GuardianGait.sample(.5f,0f,0f,0f,false)
        val left1=first.world(first.bones.getValue("LFoot").at)
        val left2=second.world(second.bones.getValue("LFoot").at)
        assertTrue((left2-left1).length()<.0001f)
        assertTrue((second.travel-first.travel).length()>.01f)
    }
    @Test fun swingLiftsThenReturnsToGround(){
        val stance=GuardianGait.ankle(.2f,-1f)
        val swing=GuardianGait.ankle(1.08f,-1f)
        val landing=GuardianGait.ankle(1.34f,-1f)
        assertEquals(.12f,stance.y,.001f)
        assertTrue(swing.y>.20f)
        assertEquals(.12f,landing.y,.001f)
        assertTrue((landing-stance).length()>.04f)
    }
    @Test fun spatialLegIkKeepsSegmentLengths(){
        val hip=V3(.1f,1.0f,0f)
        val ankle=V3(.2f,.12f,.16f)
        val knee=GuardianGait.knee(hip,ankle)
        assertEquals(.49f,(knee-hip).length(),.0001f)
        assertEquals(.49f,(ankle-knee).length(),.0001f)
    }
    @Test fun rotationMatrixMapsLocalDownToBoneDirection(){
        val dir=V3(.15f,-.5f,.3f).unit()
        val bone=Bone3(V3(1f,2f,3f),dir)
        val actual=bone.local(V3(0f,-1f,0f))-bone.at
        assertTrue((actual-dir).length()<.0001f)
    }
    @Test fun attackMovesWeaponWithoutMovingStanceAnchor(){
        val neutral=GuardianGait.sample(.4f,0f,0f,0f,false)
        val attack=GuardianGait.sample(.4f,1f,0f,0f,false)
        assertTrue((neutral.cast-attack.cast).length()>.10f)
        assertEquals(neutral.bones.getValue("LFoot"),attack.bones.getValue("LFoot"))
    }
    @Test fun hammerHandHasForwardAndOutwardClearanceInIdle(){
        for(i in 0..200){
            val p=GuardianGait.sample(i*.08f,0f,0f,0f,false)
            val wrist=p.bones.getValue("LHand")
            val shoulder=p.bones.getValue("LUpperArm")
            assertTrue(wrist.at.x<shoulder.at.x-.14f)
            assertTrue(wrist.at.z>shoulder.at.z+.035f)
            assertEquals(.39f,(p.bones.getValue("LForearm").at-shoulder.at).length(),.0001f)
            assertEquals(.33f,(wrist.at-p.bones.getValue("LForearm").at).length(),.0001f)
            assertEquals(WeaponGrip3.hammer(wrist),p.cast)
        }
    }
}
