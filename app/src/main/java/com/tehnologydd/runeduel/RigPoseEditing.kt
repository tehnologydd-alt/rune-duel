package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import kotlin.math.*

internal object RigPoseEditing {
    private fun root(key:String)=key.substringBeforeLast('/')
    private fun id(key:String)=key.substringAfterLast('/')
    fun parent(key:String,keys:Set<String>):String? {
        val actor=root(key)
        val name=id(key)
        fun candidate(part:String)="$actor/$part".takeIf{it in keys}
        val body=if(actor=="guardian")"torso_front" else "torso_02"
        return when{
            name.endsWith("_fingers")->candidate(name.removeSuffix("_fingers")+"_hand")?:candidate(name.removeSuffix("_fingers"))
            name.endsWith("_hand")->candidate(name.removeSuffix("_hand")+"_lower")
            name.endsWith("_lower")->candidate(name.removeSuffix("_lower"))
            name.endsWith("_tip")||name.endsWith("_tail")->if(actor=="mage")keys.firstOrNull{it.startsWith("mage/grip_hand_")&&!it.endsWith("_fingers")&&!it.endsWith("_lower")&&!it.endsWith("_hand")} else candidate(name.substringBeforeLast('_'))
            name.endsWith("_grip")->candidate(name.removeSuffix("_grip"))
            name=="hood_front"->candidate("hood_01")
            name=="hood_01"->candidate("head_idle")
            JointCatalog.weapon(name)->if(actor=="mage")keys.firstOrNull{it.startsWith("mage/grip_hand_")&&!it.endsWith("_fingers")&&!it.endsWith("_lower")&&!it.endsWith("_hand")} else candidate("arm_01_hand")?:candidate("arm_01")
            name=="shield"->candidate("arm_03_hand")?:candidate("arm_03")
            actor!="mage"&&(name.startsWith("arm_")||name.startsWith("leg_")||name=="head_idle"||name=="robe_01"||name=="cloak_01")->candidate(body)
            else->null
        }
    }
    private fun direction(v:Offset)=atan2(v.y,v.x)*180f/PI.toFloat()
    internal fun angleDelta(from:Offset,to:Offset):Float {
        if(from.getDistance()<.01f||to.getDistance()<.01f)return 0f
        return ((direction(to)-direction(from)+540f)%360f)-180f
    }
    fun drag(profile:RigProfile,key:String,handles:Map<String,RigHandle>,delta:Offset,factor:Float):RigProfile {
        if(profile[key]?.locked==true)return profile
        val selected=handles[key]?:return profile
        val name=id(key)
        val actor=root(key)
        val parentKey=parent(key,handles.keys)
        val result=profile.toMutableMap()
        fun turn(k:String,degrees:Float){
            val old=result[k]?:RigAdjustment()
            if(old.locked)return
            result[k]=old.copy(angle=((old.angle+degrees+540f)%360f)-180f).bounded()
        }
        // Weapon ends always translate independently, even in the pose tool.
        if(name.endsWith("_tip")||name.endsWith("_tail")){
            val d=rotatePoint(delta,Offset.Zero,-selected.axes)/factor.coerceAtLeast(.001f)
            val old=result[key]?:RigAdjustment()
            result[key]=old.copy(dx=old.dx+d.x,dy=old.dy+d.y).bounded()
            return result
        }
        // Endpoint IK: root and middle rotations are the only changed values.
        if(name.endsWith("_hand")&&JointCatalog.spec(actor,name.removeSuffix("_hand"))!=null){
            val upperKey=key.removeSuffix("_hand")
            val lowerKey=upperKey+"_lower"
            if(profile[upperKey]?.locked==true||profile[lowerKey]?.locked==true)return profile
            val a=handles[upperKey]?.center
            val b=handles[lowerKey]?.center
            val c=selected.center
            if(a!=null&&b!=null){
                val points=listOf(a,b,c)
                val limits=BendLimits(0f,if(name.startsWith("leg_"))145f else 160f)
                val solved=runCatching{TwoBoneIk.solve(points,c+delta,TwoBoneIk.bendSide(points),limits)}.getOrNull()?:return profile
                val da=angleDelta(b-a,solved[1]-solved[0])
                val db=angleDelta(c-b,solved[2]-solved[1])
                turn(upperKey,da);turn(lowerKey,db-da)
                return result
            }
        }
        // Drag a middle joint by rotating its parent, not by pulling the joint apart.
        if(name.endsWith("_lower")&&parentKey!=null){
            val pivot=handles[parentKey]?.center?:return profile
            turn(parentKey,angleDelta(selected.center-pivot,selected.center+delta-pivot))
            return result
        }
        // A limb root rotates at the shoulder/hip when its visible endpoint is dragged.
        val child=handles[key+"_lower"]
        if(child!=null){
            turn(key,angleDelta(child.center-selected.center,child.center+delta-selected.center))
            return result
        }
        if(parentKey!=null){
            val pivot=handles[parentKey]?.center?:return profile
            // Rotate a held or attached piece around its own pivot. Never change its position.
            val lever=selected.center-pivot
            val rotation=if(lever.getDistance()>.01f)angleDelta(lever,lever+delta) else delta.x*.5f/factor
            turn(key,rotation)
        }else{
            // An unparented torso or first-person hand can move as a complete chain.
            val old=result[key]?:RigAdjustment()
            val d=rotatePoint(delta,Offset.Zero,-selected.axes)/factor.coerceAtLeast(.001f)
            result[key]=old.copy(dx=old.dx+d.x,dy=old.dy+d.y).bounded()
        }
        return result
    }
}
