package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.EnemyKind
import org.junit.Assert.*
import org.junit.Test

class SpatialHierarchyTest {
    private fun apply(m:FloatArray,v:V3)=V3(
        m[0]*v.x+m[4]*v.y+m[8]*v.z+m[12],
        m[1]*v.x+m[5]*v.y+m[9]*v.z+m[13],
        m[2]*v.x+m[6]*v.y+m[10]*v.z+m[14])
    private fun sample(kind:EnemyKind,t:Float,a:Float,g:Float,r:Float)=when(kind){
        EnemyKind.GUARDIAN->GuardianGait.sample(t,a,g,r,false,.5f)
        EnemyKind.WITCH->WitchFlight.sample(t,a,g,r,false)
        EnemyKind.DRAGON->DragonGait.sample(t,a,g,r,false)
    }
    @Test fun everyJointReconstructsItsIntendedPositionAndOrientation(){
        val points=listOf(V3(0f,0f,0f),V3(.1f,.2f,.3f),V3(1f,0f,0f),V3(0f,1f,0f),V3(0f,0f,1f))
        for(kind in EnemyKind.entries)for(i in 0..100){
            val t=i*.15f
            val pose=sample(kind,t,(i%11)/10f,(i%7)/6f,(i%5)/4f)
            val transforms=SpatialHierarchy.transforms(kind,pose)
            val parents=SpatialHierarchy.parents(kind)
            fun composed(name:String,point:V3):V3{
                val child=apply(transforms.getValue(name),point)
                return parents[name]?.let{composed(it,child)}?:child
            }
            assertEquals(pose.bones.keys,transforms.keys)
            for((name,bone) in pose.bones){
                for(point in points)assertTrue("$kind $name $i", (composed(name,point)-bone.local(point)).length()<.0002f)
                assertTrue(transforms.getValue(name).all{it.isFinite()})
            }
        }
    }
    @Test fun gripAndMagicAnchorsFollowHands(){
        for(i in 0..100){
            val t=i*.2f
            val guardian=GuardianGait.sample(t,.8f,.5f,.2f,false,.7f)
            val hand=guardian.bones.getValue("LHand")
            val fore=guardian.bones.getValue("LForearm")
            assertTrue((hand.at-fore.local(V3(0f,-.33f,0f))).length()<.0001f)
            assertTrue((guardian.cast-hand.local(V3(0f,.35f,.20f))).length()<.0001f)
            val witch=WitchFlight.sample(t,.7f,.9f,.2f,false)
            assertTrue((witch.cast-witch.bones.getValue("LHand").local(V3(0f,.76f,.055f))).length()<.0001f)
        }
    }
    @Test fun dragonJawAndNeckRemainConnected(){
        for(i in 0..100){
            val p=DragonGait.sample(i*.1f,.9f,.6f,.7f,false)
            val b=p.bones
            assertTrue((b.getValue("Jaw").at-b.getValue("Head").local(V3(0f,-.095f,.15f))).length()<.0001f)
            assertTrue((b.getValue("NeckTop").at-b.getValue("NeckBase").local(V3(0f,-.48f,0f))).length()<.0001f)
            assertTrue((b.getValue("Head").at-b.getValue("NeckTop").local(V3(0f,-.46f,0f))).length()<.0001f)
        }
    }
}
