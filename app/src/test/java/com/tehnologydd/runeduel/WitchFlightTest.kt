package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class WitchFlightTest {
    @Test fun witchMovesInThreeDimensionsAtRest(){
        val a=WitchFlight.sample(0f,0f,0f,0f,false)
        val b=WitchFlight.sample(1.7f,0f,0f,0f,false)
        assertTrue(kotlin.math.abs(b.travel.x-a.travel.x)>.3f)
        assertTrue(kotlin.math.abs(b.travel.y-a.travel.y)>.03f)
        assertTrue(kotlin.math.abs(b.travel.z-a.travel.z)>.03f)
        assertTrue(kotlin.math.abs(b.yaw-a.yaw)>1f)
        assertEquals(WitchFlight.jointNames.toSet(),a.bones.keys)
    }
    @Test fun armsKeepTheirLengthsThroughoutAllActions(){
        for(a in listOf(0f,.5f,1f))for(g in listOf(0f,1f))for(t in listOf(0f,1f,2f)){
            val p=WitchFlight.sample(t,a,g,.5f,false)
            for(side in listOf("L","R")){
                val upper=p.bones.getValue(side+"UpperArm")
                val lower=p.bones.getValue(side+"Forearm")
                val hand=p.bones.getValue(side+"Hand")
                assertEquals(.34f,(lower.at-upper.at).length(),.0001f)
                assertEquals(.32f,(hand.at-lower.at).length(),.0001f)
            }
        }
    }
    @Test fun staffAndShieldFollowTheirHands(){
        val p=WitchFlight.sample(.7f,.8f,.6f,0f,false)
        assertEquals(p.bones.getValue("LHand").local(V3(0f,.76f,.055f)),p.cast)
        assertEquals(p.bones.getValue("RHand").local(V3(0f,-.08f,.10f)),p.ward)
        val idle=WitchFlight.sample(.7f,0f,0f,0f,false)
        assertTrue((p.cast-idle.cast).length()>.1f)
        assertTrue((p.ward-idle.ward).length()>.1f)
    }
    @Test fun lowerRobeFollowsUpperRobe(){
        for(t in listOf(0f,.4f,1.4f,3f)){
            val p=WitchFlight.sample(t,0f,0f,0f,false)
            val upper=p.bones.getValue("SkirtUpper")
            assertEquals(upper.local(V3(0f,-.56f,0f)),p.bones.getValue("SkirtLower").at)
        }
    }
    @Test fun defeatedWitchStopsHovering(){
        assertEquals(WitchFlight.sample(1f,0f,0f,0f,true),WitchFlight.sample(9f,0f,0f,0f,true))
    }
}
