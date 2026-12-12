package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class DragonMeshTest {
    @Test fun groundContactRemainsFixed(){
        val pose=RigPose(1f,1f,.5f,.8f,.4f,0f)
        for(i in 0..24){
            val u=i/24f
            val p=DragonMesh.deform(u,1f,pose)
            assertEquals(u,p.x,.0001f)
            assertEquals(1f,p.y,.0001f)
        }
    }
    @Test fun neutralMeshIsUndistorted(){
        val pose=RigPose(0f,0f,0f,0f,0f,0f)
        val p=DragonMesh.deform(.25f,.35f,pose)
        assertEquals(.25f,p.x,.0001f)
        assertEquals(.35f,p.y,.0001f)
    }
    @Test fun wingsFlexSymmetrically(){
        val pose=RigPose(.7f,0f,.8f,0f,0f,0f)
        val left=DragonMesh.deform(.1f,.2f,pose)
        val right=DragonMesh.deform(.9f,.2f,pose)
        assertEquals(1f,left.x+right.x,.0001f)
        assertEquals(left.y,right.y,.0001f)
        assertNotEquals(.2f,left.y)
    }
}
