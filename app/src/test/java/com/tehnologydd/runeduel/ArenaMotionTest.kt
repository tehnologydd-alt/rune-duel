package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.EnemyKind
import org.junit.Assert.*
import org.junit.Test

class ArenaMotionTest {
    @Test fun allOpponentsMoveWithoutAnAction(){
        for(kind in EnemyKind.entries){
            val samples=(0..200).map{ArenaMotion.sample(kind,it*.1f)}
            assertTrue(samples.maxOf{it.x}-samples.minOf{it.x}>.04f)
            assertTrue(samples.maxOf{it.depth}-samples.minOf{it.depth}>.025f)
            assertTrue(samples.all{kotlin.math.abs(it.x)<.17f&&kotlin.math.abs(it.y)<.04f})
        }
    }
    @Test fun guardianStepsAndWitchFloats(){
        val guardian=ArenaMotion.sample(EnemyKind.GUARDIAN,.5f)
        val witch=ArenaMotion.sample(EnemyKind.WITCH,.5f)
        assertTrue(kotlin.math.abs(guardian.stride)>.5f)
        assertEquals(0f,witch.stride,.001f)
        assertTrue(kotlin.math.abs(witch.secondary)>.5f)
    }
    @Test fun deadCharactersStop(){
        for(kind in EnemyKind.entries){
            assertEquals(ArenaMotion.sample(kind,2f,dead=true),ArenaMotion.sample(kind,20f,dead=true))
        }
    }
}
