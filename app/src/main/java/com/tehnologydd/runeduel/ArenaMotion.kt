package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.EnemyKind
import kotlin.math.*

internal data class ArenaMovement(val x:Float,val y:Float,val depth:Float,val lean:Float,val stride:Float,val secondary:Float)
internal object ArenaMotion {
    /** Screen-independent travel fractions. No gameplay dodge or damage changes. */
    fun sample(kind:EnemyKind,time:Float,active:Float=0f,hit:Float=0f,dead:Boolean=false):ArenaMovement {
        if(dead)return ArenaMovement(0f,0f,1f,0f,0f,0f)
        val activity=active.coerceIn(0f,1f)
        val recoil=hit.coerceIn(0f,1f)
        val t=time
        val wave=sin(t*.92f)
        val step=sin(t*3.1f)
        return when(kind){
            EnemyKind.WITCH->ArenaMovement(
                .105f*wave+.025f*sin(t*1.91f)+.024f*activity*sin(t*2.2f),
                -.009f+.014f*sin(t*1.7f)-.008f*activity,
                1f+.035f*sin(t*.61f),3.2f*sin(t*.92f+.7f),0f,sin(t*2.15f))
            EnemyKind.GUARDIAN->ArenaMovement(
                .055f*sin(t*.70f)+.007f*step,
                .014f*sin(t*.77f)-.003f*abs(step)+.008f*recoil,
                1f+.045f*sin(t*.77f),2.4f*sin(t*.70f+.6f),step, sin(t*1.45f))
            EnemyKind.DRAGON->ArenaMovement(
                .028f*sin(t*.68f),.008f*sin(t*.58f)+.005f*recoil,
                1f+.023f*sin(t*.58f),1.4f*sin(t*.68f+.6f),0f,sin(t*1.48f))
        }
    }
}
