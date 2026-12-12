package com.tehnologydd.runeduel.domain
import org.junit.Assert.*
import org.junit.Test
class ShieldPlaybackTest {
    @Test fun shieldAppearsThenAbsorbsDamageAtImpact(){
        val result=CombatEngine.cast(BattleState(),RuneCombo(listOf(ChargedRune("ᛉ",70))),{1.0})!!
        val effects=result.effects
        assertEquals(20,effects[0].shieldAfter)
        assertEquals(14,effects[1].absorbed)
        assertEquals(0,ShieldPlayback.value(effects,0,.1f,false,result.mage.shield))
        assertEquals(20,ShieldPlayback.value(effects,0,.5f,false,result.mage.shield))
        assertEquals(20,ShieldPlayback.value(effects,1,.4f,false,result.mage.shield))
        assertEquals(6,ShieldPlayback.value(effects,1,.8f,false,result.mage.shield))
        assertEquals(112,result.mage.hp)
    }
    @Test fun shieldAbsorptionIsIndependentOfHealthDamage(){
        val state=BattleState().let{it.copy(enemy=it.enemy.copy(shield=5))}
        val result=CombatEngine.cast(state,RuneCombo(listOf(ChargedRune("ᚠ",70))),{1.0})!!
        assertEquals(5,result.effects.first().absorbed)
        assertEquals(20,result.effects.first().amount)
        assertEquals(130,result.enemy.hp)
    }
}
