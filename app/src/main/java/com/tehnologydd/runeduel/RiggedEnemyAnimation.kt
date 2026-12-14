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
    var clip="walk";private set
    var normalizedTime=0f;private set
    private var walkTime=0f
    private var quietTime=0f
    // Persistent world-space approach; never wrap back to the starting point.
    val dragonAdvance:Float get()=.144f*(walkTime/animator.getAnimationDuration(clips.getValue("walk"))).coerceIn(0f,1f)
    private var lastUpdate=0L
    init{
        require(listOf("idle","walk","attack","cast","guard","hit","death").all{it in clips}){"Imported GLB missing required animation clips"}
        require(clips.values.all{animator.getAnimationDuration(it)>0f}){"Invalid animation duration"}
    }
    fun update(state:GuardianFrame3,now:Long){
        val dt=if(lastUpdate==0L)0f else ((now-lastUpdate)/1_000_000_000.0).toFloat().coerceIn(0f,.1f)
        lastUpdate=now
        val dragonWalkDuration=if(kind==EnemyKind.DRAGON)animator.getAnimationDuration(clips.getValue("walk")) else 0f
        if(kind==EnemyKind.DRAGON&&state.alive&&state.dragonAction==null)quietTime+=dt
        val desired=if(kind==EnemyKind.DRAGON&&state.alive){
            state.dragonAction?:if(quietTime>=1.2f&&walkTime<dragonWalkDuration)"walk" else "idle"
        }else when{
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
        sampledTime=if(kind==EnemyKind.DRAGON&&state.alive){
            when(desired){
                "walk"->{walkTime=(walkTime+dt).coerceAtMost(duration);walkTime}
                "idle"->elapsed%duration
                else->state.dragonPhase.coerceIn(0f,1f)*duration
            }
        }else if(desired=="idle"||desired=="walk")elapsed%duration else elapsed.coerceAtMost(duration)
        clip=desired
        normalizedTime=(sampledTime/duration).coerceIn(0f,1f)
        animator.applyAnimation(index,sampledTime)
        previous?.let{p->
            val alpha=(elapsed/(if(kind==EnemyKind.DRAGON).22f else .12f)).coerceIn(0f,1f)
            if(alpha<1f)animator.applyCrossFade(clips.getValue(p),previousTime,alpha)
            else previous=null
        }
        animator.updateBoneMatrices()
    }
}
