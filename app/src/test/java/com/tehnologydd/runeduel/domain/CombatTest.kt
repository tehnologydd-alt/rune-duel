package com.tehnologydd.runeduel.domain
import org.junit.Assert.*
import org.junit.Test

class CombatTest {
    private fun combo(vararg glyph:String)=RuneCombo(glyph.map{ChargedRune(it,70)})
    private val noCrit={1.0}
    @Test fun attackAndEnemyResponse() {
        val r=CombatEngine.cast(BattleState(),combo("ᚠ"),noCrit)!!
        assertEquals(125,r.enemy.hp);assertEquals(98,r.mage.hp)
        assertEquals(32,r.mage.mana);assertEquals(2,r.turn)
        assertEquals("Огненный шар",r.forecast().first().name)
    }
    @Test fun criticalAndAccuracy() {
        val r=CombatEngine.cast(BattleState(),RuneCombo(listOf(ChargedRune("ᚠ",100))),{0.0})!!
        assertEquals(107,r.enemy.hp);assertTrue(r.log.any{it.contains("КРИТ")})
    }
    @Test fun shieldAndControl() {
        val a=CombatEngine.cast(BattleState(),combo("ᛉ"),noCrit)!!
        assertEquals(112,a.mage.hp);assertEquals(6,a.mage.shield)
        val b=CombatEngine.cast(BattleState(),combo("ᛁ"),noCrit)!!
        assertEquals(106,b.mage.hp)
    }
    @Test fun healAndCaps() {
        val state=BattleState().let{it.copy(mage=it.mage.copy(hp=100))}
        val r=CombatEngine.cast(state,combo("ᛒ"),noCrit)!!
        assertEquals(98,r.mage.hp);assertEquals(112,state.mage.heal(1000).hp)
        assertEquals(112,state.mage.defend(1000).shield)
    }
    @Test fun exactRecipeHasBonus() {
        val r=CombatEngine.cast(BattleState(),combo("ᚠ","ᚢ"),noCrit)!!
        assertEquals(101,r.enemy.hp);assertEquals(0,r.mage.boost)
        assertTrue(r.log.any{it.contains("Огненный взрыв")})
    }
    @Test fun boostPersists() {
        val a=CombatEngine.cast(BattleState(),combo("ᚢ"),noCrit)!!
        assertEquals(12,a.mage.boost)
        val b=CombatEngine.cast(a,combo("ᚠ"),noCrit)!!
        assertEquals(113,b.enemy.hp);assertEquals(0,b.mage.boost)
    }
    @Test fun manaBudgetAndPass() {
        val state=BattleState().let{it.copy(mage=it.mage.copy(mana=2))}
        assertNull(CombatEngine.cast(state,combo("ᚠ"),noCrit))
        assertNull(CombatEngine.cast(state,RuneCombo(),noCrit))
        val p=CombatEngine.pass(state)!!
        assertEquals(15,p.mage.mana);assertEquals(2,p.turn)
    }
    @Test fun victoryStopsRetaliation() {
        val state=BattleState().let{it.copy(enemy=it.enemy.copy(hp=10))}
        val won=CombatEngine.cast(state,combo("ᚠ"),noCrit)!!
        assertEquals(BattleOutcome.VICTORY,won.outcome);assertEquals(112,won.mage.hp)
        assertNull(CombatEngine.pass(won));assertNull(CombatEngine.cast(won,combo("ᚠ"),noCrit))
    }
    @Test fun defeatStopsBattle() {
        val state=BattleState().let{it.copy(mage=it.mage.copy(hp=5))}
        val lost=CombatEngine.pass(state)!!
        assertEquals(BattleOutcome.DEFEAT,lost.outcome);assertEquals(0,lost.mage.hp)
        assertNull(CombatEngine.pass(lost))
    }
    @Test fun enemyFallbackMatchesForecast() {
        val state=BattleState().let{it.copy(enemy=it.enemy.copy(mana=0))}
        assertEquals("Укус",state.forecast().first().name)
        val p=CombatEngine.pass(state)!!
        assertEquals(94,p.mage.hp);assertTrue(p.log.any{it.contains("Укус")})
    }
    @Test fun expensiveComboActuallyConsumesMana() {
        val r=CombatEngine.cast(BattleState(),combo("ᛉ","ᛉ","ᛉ","ᛉ"),noCrit)!!
        assertEquals(29,r.mage.mana)
    }
}
