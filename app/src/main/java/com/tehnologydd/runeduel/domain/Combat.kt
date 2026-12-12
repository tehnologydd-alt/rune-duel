package com.tehnologydd.runeduel.domain

import kotlin.math.roundToInt
import kotlin.random.Random

data class Combatant(
    val name:String, val hp:Int, val maxHp:Int, val mana:Int, val maxMana:Int,
    val regen:Int, val shield:Int=0, val boost:Int=0
) {
    init {
        require(maxHp>0 && maxMana>=0 && regen>=0)
        require(hp in 0..maxHp && mana in 0..maxMana && shield in 0..maxHp && boost in 0..100)
    }
    fun recover()=copy(mana=(mana+regen).coerceAtMost(maxMana))
    fun heal(amount:Int)=copy(hp=(hp+amount).coerceAtMost(maxHp))
    fun defend(amount:Int)=copy(shield=(shield+amount).coerceAtMost(maxHp))
    fun hit(amount:Int):Combatant {
        require(amount>=0)
        val absorbed=minOf(shield,amount)
        return copy(shield=shield-absorbed,hp=(hp-(amount-absorbed)).coerceAtLeast(0))
    }
}
data class EnemyMove(val name:String,val damage:Int,val mana:Int)
enum class BattleOutcome { ACTIVE, VICTORY, DEFEAT }
data class BattleState(
    val mage:Combatant=Combatant("Твой маг",112,112,32,32,13),
    val enemy:Combatant=Combatant("Дракон",145,145,26,26,11),
    val turn:Int=1,
    val log:List<String> = listOf("Дуэль началась. Начерти руны и создай заклинание.")
) {
    val outcome get()=when {
        mage.hp==0->BattleOutcome.DEFEAT
        enemy.hp==0->BattleOutcome.VICTORY
        else->BattleOutcome.ACTIVE
    }
    fun forecast(count:Int=4):List<EnemyMove> {
        var mana=enemy.mana
        return List(count.coerceIn(1,8)){i->
            val planned=CombatEngine.moves[(turn-1+i)%CombatEngine.moves.size]
            val move=if(planned.mana<=mana)planned else CombatEngine.moves.last()
            mana=(mana-move.mana+enemy.regen).coerceAtMost(enemy.maxMana)
            move
        }
    }
}
object CombatEngine {
    val moves=listOf(
        EnemyMove("Град углей",14,4),EnemyMove("Огненный шар",16,5),
        EnemyMove("Драконье пламя",27,9),EnemyMove("Волна жара",13,4),
        EnemyMove("Укус",18,0)
    )
    const val CRIT_CHANCE=.08
    fun cast(state:BattleState,combo:RuneCombo,roll:()->Double={Random.nextDouble()}):BattleState? {
        if(state.outcome!=BattleOutcome.ACTIVE || combo.runes.isEmpty() || combo.mana>state.mage.mana)return null
        var mage=state.mage.copy(mana=state.mage.mana-combo.mana)
        var enemy=state.enemy
        var weaken=0
        val events=mutableListOf("Ход ${state.turn} · −${combo.mana} MP")
        fun attack(power:Int,label:String,criticalAllowed:Boolean=true) {
            if(enemy.hp==0)return
            val critical=criticalAllowed && roll()<CRIT_CHANCE
            val damage=((power+mage.boost)*(if(critical)1.5 else 1.0)).roundToInt()
            mage=mage.copy(boost=0)
            val before=enemy
            enemy=enemy.hit(damage)
            events.add("$label: ${before.hp-enemy.hp} урона"+(if(critical)" · КРИТ!" else "")+
                (if(before.shield>enemy.shield)" · щит −${before.shield-enemy.shield}" else ""))
        }
        fun shield(power:Int,label:String) {
            val before=mage.shield;mage=mage.defend(power);events.add("$label: щит +${mage.shield-before}")
        }
        fun heal(power:Int,label:String) {
            val before=mage.hp;mage=mage.heal(power);events.add("$label: HP +${mage.hp-before}")
        }
        fun boost(power:Int,label:String) {
            val before=mage.boost;mage=mage.copy(boost=(mage.boost+power).coerceAtMost(100))
            events.add("$label: усиление +${mage.boost-before}")
        }
        for(r in combo.runes) {
            if(enemy.hp==0)break
            val p=r.effectivePower
            when(r.spell.kind) {
                MagicKind.ATTACK->attack(p,r.spell.name)
                MagicKind.DEFENSE->shield(p,r.spell.name)
                MagicKind.HEAL->heal(p,r.spell.name)
                MagicKind.CONTROL->{weaken=(weaken+p).coerceAtMost(100);events.add("${r.spell.name}: ослабление +$p")}
                MagicKind.BOOST->boost(p,r.spell.name)
            }
        }
        val factor=combo.runes.map { RuneRecognizer.multiplier(it.accuracy) }.average()
        fun scaled(n:Int)=(n*factor).roundToInt()
        if(enemy.hp>0) when(combo.recipe) {
            "Огненный взрыв"->attack(scaled(12),"Комбо: Огненный взрыв",false)
            "Ледяной барьер"->{shield(scaled(10),"Комбо: Ледяной барьер");weaken+=scaled(5)}
            "Пламя хаоса"->{enemy=enemy.copy(shield=0);attack(scaled(20),"Комбо: Пламя хаоса",false)}
            "Благословение"->{heal(scaled(10),"Комбо: Благословение");shield(scaled(8),"Оберег")}
        }
        return finish(state,mage,enemy,weaken,events)
    }
    fun pass(state:BattleState):BattleState? {
        if(state.outcome!=BattleOutcome.ACTIVE)return null
        return finish(state,state.mage,state.enemy,0,mutableListOf("Ход ${state.turn} · пропуск"))
    }
    private fun finish(state:BattleState,initialMage:Combatant,initialEnemy:Combatant,weaken:Int,events:MutableList<String>):BattleState {
        var mage=initialMage;var enemy=initialEnemy
        if(enemy.hp==0) {
            events.add("Победа! ${enemy.name} повержен.")
            return state.copy(mage=mage,enemy=enemy,log=(state.log+events).takeLast(80))
        }
        val move=state.forecast(1).first()
        enemy=enemy.copy(mana=enemy.mana-move.mana)
        val damage=(move.damage-weaken).coerceAtLeast(0)
        val before=mage
        mage=mage.hit(damage)
        events.add("${enemy.name} · ${move.name}: ${before.hp-mage.hp} урона"+
            (if(before.shield>mage.shield)" · щит −${before.shield-mage.shield}" else "")+
            (if(weaken>0)" · ослаблено на ${minOf(move.damage,weaken)}" else ""))
        if(mage.hp==0) {
            events.add("Поражение. Попробуй новую тактику.")
            return state.copy(mage=mage,enemy=enemy,log=(state.log+events).takeLast(80))
        }
        val oldMana=mage.mana
        mage=mage.recover();enemy=enemy.recover()
        events.add("Восстановление маны: +${mage.mana-oldMana}")
        return state.copy(mage=mage,enemy=enemy,turn=state.turn+1,log=(state.log+events).takeLast(80))
    }
}
