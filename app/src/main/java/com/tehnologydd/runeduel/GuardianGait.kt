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
internal data class Bone3(val at:V3,val down:V3=V3(0f,-1f,0f),val heading:Float=0f,val hingeAxis:V3?=null){
    /** Column-major transform, local -Y follows the bone. */
    fun local(v:V3):V3{
        val m=matrix()
        return at+V3(m[0]*v.x+m[4]*v.y+m[8]*v.z,m[1]*v.x+m[5]*v.y+m[9]*v.z,m[2]*v.x+m[6]*v.y+m[10]*v.z)
    }
    /** Child orientation in the parent's orthonormal frame. Translation is
     * the fixed anatomical socket, never a second model-space position. */
    fun attachedMatrix(parent:Bone3,socket:V3):FloatArray{
        val p=parent.matrix()
        val c=matrix()
        val result=FloatArray(16)
        for(column in 0..2)for(row in 0..2){
            result[column*4+row]=p[row*4]*c[column*4]+p[row*4+1]*c[column*4+1]+p[row*4+2]*c[column*4+2]
        }
        result[12]=socket.x;result[13]=socket.y;result[14]=socket.z;result[15]=1f
        return result
    }
    fun matrix():FloatArray{
        val y=down.unit()*-1f
        val forward=V3(0f,0f,1f).yaw(heading)
        val side=y.cross(forward)
        // Wing joints can specify a common hinge axis; other bones retain
        // their existing heading-based orthonormal frame.
        val projected=hingeAxis?.let{it-y*it.dot(y)}
        val x=if(projected!=null&&projected.length()>.001f)projected.unit()
            else if(side.length()<.001f)y.cross(V3(1f,0f,0f)).unit() else side.unit()
        val z=x.cross(y).unit()
        return floatArrayOf(x.x,x.y,x.z,0f,y.x,y.y,y.z,0f,z.x,z.y,z.z,0f,at.x,at.y,at.z,1f)
    }
}
internal data class GuardianPose3(val travel:V3,val yaw:Float,val bones:Map<String,Bone3>,val cast:V3,val impact:V3,val ward:V3){
    fun world(local:V3)=travel+local.yaw(yaw)
}
internal object GuardianGait {
    const val HEIGHT=2.25f
    val HEAD_SOCKET=V3(0f,.70f,0f)
    val jointNames=listOf("Torso","Head","LThigh","LShin","LFoot","RThigh","RShin","RFoot","LUpperArm","LForearm","LHand","RUpperArm","RForearm","RHand")
    private const val STEP=1.34f
    private const val STANCE=.62f
    private const val THIGH=.49f
    private const val SHIN=.49f
    private fun path(t:Float)=V3(.54f*sin(t*.68f),0f,.30f*sin(t*.83f+.4f))
    private fun heading(t:Float):Float{
        val v=SpatialMotion.velocity(t,::path)
        // Strafe toward the travel direction, but keep facing the mage.
        return (v.x*52f+v.z*12f).coerceIn(-30f,30f)
    }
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
        return SpatialMotion.swing(current,next,swing,.13f)
    }
    internal fun swingPhase(time:Float,side:Float):Float{
        val offset=if(side<0f)0f else STEP*.5f
        val start=floor((time+offset)/STEP)*STEP-offset
        return ((time-start)/STEP-STANCE).div(1f-STANCE).coerceIn(0f,1f)
    }
    private fun footHeading(time:Float,side:Float):Float{
        val offset=if(side<0f)0f else STEP*.5f
        val start=floor((time+offset)/STEP)*STEP-offset
        val f=(time-start)/STEP
        val first=heading(start+STEP*STANCE*.5f)
        if(f<=STANCE)return first
        val next=heading(start+STEP*(1f+STANCE*.5f))
        return first+(next-first)*SpatialMotion.ease((f-STANCE)/(1f-STANCE))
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
    fun sample(t:Float,attack:Float,guard:Float,hit:Float,dead:Boolean,windup:Float=0f):GuardianPose3{
        val time=if(dead)0f else t
        val root=path(time)
        val yaw=heading(time)
        val bones=linkedMapOf<String,Bone3>()
        val a=attack.coerceIn(0f,1f);val g=guard.coerceIn(0f,1f);val r=hit.coerceIn(0f,1f)
        val wind=windup.coerceIn(0f,1f)
        val feet=listOf(-1f,1f).associateWith{(ankle(time,it)-root).yaw(-yaw)}
        val supportShift=(swingPhase(time,-1f)-swingPhase(time,1f)).let{sin(it*PI.toFloat())*.035f}
        val ceiling=feet.minOf{(side,foot)->SpatialMotion.hipCeiling(foot,side*.24f+supportShift,0f,THIGH+SHIN-.025f)}
        val hipY=min(.965f+.012f*cos(time*2f*PI.toFloat()/STEP)-g*.055f-r*.06f,ceiling)
        val torso=V3(supportShift,hipY+.10f,0f)
        val v=SpatialMotion.velocity(time,::path).yaw(-yaw)
        val body=Bone3(torso,V3(-v.x*.16f,-1f,-v.z*.12f+.13f*r-.08f*a),-yaw*.16f-wind*14f+a*9f)
        bones["Torso"]=body
        bones["Head"]=Bone3(body.local(HEAD_SOCKET),V3(body.down.x*.65f,-1f,body.down.z*.65f+.04f*r),body.heading-yaw*.35f)
        var cast=V3(-.5f,1f,.2f);var ward=V3(.5f,1f,.3f)
        for(side in listOf(-1f,1f)){
            val id=if(side<0f)"L" else "R"
            val hip=V3(side*.24f+supportShift,hipY,0f)
            val foot=feet.getValue(side)
            val k=knee(hip,foot)
            bones[id+"Thigh"]=Bone3(hip,k-hip)
            bones[id+"Shin"]=Bone3(k,foot-k)
            val footYaw=footHeading(time,side)-yaw
            bones[id+"Foot"]=Bone3(foot,SpatialMotion.footPitch(swingPhase(time,side)).yaw(footYaw),footYaw)
            val shoulder=body.local(V3(side*.50f,.55f,0f))
            val swing=sin(time*2f*PI.toFloat()/STEP)*side*.12f*(1f-max(a,g))
            val upper=if(side<0f)V3(-.42f-wind*.46f,-1f+wind*1.35f+a*.55f,swing+.36f-wind*.60f+a*1.20f).unit()
                else V3(.18f+g*.25f,-1f+g*.65f,swing+g*.85f).unit()
            val elbow=shoulder+upper*.39f
            val lower=if(side<0f)V3(-.38f-wind*.16f,-1f+wind*1.7f+a*.9f,swing+.41f-wind*.25f+a*2.2f).unit()
                else V3(-g*.45f,-1f+g*1.20f,swing+g*1.9f).unit()
            bones[id+"UpperArm"]=Bone3(shoulder,upper)
            bones[id+"Forearm"]=Bone3(elbow,lower)
            val forearm=bones.getValue(id+"Forearm")
            val wrist=forearm.local(V3(0f,-.33f,0f))
            val hand=Bone3(wrist,if(side<0f)V3(lower.x*.45f,-1f+wind*1.6f+a*.7f,lower.z*.65f+.15f).unit() else lower,if(side<0f)WeaponGrip3.HAMMER_WRIST_HEADING else 0f)
            bones[id+"Hand"]=hand
            if(side<0f)cast=WeaponGrip3.hammer(hand) else ward=forearm.local(V3(0f,-.15f,.37f))
        }
        return GuardianPose3(root,yaw,bones,cast,body.local(V3(0f,.34f,.30f)),ward)
    }
}
