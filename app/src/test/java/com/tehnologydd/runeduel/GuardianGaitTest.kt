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
    @Test fun entireHammerShaftClearsTorsoAcrossWalkAttackGuardAndHit(){
        // Conservative envelope of chest, waist, belt and front decoration
        // in torso coordinates. Shaft radius is < .075 model units.
        val low=V3(-.46f,-.17f,-.32f)
        val high=V3(.46f,.72f,.40f)
        fun clearance(p:V3)=V3(
            maxOf(low.x-p.x,p.x-high.x,0f),
            maxOf(low.y-p.y,p.y-high.y,0f),
            maxOf(low.z-p.z,p.z-high.z,0f)).length()
        val levels=listOf(0f,.25f,.5f,.75f,1f)
        for(i in 0..100)for(a in levels)for(w in levels)for(g in listOf(0f,1f))for(r in listOf(0f,1f)){
            val p=GuardianGait.sample(i*.19f,a,g,r,false,w)
            val body=p.bones.getValue("Torso")
            val hand=p.bones.getValue("LHand")
            val m=body.matrix()
            for(k in 0..20){
                val d=WeaponGrip3.hammerShaft(hand,-.52f+1.10f*k/20f)-body.at
                val local=V3(d.dot(V3(m[0],m[1],m[2])),d.dot(V3(m[4],m[5],m[6])),d.dot(V3(m[8],m[9],m[10])))
                // Sample spacing .055: a .105 clearance covers radius and
                // half the sampling interval even between sample points.
                assertTrue("Shaft clearance: frame=$i attack=$a windup=$w guard=$g hit=$r segment=$k",clearance(local)>.105f)
            }
        }
    }
    @Test fun hammerHeadIsAboveHandleDuringIdleAndWalk(){
        for(i in 0..200)for(g in listOf(0f,1f))for(r in listOf(0f,1f)){
            val p=GuardianGait.sample(i*.08f,0f,g,r,false,0f)
            val hand=p.bones.getValue("LHand")
            val head=WeaponGrip3.hammerShaft(hand,.56f)
            val bottom=WeaponGrip3.hammerShaft(hand,-.52f)
            assertTrue("Hammer upside down at $i",head.y-bottom.y>.5f)
            assertTrue(head.y>hand.at.y)
        }
    }
}
