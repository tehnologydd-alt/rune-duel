package com.tehnologydd.runeduel.domain

/** A turn has one enemy move, and up to nine player runes plus recipe effects.
 * Pair the opponent with the first relevant player action, never replay it twice. */
data class DuelBeat(val mage:BattleEffect?=null,val enemy:BattleEffect?=null){
    val effects:List<BattleEffect> get()=listOfNotNull(mage,enemy)
}
object DuelPlayback {
    fun beats(effects:List<BattleEffect>,mageDefeated:Boolean=false):List<DuelBeat>{
        val mage=effects.filter{!it.fromEnemy}
        val enemy=effects.filter{it.fromEnemy}
        if(mage.isEmpty())return enemy.map{DuelBeat(enemy=it)}
        if(enemy.isEmpty())return mage.map{DuelBeat(mage=it)}
        // Enemy preparation is already resolved before all player effects.
        // Pair it with the first effect; subsequent absorbed attacks still
        // display their barrier. Pair hostile responses with the first attack
        // or defensive rune (or the first support rune if none).
        val first=enemy.first()
        val pair=if(first.kind==EffectKind.SHIELD||first.kind==EffectKind.HEAL)0
            else if(mageDefeated)mage.lastIndex
            else {
                // All shielding, healing and weakening used by resolution must
                // have been presented when the enemy attack reaches the mage.
                val required=mage.indexOfLast{it.kind==EffectKind.SHIELD||it.kind==EffectKind.HEAL||it.kind==EffectKind.CONTROL||it.kind==EffectKind.ICE}
                maxOf(required,mage.indexOfFirst{it.toEnemy}.coerceAtLeast(0))
            }
        return mage.mapIndexed{i,e->DuelBeat(e,first.takeIf{i==pair})}+enemy.drop(1).map{DuelBeat(enemy=it)}
    }
}
