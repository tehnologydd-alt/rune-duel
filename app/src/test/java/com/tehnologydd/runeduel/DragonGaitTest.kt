package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class DragonGaitTest {
    private val legs=listOf("FL","FR","HL","HR")
    @Test fun atLeastThreePawsStayOnGround(){
        for(i in 0..600){
            val t=i*.017f
            assertTrue(legs.count{DragonGait.paw(t,it).y>.1201f}<=1)
        }
    }
    @Test fun stanceFootIsPlantedWhileBodyTravels(){
        val a=DragonGait.sample(.15f,0f,0f,0f,false)
        val b=DragonGait.sample(.65f,0f,0f,0f,false)
        assertTrue((a.travel-b.travel).length()>.05f)
        assertTrue((a.world(a.bones.getValue("FLPaw").at)-b.world(b.bones.getValue("FLPaw").at)).length()<.0001f)
    }
    @Test fun legLengthsRemainConstantDuringMovement(){
        for(i in 0..400){
            val p=DragonGait.sample(i*.04f,.4f,.3f,.2f,false)
            for(id in legs){
                val hip=p.bones.getValue(id+"Upper").at
                val knee=p.bones.getValue(id+"Lower").at
                val foot=p.bones.getValue(id+"Paw").at
                assertEquals(DragonGait.UPPER,(hip-knee).length(),.001f)
                assertEquals(DragonGait.LOWER,(knee-foot).length(),.001f)
            }
        }
    }
    @Test fun wingNeckAndTailAttachmentsStayConnected(){
        for(t in listOf(0f,.7f,2.3f,5.8f)){
            val p=DragonGait.sample(t,.6f,.2f,.3f,false)
            assertEquals(DragonGait.jointNames.toSet(),p.bones.keys)
            for(side in listOf("L","R")){
                assertEquals(p.bones.getValue(side+"Wing").local(V3(0f,-1.04f,0f)),p.bones.getValue(side+"WingTip").at)
            }
            for(i in 1..3)assertEquals(p.bones.getValue("Tail$i").local(V3(0f,-.52f,0f)),p.bones.getValue("Tail${i+1}").at)
            assertEquals(.48f,(p.bones.getValue("NeckTop").at-p.bones.getValue("NeckBase").at).length(),.0001f)
            assertEquals(.46f,(p.bones.getValue("Head").at-p.bones.getValue("NeckTop").at).length(),.0001f)
        }
    }
    @Test fun fireOriginFollowsMouthAndAttackOpensJaw(){
        val idle=DragonGait.sample(.7f,0f,0f,0f,false)
        val attack=DragonGait.sample(.7f,1f,0f,0f,false)
        assertEquals(attack.bones.getValue("Head").local(V3(0f,-.065f,.49f)),attack.cast)
        assertTrue((attack.cast-idle.cast).length()>.1f)
        assertTrue((attack.bones.getValue("Jaw").down-idle.bones.getValue("Jaw").down).length()>.2f)
    }
    @Test fun defeatedDragonStopsMoving(){
        assertEquals(DragonGait.sample(1f,1f,0f,0f,true),DragonGait.sample(6f,0f,1f,1f,true))
    }
    @Test fun tailRaisesAndStrikesWithoutConstantSideSway(){
        val heights=(0..450).map{ i->
            val pose=DragonGait.sample(i*.02f,0f,0f,0f,false)
            val tip=pose.bones.getValue("Tail4").local(V3(0f,-.52f,0f))
            assertTrue("Tail above floor",tip.y>=.08f)
            tip.y
        }
        assertTrue(heights.max()>.70f)
        assertTrue(heights.min()<.10f)
    }
    @Test fun wingsFoldAndRaiseWithContinuousHinge(){
        val closed=DragonGait.sample(10f,0f,0f,0f,false)
        val raised=DragonGait.sample(10f,0f,1f,0f,false)
        for((id,side) in listOf("L" to -1f,"R" to 1f)){
            val a=closed.bones.getValue(id+"WingTip")
            val z=raised.bones.getValue(id+"WingTip")
            val restTip=a.local(V3(0f,-DragonGait.WING_TIP_LENGTH,0f))
            val openTip=z.local(V3(0f,-DragonGait.WING_TIP_LENGTH,0f))
            assertTrue(openTip.x*side-restTip.x*side>1f)
            assertTrue(openTip.y-restTip.y>.6f)
            for(i in 0..100){
                val pose=DragonGait.sample(10f,0f,i/100f,0f,false)
                val inner=pose.bones.getValue(id+"Wing")
                val outer=pose.bones.getValue(id+"WingTip")
                val chord=-side*DragonGait.WING_HINGE_CHORD
                val edgeA=inner.local(V3(chord,-1.04f,0f))
                val edgeB=outer.local(V3(chord,0f,0f))
                assertTrue("Wing seam at $id $i",(edgeA-edgeB).length()<.0001f)
                assertTrue(inner.matrix().all{it.isFinite()}&&outer.matrix().all{it.isFinite()})
            }
        }
    }
    @Test fun finiteApproachEndsInPlantedIdle(){
        val first=DragonGait.sample(0f,0f,0f,0f,false)
        val last=DragonGait.sample(10f,0f,0f,0f,false)
        val later=DragonGait.sample(14f,0f,0f,0f,false)
        assertTrue(last.travel.z-first.travel.z>.80f)
        assertEquals(last.travel,later.travel)
        for(id in legs){
            assertEquals(last.bones.getValue(id+"Paw").at,later.bones.getValue(id+"Paw").at)
            assertEquals(.12f,later.bones.getValue(id+"Paw").at.y,.0001f)
        }
    }
}
