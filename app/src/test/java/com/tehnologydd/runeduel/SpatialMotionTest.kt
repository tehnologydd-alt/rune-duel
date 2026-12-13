package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class SpatialMotionTest {
    @Test fun headsStayAttachedToBodyAcrossAllActions(){
        for(i in 0..240){
            val t=i*.075f
            for(a in listOf(0f,.5f,1f))for(g in listOf(0f,1f)){
                val guardian=GuardianGait.sample(t,a,g,.6f,false,1f-a)
                val witch=WitchFlight.sample(t,a,g,.6f,false)
                for((pose,socket) in listOf(guardian to GuardianGait.HEAD_SOCKET,witch to WitchFlight.HEAD_SOCKET)){
                    val parent=pose.bones.getValue("Torso")
                    val head=pose.bones.getValue("Head")
                    assertTrue((parent.local(socket)-head.at).length()<.0001f)
                    assertTrue((pose.world(parent.local(socket))-pose.world(head.at)).length()<.0001f)
                    assertTrue(head.down.unit().dot(parent.down.unit())>.97f)
                }
            }
        }
    }
    @Test fun guardianLegsRemainWithinReachDuringCombat(){
        for(i in 0..400){
            val p=GuardianGait.sample(i*.05f,.8f,.7f,.3f,false,.5f)
            for(id in listOf("L","R")){
                val hip=p.bones.getValue(id+"Thigh").at
                val knee=p.bones.getValue(id+"Shin").at
                val ankle=p.bones.getValue(id+"Foot").at
                assertEquals(.49f,(hip-knee).length(),.001f)
                assertEquals(.49f,(knee-ankle).length(),.001f)
            }
        }
    }
    @Test fun swingStartsAndEndsWithZeroVelocity(){
        val start=V3(0f,.12f,0f);val end=V3(.4f,.12f,.2f)
        assertEquals(start,SpatialMotion.swing(start,end,0f,.13f))
        assertTrue((end-SpatialMotion.swing(start,end,1f,.13f)).length()<.00001f)
        assertTrue((SpatialMotion.swing(start,end,.001f,.13f)-start).length()<.00001f)
        assertTrue((SpatialMotion.swing(start,end,.999f,.13f)-end).length()<.00001f)
    }
    @Test fun combatEnvelopesHoldDefenseAndDelayRecoilUntilContact(){
        val contact=.59f
        val before=SpatialMotion.action(.20f,true,true,true,contact)
        assertEquals(1f,before.windup,.001f)
        assertEquals(0f,before.hit,.001f)
        val impact=SpatialMotion.action(contact,true,true,true,contact)
        assertEquals(1f,impact.guard,.001f)
        assertEquals(0f,impact.hit,.001f)
        assertTrue(SpatialMotion.action(.72f,true,true,true,contact).hit>.8f)
        assertEquals(SpatialMotion.Action(0f,0f,0f,0f),SpatialMotion.action(1f,true,true,true,contact))
    }
    @Test fun verticalAndHorizontalBonesHaveFiniteOrthonormalFrames(){
        for(direction in listOf(V3(0f,-1f,0f),V3(0f,0f,1f),V3(0f,0f,-1f),V3(.3f,.4f,.5f))){
            val m=Bone3(V3(0f,0f,0f),direction).matrix()
            assertTrue(m.all{it.isFinite()})
            val x=V3(m[0],m[1],m[2]);val y=V3(m[4],m[5],m[6]);val z=V3(m[8],m[9],m[10])
            assertEquals(1f,x.length(),.001f);assertEquals(1f,y.length(),.001f);assertEquals(1f,z.length(),.001f)
            assertEquals(0f,x.dot(y),.001f)
            assertEquals(0f,y.dot(z),.001f)
        }
    }
    @Test fun renderedHeadLocalMatrixCannotTranslateAwayFromNeck(){
        val axes=listOf(V3(1f,0f,0f),V3(0f,1f,0f),V3(0f,0f,1f),V3(0f,0f,0f))
        for(i in 0..160){
            val t=i*.13f
            val states=listOf(
                GuardianGait.sample(t,.8f,.5f,.9f,false,.6f) to GuardianGait.HEAD_SOCKET,
                WitchFlight.sample(t,.7f,.9f,.8f,false) to WitchFlight.HEAD_SOCKET)
            for((pose,socket) in states){
                val parent=pose.bones.getValue("Torso")
                val head=pose.bones.getValue("Head")
                val m=head.attachedMatrix(parent,socket)
                assertEquals(socket.x,m[12],0f)
                assertEquals(socket.y,m[13],0f)
                assertEquals(socket.z,m[14],0f)
                for(v in axes){
                    val local=V3(m[0]*v.x+m[4]*v.y+m[8]*v.z+m[12],
                        m[1]*v.x+m[5]*v.y+m[9]*v.z+m[13],
                        m[2]*v.x+m[6]*v.y+m[10]*v.z+m[14])
                    assertTrue((parent.local(local)-head.local(v)).length()<.0001f)
                }
            }
        }
    }
}
