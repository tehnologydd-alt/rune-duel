package com.tehnologydd.runeduel

import kotlin.math.*

/** Right-handed spatial coordinates: Y up, Z toward the player. */
internal data class V3(val x:Float,val y:Float,val z:Float){
    operator fun plus(v:V3)=V3(x+v.x,y+v.y,z+v.z)
    operator fun minus(v:V3)=V3(x-v.x,y-v.y,z-v.z)
    operator fun times(s:Float)=V3(x*s,y*s,z*s)
    fun dot(v:V3)=x*v.x+y*v.y+z*v.z
    fun cross(v:V3)=V3(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x)
    fun length()=sqrt(dot(this))
    fun unit()=this*(1f/length().coerceAtLeast(.00001f))
    fun yaw(degrees:Float):V3{
        val r=degrees*PI.toFloat()/180f
        return V3(x*cos(r)+z*sin(r),y,-x*sin(r)+z*cos(r))
    }
}
internal data class Bone3(val at:V3,val down:V3=V3(0f,-1f,0f),val heading:Float=0f){
    /** Column-major transform, local -Y follows the bone. */
    fun local(v:V3):V3{
        val m=matrix()
        return at+V3(m[0]*v.x+m[4]*v.y+m[8]*v.z,m[1]*v.x+m[5]*v.y+m[9]*v.z,m[2]*v.x+m[6]*v.y+m[10]*v.z)
    }
    fun matrix():FloatArray{
        val y=down.unit()*-1f
        val forward=V3(0f,0f,1f).yaw(heading)
        val x=y.cross(forward).unit()
        val z=x.cross(y).unit()
        return floatArrayOf(x.x,x.y,x.z,0f,y.x,y.y,y.z,0f,z.x,z.y,z.z,0f,at.x,at.y,at.z,1f)
    }
}
internal data class GuardianPose3(val travel:V3,val yaw:Float,val bones:Map<String,Bone3>,val cast:V3,val impact:V3,val ward:V3){
    fun world(local:V3)=travel+local.yaw(yaw)
}
internal object GuardianGait {
    const val HEIGHT=2.25f
    private const val STEP=1.34f
    private const val STANCE=.62f
    private const val THIGH=.49f
    private const val SHIN=.49f
    private fun path(t:Float)=V3(.54f*sin(t*.68f),0f,.30f*sin(t*.83f+.4f))
    private fun heading(t:Float)=25f*sin(t*.68f+1.1f)
    private fun smooth(x:Float):Float{val p=x.coerceIn(0f,1f);return p*p*(3f-2f*p)}
    private fun anchor(t:Float,side:Float):V3=path(t)+V3(side*.24f,.12f,.015f).yaw(heading(t))
    internal fun ankle(time:Float,side:Float):V3{
        val offset=if(side<0f)0f else STEP*.5f
        val cycle=floor((time+offset)/STEP)
        val start=cycle*STEP-offset
        val f=(time-start)/STEP
        val current=anchor(start+STEP*STANCE*.5f,side)
        if(f<=STANCE)return current
        val next=anchor(start+STEP*(1f+STANCE*.5f),side)
        val swing=(f-STANCE)/(1f-STANCE)
        return current+(next-current)*smooth(swing)+V3(0f,.12f*sin(swing*PI.toFloat()),0f)
    }
    private fun footHeading(time:Float,side:Float):Float{
        val offset=if(side<0f)0f else STEP*.5f
        val start=floor((time+offset)/STEP)*STEP-offset
        val f=(time-start)/STEP
        val first=heading(start+STEP*STANCE*.5f)
        if(f<=STANCE)return first
        val next=heading(start+STEP*(1f+STANCE*.5f))
        return first+(next-first)*smooth((f-STANCE)/(1f-STANCE))
    }
    /** Two-bone IK: solve in the actual hip/ankle plane, knee bends toward forward. */
    internal fun knee(hip:V3,ankle:V3):V3{
        val delta=ankle-hip
        val direction=delta.unit()
        val d=delta.length().coerceIn(.015f,THIGH+SHIN-.0001f)
        val along=(THIGH*THIGH-SHIN*SHIN+d*d)/(2f*d)
        val height=sqrt((THIGH*THIGH-along*along).coerceAtLeast(0f))
        val forward=V3(0f,0f,1f)
        val bend=(forward-direction*direction.dot(forward)).unit()
        return hip+direction*along+bend*height
    }
    fun sample(t:Float,attack:Float,guard:Float,hit:Float,dead:Boolean):GuardianPose3{
        val time=if(dead)0f else t
        val root=path(time)
        val yaw=heading(time)
        val bones=linkedMapOf<String,Bone3>()
        val a=attack.coerceIn(0f,1f);val g=guard.coerceIn(0f,1f);val r=hit.coerceIn(0f,1f)
        val hipY=.99f+.014f*cos(time*2f*PI.toFloat()/STEP)-g*.025f-r*.035f
        val torso=V3(0f,hipY+.10f,0f)
        bones["Torso"]=Bone3(torso,V3(.04f*sin(time*1.35f),-1f,.10f*r-.055f*a),-yaw*.18f)
        bones["Head"]=Bone3(V3(0f,hipY+.86f,-r*.055f),V3(0f,-1f,.09f*r),-yaw*.45f)
        var cast=V3(-.5f,1f,.2f);var ward=V3(.5f,1f,.3f)
        for(side in listOf(-1f,1f)){
            val id=if(side<0f)"L" else "R"
            val hip=V3(side*.24f,hipY,0f)
            val foot=(ankle(time,side)-root).yaw(-yaw)
            val k=knee(hip,foot)
            bones[id+"Thigh"]=Bone3(hip,k-hip)
            bones[id+"Shin"]=Bone3(k,foot-k)
            bones[id+"Foot"]=Bone3(foot,heading=footHeading(time,side)-yaw)
            val shoulder=V3(side*.50f,hipY+.65f,0f)
            val swing=sin(time*2f*PI.toFloat()/STEP)*side*.16f
            val upper=V3(side*.18f,-1f,swing+if(side<0f)a*.85f else g*.85f).unit()
            val elbow=shoulder+upper*.39f
            val lower=V3(side*.10f,-1f,swing+if(side<0f)a*2.2f else g*2.6f).unit()
            bones[id+"UpperArm"]=Bone3(shoulder,upper)
            bones[id+"Forearm"]=Bone3(elbow,lower)
            val forearm=bones.getValue(id+"Forearm")
            if(side<0f)cast=forearm.local(V3(0f,.055f,.275f)) else ward=forearm.local(V3(0f,-.15f,.37f))
        }
        return GuardianPose3(root,yaw,bones,cast,torso+V3(0f,.34f,.30f),ward)
    }
}
