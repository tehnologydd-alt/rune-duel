package com.tehnologydd.runeduel

import kotlin.math.*

/** Flight has no walking cycle. The entire rig travels in world space while
 * limbs and clothing follow connected anchors in the torso coordinate frame. */
internal object WitchFlight {
    const val HEIGHT=2.55f
    val jointNames=listOf("Torso","Head","LUpperArm","LForearm","LHand","RUpperArm","RForearm","RHand","SkirtUpper","SkirtLower","Cape")
    fun sample(time:Float,attack:Float,guard:Float,hit:Float,dead:Boolean):GuardianPose3{
        val t=if(dead)0f else time
        val a=attack.coerceIn(0f,1f);val g=guard.coerceIn(0f,1f);val r=hit.coerceIn(0f,1f)
        val travel=V3(.73f*sin(t*.69f)+.12f*sin(t*1.63f),
            if(dead)-.28f else .13f+.10f*sin(t*1.55f),.32f*sin(t*.57f+.5f)-r*.16f)
        val yaw=19f*sin(t*.69f+1.1f)
        val torso=Bone3(V3(0f,1.20f,0f),V3(.055f*cos(t*.69f),-1f,.10f*r-.055f*a),-yaw*.12f)
        val bones=linkedMapOf("Torso" to torso)
        bones["Head"]=Bone3(torso.local(V3(0f,.70f,0f)),V3(.025f*sin(t*1.25f),-1f,.09f*r),-yaw*.40f)
        val skirt=Bone3(torso.local(V3(0f,.02f,0f)),V3(.085f*sin(t*1.15f-.7f),-1f,.05f*cos(t*.8f)),5f*sin(t*.8f))
        bones["SkirtUpper"]=skirt
        bones["SkirtLower"]=Bone3(skirt.local(V3(0f,-.56f,0f)),V3(.12f*sin(t*1.15f-1.2f),-1f,.085f*cos(t*.8f-.5f)),7f*sin(t*.8f-.4f))
        bones["Cape"]=Bone3(torso.local(V3(0f,.48f,-.15f)),V3(.085f*sin(t*1.4f),-1f,-.20f-.07f*cos(t*1.5f)),-yaw*.22f)
        var cast=V3(0f,0f,0f);var ward=cast
        for(side in listOf(-1f,1f)){
            val id=if(side<0f)"L" else "R"
            val shoulder=torso.local(V3(side*.29f,.49f,0f))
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
            if(side<0f)cast=hand.local(V3(0f,.76f,.10f)) else ward=hand.local(V3(0f,-.08f,.10f))
        }
        return GuardianPose3(travel,yaw,bones,cast,torso.local(V3(0f,.32f,.15f)),ward)
    }
}
