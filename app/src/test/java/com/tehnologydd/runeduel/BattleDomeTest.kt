package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class BattleDomeTest {
    @Test fun domeHasGroundRimAndRaisedApex(){
        val d=DomeGeometry(Offset(180f,300f),100f,150f,25f)
        val pi=PI.toFloat()
        val apex=d.surface(pi/2,0f)
        assertEquals(180f,apex.x,.001f)
        assertEquals(150f,apex.y,.001f)
        assertEquals(325f,d.surface(0f,pi/2).y,.001f)
        assertEquals(275f,d.surface(0f,pi*1.5f).y,.001f)
        assertEquals(280f,d.surface(0f,0f).x,.001f)
    }
    @Test fun enemyIsFurtherAwayAndDomeCoversHeight(){
        val w=360f;val h=600f
        val feet=ArenaPerspective.feet(w,h)
        val height=ArenaPerspective.rigHeight(w,h)
        assertTrue(feet.y<h*.65f)
        assertTrue(height<minOf(h*.47f,w*.79f))
        for(dragon in listOf(false,true)){
            val d=enemyDome(feet,height,w,h,dragon)
            assertTrue(d.height>height)
            assertTrue(d.apex.y<feet.y-height)
        }
    }
    @Test fun onlyHumanoidsShrink(){
        val w=360f;val h=600f
        val previous=minOf(h*.40f,w*.67f)
        assertEquals(previous,ArenaPerspective.rigHeight(w,h,true),.001f)
        assertEquals(previous*.82f,ArenaPerspective.rigHeight(w,h,false),.001f)
        assertEquals(w*.74f,ArenaPerspective.dragonBounds(w,h).width,.001f)
        assertEquals(h*.37f,ArenaPerspective.dragonBounds(w,h).height,.001f)
        assertEquals(minOf(h*.315f,w*.535f),ArenaPerspective.spriteHeight(w,h,1f,true),.001f)
    }
    @Test fun transientBarrierDoesNotRemainVisible(){
        assertEquals(0f,barrierEnvelope(0f),.0001f)
        assertEquals(1f,barrierEnvelope(.59f),.0001f)
        assertEquals(0f,barrierEnvelope(1f),.0001f)
    }
}
