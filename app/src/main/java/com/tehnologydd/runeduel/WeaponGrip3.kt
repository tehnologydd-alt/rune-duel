package com.tehnologydd.runeduel

import kotlin.math.*

internal object WeaponGrip3 {
    val socket=V3(0f,-.075f,.065f)
    const val HAMMER_ANGLE=120f
    const val STAFF_ANGLE=8f
    private fun point(local:V3,angle:Float):V3{
        val r=angle*PI.toFloat()/180f
        return socket+V3(local.x*cos(r)-local.y*sin(r),local.x*sin(r)+local.y*cos(r),local.z)
    }
    fun hammer(hand:Bone3)=hand.local(point(V3(0f,.56f,.17f),HAMMER_ANGLE))
    fun staff(hand:Bone3)=hand.local(point(V3(0f,.825f,0f),STAFF_ANGLE))
}
