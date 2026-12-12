package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.*
import org.junit.Assert.*
import org.junit.Test

class MagicEffectsTest {
    private fun enemy(kind:EnemyKind,label:String)=SpellVisuals.choose(BattleEffect(true,false,EffectKind.FIRE,12,label),kind)
    @Test fun dragonAttacksHaveDistinctChoreography(){
        assertEquals(SpellVisual.EMBERS,enemy(EnemyKind.DRAGON,"Град углей"))
        assertEquals(SpellVisual.FIREBALL,enemy(EnemyKind.DRAGON,"Огненный шар"))
        assertEquals(SpellVisual.BREATH,enemy(EnemyKind.DRAGON,"Драконье пламя"))
        assertEquals(SpellVisual.HEAT,enemy(EnemyKind.DRAGON,"Волна жара"))
        assertEquals(SpellVisual.BITE,enemy(EnemyKind.DRAGON,"Укус"))
    }
    @Test fun guardianAndWitchUseOwnEffects(){
        assertEquals(SpellVisual.HAMMER,enemy(EnemyKind.GUARDIAN,"Удар молота"))
        assertEquals(SpellVisual.QUAKE,enemy(EnemyKind.GUARDIAN,"Каменный обвал"))
        assertEquals(SpellVisual.ICE,enemy(EnemyKind.WITCH,"Ледяной осколок"))
        assertEquals(SpellVisual.BLIZZARD,enemy(EnemyKind.WITCH,"Ледяная буря"))
        assertEquals(SpellVisual.DRAIN,enemy(EnemyKind.WITCH,"Похищение маны"))
    }
    @Test fun playerElementDoesNotDependOnOpponent(){
        for(kind in EnemyKind.entries){
            assertEquals(SpellVisual.LIGHTNING,SpellVisuals.choose(BattleEffect(false,true,EffectKind.LIGHTNING,15,"Соулу"),kind))
            assertEquals(SpellVisual.ICE,SpellVisuals.choose(BattleEffect(false,true,EffectKind.ICE,8,"Иса"),kind))
            assertEquals(SpellVisual.CHAOS,SpellVisuals.choose(BattleEffect(false,true,EffectKind.FIRE,20,"Комбо: Пламя хаоса"),kind))
        }
    }
    @Test fun contactMatchesShieldPlayback(){
        val e=BattleEffect(false,true,EffectKind.FIRE,10,"Огонь",shieldBefore=20,shieldAfter=10)
        assertEquals(0f,SpellVisuals.progress(SpellVisuals.RELEASE),.001f)
        assertEquals(1f,SpellVisuals.progress(SpellVisuals.CONTACT),.001f)
        assertEquals(20,ShieldPlayback.value(listOf(e),0,SpellVisuals.CONTACT-.001f,true,10))
        assertEquals(10,ShieldPlayback.value(listOf(e),0,SpellVisuals.CONTACT,true,10))
    }
}
