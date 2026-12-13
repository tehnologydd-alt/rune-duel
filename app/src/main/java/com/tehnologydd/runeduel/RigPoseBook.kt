package com.tehnologydd.runeduel

import kotlin.math.roundToInt

internal enum class RigAction { IDLE, ATTACK, GUARD, HIT }

/** Base attachments retain their original keys. Pose entries are deltas, stored
 * in a separate namespace inside the existing exported profile. */
internal class RigPoseBook(private val source:RigProfile){
    val base:RigProfile=source.filterKeys{!isPoseKey(it)}
    private val tracks=source.entries.mapNotNull{(key,value)->
        val parts=key.split('/')
        if(parts.size!=4||parts[1]!="pose")return@mapNotNull null
        val section=parts[2].split('_')
        if(section.size!=2)return@mapNotNull null
        val action=RigAction.entries.firstOrNull{it.name.lowercase()==section[0]}?:return@mapNotNull null
        val frame=section[1].toIntOrNull()?.takeIf{it in 0..100}?:return@mapNotNull null
        Entry(parts[0],action,frame,parts[0]+"/"+parts[3],value)
    }.groupBy{it.actor to it.action}
    private data class Entry(val actor:String,val action:RigAction,val frame:Int,val key:String,val value:RigAdjustment)

    fun frames(actor:String,action:RigAction):List<Int> =
        tracks[actor to action].orEmpty().map{it.frame}.distinct().sorted()

    /** A single authored key is a target pose, not a brief flash in the middle
     * of an effect. Hold it through the meaningful part of the spell.
     * Multi-key timelines retain their authored order and spacing. */
    fun playbackPhase(actor:String,action:RigAction,effectPhase:Float):Float {
        val p=effectPhase.coerceIn(0f,1f)
        val frames=frames(actor,action)
        if(action==RigAction.IDLE)return 0f
        if(frames.isEmpty())return p
        val contact=SpellVisuals.CONTACT
        val normalized=if(action==RigAction.HIT)((p-contact)/(1f-contact)).coerceIn(0f,1f) else p
        if(frames.size!=1||frames[0] !in 1..99)return normalized
        val key=frames[0]/100f
        val enter=when(action){RigAction.ATTACK->.28f;RigAction.GUARD->.35f;RigAction.HIT->.24f;else->.5f}
        val leave=when(action){RigAction.ATTACK->.63f;RigAction.GUARD->.80f;RigAction.HIT->.52f;else->.5f}
        fun smooth(t:Float):Float{val x=t.coerceIn(0f,1f);return x*x*(3f-2f*x)}
        return when{
            normalized<enter->key*smooth(normalized/enter)
            normalized<=leave->key
            else->key+(1f-key)*smooth((normalized-leave)/(1f-leave))
        }
    }
    fun hasAction(actor:String,action:RigAction)=frames(actor,action).isNotEmpty()

    fun resolve(actor:String,action:RigAction,phase:Float):RigProfile{
        val idle=tracks[actor to RigAction.IDLE].orEmpty().associate{it.key to it.value}
        val active=if(action==RigAction.IDLE)emptyList() else tracks[actor to action].orEmpty()
        if(idle.isEmpty()&&active.isEmpty())return base
        val result=base.toMutableMap()
        val byPart=active.groupBy{it.key}
        val t=phase.coerceIn(0f,1f)*100f
        for(key in idle.keys+byPart.keys){
            if(!posePart(key))continue
            val neutral=idle[key]?:RigAdjustment()
            val samples=byPart[key].orEmpty().associate{it.frame to it.value}.toMutableMap()
            if(samples.isNotEmpty()){
                samples.putIfAbsent(0,neutral)
                samples.putIfAbsent(100,neutral)
            }
            val low=samples.keys.filter{it<=t}.maxOrNull()
            val high=samples.keys.filter{it>=t}.minOrNull()
            val delta=if(low!=null&&high!=null){
                if(low==high)samples.getValue(low) else blend(samples.getValue(low),samples.getValue(high),(t-low)/(high-low))
            }else neutral
            val mount=base[key]?:RigAdjustment()
            result[key]=mount.copy(dx=mount.dx+delta.dx,dy=mount.dy+delta.dy,angle=wrap(mount.angle+delta.angle)).bounded()
        }
        return result
    }
    /** Save a full visible pose at the current time, not the attachment geometry.
     * A subsequent edit to another action cannot overwrite this frame. */
    fun saveFrame(actor:String,action:RigAction,phase:Float,visible:Collection<String>,effective:RigProfile):RigProfile{
        val frame=if(action==RigAction.IDLE)0 else (phase.coerceIn(0f,1f)*100).roundToInt()
        val output=source.toMutableMap()
        for(key in visible.distinct()){
            if(!key.startsWith("$actor/")||!posePart(key))continue
            val mount=base[key]?:RigAdjustment()
            val value=effective[key]?:mount
            val saved=RigAdjustment(dx=value.dx-mount.dx,dy=value.dy-mount.dy,angle=wrap(value.angle-mount.angle))
            output[frameKey(key,action,frame)]=saved
        }
        return output
    }
    fun resetPart(key:String,action:RigAction,phase:Float):RigProfile{
        if(base[key]?.locked==true)return source
        val actor=key.substringBefore('/')
        val effective=resolve(actor,action,phase)+(key to (base[key]?:RigAdjustment()))
        return saveFrame(actor,action,phase,listOf(key),effective)
    }
    fun resetFrame(actor:String,action:RigAction,phase:Float):RigProfile{
        val frame=if(action==RigAction.IDLE)0 else (phase.coerceIn(0f,1f)*100).roundToInt()
        return source.filterKeys{key->
            val prefix="$actor/pose/${action.name.lowercase()}_$frame/"
            !key.startsWith(prefix)||base["$actor/"+key.substringAfterLast('/')]?.locked==true
        }
    }
    companion object {
        fun isPoseKey(key:String)=key.split('/').getOrNull(1)=="pose"
        fun posePart(key:String):Boolean {
            if(isPoseKey(key))return false
            val id=key.substringAfterLast('/')
            return !JointCatalog.weapon(id)&&!id.endsWith("_tip")&&!id.endsWith("_tail")&&!id.endsWith("_grip")&&!id.endsWith("_fingers")
        }
        private fun frameKey(key:String,action:RigAction,frame:Int)=
            key.substringBefore('/')+"/pose/"+action.name.lowercase()+"_"+frame+"/"+key.substringAfterLast('/')
        private fun wrap(value:Float)=((value+540f)%360f)-180f
        private fun blend(a:RigAdjustment,b:RigAdjustment,t:Float)=RigAdjustment(
            dx=a.dx+(b.dx-a.dx)*t,dy=a.dy+(b.dy-a.dy)*t,angle=wrap(a.angle+wrap(b.angle-a.angle)*t))
    }
}
