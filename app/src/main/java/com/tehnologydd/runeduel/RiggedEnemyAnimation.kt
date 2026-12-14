package com.tehnologydd.runeduel

import com.google.android.filament.gltfio.Animator
import com.tehnologydd.runeduel.domain.EnemyKind

/** Playback for imported GLB skins. Keep battle rules and legacy rig intact. */
internal class RiggedEnemyAnimation(private val animator:Animator, private val kind:EnemyKind){
    private val clips=(0 until animator.animationCount).associateBy{animator.getAnimationName(it)}
    private var current:String?=null
    private var previous:String?=null
    private var started=0L
    private var previousTime=0f
    private var sampledTime=0f
    init{
        require(listOf("idle","walk","attack","cast","guard","hit","death").all{it in clips}){"Imported GLB missing required animation clips"}
        require(clips.values.all{animator.getAnimationDuration(it)>0f}){"Invalid animation duration"}
    }
    fun update(state:GuardianFrame3,now:Long){
        val desired=when{
            !state.alive->"death"
            state.animationHit>.10f->"hit"
            state.animationAttack>.08f->"attack"
            state.magicCharge>.08f->"cast"
            state.animationGuard>.08f->"guard"
            kind==EnemyKind.DRAGON->"walk"
            else->"idle"
        }
        val old=current
        if(old!=desired){
            previous=old
            previousTime=sampledTime
            current=desired
            started=now
        }
        val index=clips.getValue(desired)
        val elapsed=((now-started)/1_000_000_000.0).toFloat().coerceAtLeast(0f)
        val duration=animator.getAnimationDuration(index)
        sampledTime=if(desired=="idle"||desired=="walk")elapsed%duration else elapsed.coerceAtMost(duration)
        animator.applyAnimation(index,sampledTime)
        previous?.let{p->
            val alpha=(elapsed/.12f).coerceIn(0f,1f)
            if(alpha<1f)animator.applyCrossFade(clips.getValue(p),previousTime,alpha)
            else previous=null
        }
        animator.updateBoneMatrices()
    }
}
