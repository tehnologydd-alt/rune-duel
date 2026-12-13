package com.tehnologydd.runeduel

import kotlin.math.*

/** Flight has no walking cycle. The entire rig travels in world space while
 * limbs and clothing follow connected anchors in the torso coordinate frame. */
internal object WitchFlight {
    const val HEIGHT=2.55f
    val HEAD_SOCKET=V3(0f,.65f,0f)
    private fun path(t:Float)=V3(.73f*sin(t*.69f)+.12f*sin(t*1.63f),.13f+.10f*sin(t*1.55f),.32f*sin(t*.57f+.5f))
    val jointNames=listOf("Torso","Head","LUpperArm","LForearm","LHand","RUpperArm","RForearm","RHand","SkirtUpper","SkirtLower","Cape")
    fun sample(time:Float,attack:Float,guard:Float,hit:Float,dead:Boolean):GuardianPose3{
        val t=if(dead)0f else time
        val a=attack.coerceIn(0f,1f);val g=guard.coerceIn(0f,1f);val r=hit.coerceIn(0f,1f)
        val base=path(t)
        val travel=if(dead)V3(base.x,-.28f,base.z) else base+V3(0f,.035f*a,-r*.16f)
        val velocity=if(dead)V3(0f,0f,0f) else SpatialMotion.velocity(t,::path)
        val yaw=(velocity.x*28f+velocity.z*16f).coerceIn(-28f,28f)
        val v=velocity.yaw(-yaw)
        val torso=Bone3(V3(0f,1.20f,0f),V3(-v.x*.19f,-1f,-v.z*.12f+.14f*r-.055f*a),-yaw*.12f)
        val bones=linkedMapOf("Torso" to torso)
        bones["Head"]=Bone3(torso.local(HEAD_SOCKET),V3(torso.down.x*.7f+.015f*sin(t*1.25f),-1f,torso.down.z*.7f+.03f*r),torso.heading-yaw*.30f)
        val skirt=Bone3(torso.local(V3(0f,.02f,0f)),V3(-SpatialMotion.velocity(t-.18f,::path).yaw(-yaw).x*.22f,-1f,-v.z*.16f+.025f*cos(t*.8f)),5f*sin(t*.8f))
        bones["SkirtUpper"]=skirt
        bones["SkirtLower"]=Bone3(skirt.local(V3(0f,-.56f,0f)),V3(-SpatialMotion.velocity(t-.32f,::path).yaw(-yaw).x*.32f,-1f,-v.z*.22f+.035f*cos(t*.8f-.5f)),7f*sin(t*.8f-.4f))
        bones["Cape"]=Bone3(torso.local(V3(0f,.48f,-.15f)),V3(-v.x*.20f,-1f,-.20f-v.z*.23f-.035f*cos(t*1.5f)),-yaw*.22f)
        var cast=V3(0f,0f,0f);var ward=cast
        for(side in listOf(-1f,1f)){
            val id=if(side<0f)"L" else "R"
            val shoulder=torso.local(V3(side*.26f,.49f,0f))
            val gesture=.08f*sin(t*1.65f+side)
            val upper=V3(side*(.40f+g*.15f),-.88f+a*.27f,gesture+if(side<0f)a*.60f else g*.64f).unit()
            val elbow=shoulder+upper*.34f
            val lower=V3(side*(.24f+if(side<0f)a*.25f else g*.22f),-.65f+if(side<0f)a*.80f else g*.82f,.45f+gesture+if(side<0f)a*.70f else g*.70f).unit()
            val wrist=elbow+lower*.32f
            bones[id+"UpperArm"]=Bone3(shoulder,upper)
            bones[id+"Forearm"]=Bone3(elbow,lower)
            // Staff stays vertical at rest and tilts toward the target when cast.
            val hand=Bone3(wrist,if(side<0f)V3(-.16f*a,-1f,-.65f*a+.06f*sin(t*1.8f)) else lower,side*8f)
            bones[id+"Hand"]=hand
            if(side<0f)cast=hand.local(V3(0f,.76f,.055f)) else ward=hand.local(V3(0f,-.08f,.10f))
        }
        return GuardianPose3(travel,yaw,bones,cast,torso.local(V3(0f,.32f,.15f)),ward)
    }
}
