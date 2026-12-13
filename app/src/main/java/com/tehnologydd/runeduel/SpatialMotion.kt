package com.tehnologydd.runeduel

import kotlin.math.*

internal object SpatialMotion {
    fun ease(value:Float):Float {
        val u=value.coerceIn(0f,1f)
        return u*u*u*(u*(u*6f-15f)+10f)
    }
    fun mix(a:V3,b:V3,t:Float)=a+(b-a)*t
    fun velocity(time:Float,path:(Float)->V3):V3=(path(time+.025f)-path(time-.025f))*20f
    /** Lift and horizontal velocity both vanish at takeoff and landing. */
    fun swing(from:V3,to:V3,phase:Float,maxLift:Float):V3 {
        val u=phase.coerceIn(0f,1f)
        val travel=(to-from).length()
        val lift=maxLift*(travel/.32f).coerceIn(.35f,1f)
        return mix(from,to,ease(u))+V3(0f,lift*sin(PI.toFloat()*u).pow(2),0f)
    }
    fun footPitch(phase:Float):V3 {
        val u=phase.coerceIn(0f,1f)
        return V3(0f,-1f,.22f*sin(2f*PI.toFloat()*u)*sin(PI.toFloat()*u))
    }
    /** Maximum hip elevation that keeps an anchored ankle inside the leg reach. */
    fun hipCeiling(foot:V3,hipX:Float,hipZ:Float,reach:Float):Float {
        val dx=foot.x-hipX;val dz=foot.z-hipZ
        return foot.y+sqrt((reach*reach-dx*dx-dz*dz).coerceAtLeast(0f))
    }
    fun envelope(phase:Float,start:Float,peak:Float,hold:Float,end:Float):Float{
        val p=phase.coerceIn(0f,1f)
        return when{
            p<=start||p>=end->0f
            p<peak->ease((p-start)/(peak-start))
            p<=hold->1f
            else->1f-ease((p-hold)/(end-hold))
        }
    }
    data class Action(val windup:Float,val attack:Float,val guard:Float,val hit:Float)
    /** Shared normalized beat. Preparation precedes projectile release; recoil
     * starts at the actual contact point. */
    fun action(phase:Float,attack:Boolean,guard:Boolean,hit:Boolean,contact:Float):Action=Action(
        if(attack)envelope(phase,0f,.15f,.22f,.38f) else 0f,
        if(attack)envelope(phase,.18f,.38f,.58f,.95f) else 0f,
        if(guard)envelope(phase,0f,.22f,max(.72f,contact),.98f) else 0f,
        if(hit)envelope(phase,contact,min(contact+.12f,.88f),min(contact+.16f,.92f),1f) else 0f
    )
}
