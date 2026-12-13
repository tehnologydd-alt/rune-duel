package com.tehnologydd.runeduel

import kotlin.math.*

internal object WeaponGrip3 {
    val socket=V3(0f,-.075f,.065f)
    const val HAMMER_ANGLE=120f
    const val HAMMER_WRIST_HEADING=-65f
    const val STAFF_ANGLE=8f
    private fun point(local:V3,angle:Float):V3{
        val r=angle*PI.toFloat()/180f
        return socket+V3(local.x*cos(r)-local.y*sin(r),local.x*sin(r)+local.y*cos(r),local.z)
    }
    // Shaft mesh spans [-.52,+.58] in grip space (center .03, length 1.10).
    // Only the weapon rotates 180 degrees around the existing grip's local Z.
    private fun hammerPoint(hand:Bone3,local:V3)=hand.local(point(V3(-local.x,-local.y,local.z),HAMMER_ANGLE))
    fun hammerShaft(hand:Bone3,y:Float)=hammerPoint(hand,V3(0f,y,0f))
    fun hammer(hand:Bone3)=hammerPoint(hand,V3(0f,.56f,.17f))
    fun staff(hand:Bone3)=hand.local(point(V3(0f,.825f,0f),STAFF_ANGLE))
}
