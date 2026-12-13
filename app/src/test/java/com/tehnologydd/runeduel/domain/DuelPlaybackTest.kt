package com.tehnologydd.runeduel.domain

import org.junit.Assert.*
import org.junit.Test

class DuelPlaybackTest {
    private val attack=RuneCombo(listOf(ChargedRune("ᚠ",70)))
    @Test fun attackAndCounterShareOneBeat(){
        val result=CombatEngine.cast(BattleState(),attack,{1.0})!!
        val beat=DuelPlayback.beats(result.effects).single()
        assertNotNull(beat.mage);assertNotNull(beat.enemy)
        assertFalse(beat.mage!!.fromEnemy);assertTrue(beat.enemy!!.fromEnemy)
        assertEquals(125,result.enemy.hp);assertEquals(98,result.mage.hp)
    }
    @Test fun guardianShieldProtectsAgainstThisTurnNotNext(){
        val original=BattleState.newDuel(EnemyKind.GUARDIAN)
        val state=original.copy(enemy=original.enemy.copy(shield=0))
        val result=CombatEngine.cast(state,attack,{1.0})!!
        assertEquals(state.enemy.hp,result.enemy.hp)
        assertEquals(10,result.enemy.shield)
        val beat=DuelPlayback.beats(result.effects).single()
        assertEquals(EffectKind.SHIELD,beat.enemy!!.kind)
        assertEquals(20,beat.mage!!.absorbed)
        assertEquals(30,beat.mage!!.shieldBefore)
    }
    @Test fun mageShieldAndEnemyAttackShareOneBeat(){
        val result=CombatEngine.cast(BattleState(),RuneCombo(listOf(ChargedRune("ᛉ",70))),{1.0})!!
        val beat=DuelPlayback.beats(result.effects).single()
        assertEquals(EffectKind.SHIELD,beat.mage!!.kind)
        assertEquals(14,beat.enemy!!.absorbed)
    }
    @Test fun multiRuneNeverDuplicatesEnemyMove(){
        val result=CombatEngine.cast(BattleState(),RuneCombo(listOf(ChargedRune("ᚠ",70),ChargedRune("ᛉ",70))),{1.0})!!
        val beats=DuelPlayback.beats(result.effects)
        assertEquals(result.effects.size,beats.sumOf{it.effects.size})
        assertEquals(1,beats.count{it.enemy!=null})
        assertEquals(EffectKind.SHIELD,beats.last().mage!!.kind)
    }
    @Test fun passDoesNotInventPlayerAction(){
        val result=CombatEngine.pass(BattleState())!!
        assertNull(DuelPlayback.beats(result.effects).single().mage)
    }
}
