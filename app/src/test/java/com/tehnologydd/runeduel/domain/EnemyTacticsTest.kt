package com.tehnologydd.runeduel.domain
import org.junit.Assert.*
import org.junit.Test
class EnemyTacticsTest {
    @Test fun enemiesHaveDifferentTactics() {
        val d=BattleState.newDuel(EnemyKind.DRAGON)
        val g=BattleState.newDuel(EnemyKind.GUARDIAN)
        val w=BattleState.newDuel(EnemyKind.WITCH)
        assertEquals(3,listOf(d,g,w).map{it.forecast().first().name}.toSet().size)
        assertEquals(EnemyAction.DRAIN,w.forecast().first().action)
    }
    @Test fun guardianShieldsAndForecastMatches() {
        val s=BattleState.newDuel(EnemyKind.GUARDIAN).let{it.copy(enemy=it.enemy.copy(shield=0))}
        assertEquals(EnemyAction.SHIELD,s.forecast().first().action)
        val r=CombatEngine.pass(s)!!
        assertEquals(30,r.enemy.shield);assertEquals(s.mage.hp,r.mage.hp)
        assertEquals(EffectKind.SHIELD,r.effects.last().kind)
    }
    @Test fun witchHeals() {
        val s=BattleState.newDuel(EnemyKind.WITCH).let{it.copy(turn=2,enemy=it.enemy.copy(hp=40))}
        assertEquals(EnemyAction.HEAL,s.forecast().first().action)
        assertEquals(64,CombatEngine.pass(s)!!.enemy.hp)
    }
    @Test fun visualsFollowActualCombat() {
        val r=CombatEngine.cast(BattleState(),RuneCombo(listOf(ChargedRune("ᚠ",70))),{1.0})!!
        assertEquals(2,r.effects.size);assertEquals(20,r.effects.first().amount)
        assertTrue(r.effects.first().toEnemy);assertFalse(r.effects.last().toEnemy)
    }
    @Test fun victoryHasNoEnemyEffect() {
        val s=BattleState().let{it.copy(enemy=it.enemy.copy(hp=5))}
        val r=CombatEngine.cast(s,RuneCombo(listOf(ChargedRune("ᚠ",70))),{1.0})!!
        assertTrue(r.effects.none{it.fromEnemy})
    }
}
