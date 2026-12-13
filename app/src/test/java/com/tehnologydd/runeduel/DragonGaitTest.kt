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
    @Test fun tailSweepsBothSidesAndMovesContinuously(){
        var min=Float.POSITIVE_INFINITY
        var max=Float.NEGATIVE_INFINITY
        var previous:V3?=null
        for(i in 0..1000){
            val p=DragonGait.sample(i*.02f,.5f,.3f,.2f,false)
            val tip=p.world(p.bones.getValue("Tail4").local(V3(0f,-.52f,0f)))
            val body=p.world(p.bones.getValue("Body").at)
            val relative=tip-body
            min=kotlin.math.min(min,relative.x)
            max=kotlin.math.max(max,relative.x)
            previous?.let{assertTrue("Tail jump at $i",(relative-it).length()<.12f)}
            previous=relative
        }
        assertTrue("Left sweep: $min",min<-.9f)
        assertTrue("Right sweep: $max",max>.9f)
    }
}
