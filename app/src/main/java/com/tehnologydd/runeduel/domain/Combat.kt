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
enum class EnemyKind(val title:String,val style:String) {
    DRAGON("Дракон","Огненный натиск"), GUARDIAN("Каменный страж","Броня и контратаки"), WITCH("Ледяная ведьма","Контроль и лечение");
    fun fighter()=when(this) {
        DRAGON->Combatant(title,145,145,26,26,11)
        GUARDIAN->Combatant(title,160,160,24,24,8,shield=18)
        WITCH->Combatant(title,120,120,35,35,10)
    }
}
enum class EnemyAction { ATTACK, SHIELD, HEAL, DRAIN }
data class EnemyMove(val name:String,val damage:Int,val mana:Int,val action:EnemyAction=EnemyAction.ATTACK)
enum class EffectKind { FIRE, ICE, LIGHTNING, SHIELD, HEAL, BOOST, CONTROL, STRIKE }
data class BattleEffect(val fromEnemy:Boolean,val toEnemy:Boolean,val kind:EffectKind,val amount:Int,val label:String,val critical:Boolean=false,val shieldBefore:Int?=null,val shieldAfter:Int?=null) {
    val absorbed get()=if(fromEnemy!=toEnemy) ((shieldBefore?:0)-(shieldAfter?:0)).coerceAtLeast(0) else 0
}
enum class BattleOutcome { ACTIVE, VICTORY, DEFEAT }
data class BattleState(
    val mage:Combatant=Combatant("Твой маг",112,112,32,32,13),
    val enemy:Combatant=Combatant("Дракон",145,145,26,26,11),
    val turn:Int=1,
    val log:List<String> = listOf("Дуэль началась. Начерти руны и создай заклинание."),
    val enemyKind:EnemyKind=EnemyKind.DRAGON,
    val effects:List<BattleEffect> = emptyList(),
    val allowedRunes:Set<String>?=null,
    val spellBonuses:SpellBonuses=SpellBonuses()
) {
    val outcome get()=when {
        mage.hp==0->BattleOutcome.DEFEAT
        enemy.hp==0->BattleOutcome.VICTORY
        else->BattleOutcome.ACTIVE
    }
    fun forecast(count:Int=4):List<EnemyMove> {
        var projected=this
        return List(count.coerceIn(1,8)) {
            val move=EnemyTactics.choose(projected)
            val e=projected.enemy.copy(mana=projected.enemy.mana-move.mana)
            val updated=when(move.action) {
                EnemyAction.SHIELD->e.defend(move.damage)
                EnemyAction.HEAL->e.heal(move.damage)
                else->e
            }
            projected=projected.copy(turn=projected.turn+1,enemy=updated.recover())
            move
        }
    }
    companion object {
        fun newDuel(kind:EnemyKind)=BattleState(enemy=kind.fighter(),enemyKind=kind)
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
        if(state.outcome!=BattleOutcome.ACTIVE || combo.runes.isEmpty() || combo.mana>state.mage.mana || combo.runes.any{state.allowedRunes?.contains(it.glyph)==false})return null
        var mage=state.mage.copy(mana=state.mage.mana-combo.mana)
        var enemy=state.enemy
        var weaken=0
        val events=mutableListOf("Ход ${state.turn} · −${combo.mana} MP")
        val effects=mutableListOf<BattleEffect>()
        fun attack(power:Int,label:String,criticalAllowed:Boolean=true,kind:EffectKind=EffectKind.FIRE) {
            if(enemy.hp==0)return
            val critical=criticalAllowed && roll()<CRIT_CHANCE
            val damage=((power+mage.boost)*(if(critical)1.5 else 1.0)).roundToInt()
            mage=mage.copy(boost=0)
            val before=enemy
            enemy=enemy.hit(damage)
            effects.add(BattleEffect(false,true,kind,before.hp-enemy.hp+before.shield-enemy.shield,label,critical,before.shield,enemy.shield))
            events.add("$label: ${before.hp-enemy.hp} урона"+(if(critical)" · КРИТ!" else "")+
                (if(before.shield>enemy.shield)" · щит −${before.shield-enemy.shield}" else ""))
        }
        fun shield(power:Int,label:String) {
            val before=mage.shield;mage=mage.defend(power);events.add("$label: щит +${mage.shield-before}")
            effects.add(BattleEffect(false,false,EffectKind.SHIELD,mage.shield-before,label,shieldBefore=before,shieldAfter=mage.shield))
        }
        fun heal(power:Int,label:String) {
            val before=mage.hp;mage=mage.heal(power);events.add("$label: HP +${mage.hp-before}")
            effects.add(BattleEffect(false,false,EffectKind.HEAL,mage.hp-before,label))
        }
        fun boost(power:Int,label:String) {
            val before=mage.boost;mage=mage.copy(boost=(mage.boost+power).coerceAtMost(100))
            events.add("$label: усиление +${mage.boost-before}")
            effects.add(BattleEffect(false,false,EffectKind.BOOST,mage.boost-before,label))
        }
        // Both sides commit their move from the pre-turn state. Defensive
        // preparation must exist before the incoming player's spell resolves.
        val move=state.forecast(1).first()
        val prepared=move.action==EnemyAction.SHIELD||move.action==EnemyAction.HEAL
        if(prepared)enemy=prepareEnemy(enemy,move,events,effects)
        for(r in combo.runes) {
            if(enemy.hp==0)break
            val p=r.effectivePower
            when(r.spell.kind) {
                MagicKind.ATTACK->attack(p+state.spellBonuses.attack,r.spell.name,kind=if(r.glyph=="ᛊ")EffectKind.LIGHTNING else if(r.glyph=="ᛏ"||r.glyph=="ᚦ")EffectKind.STRIKE else EffectKind.FIRE)
                MagicKind.DEFENSE->shield(p+state.spellBonuses.defense,r.spell.name)
                MagicKind.HEAL->heal(p+state.spellBonuses.heal,r.spell.name)
                MagicKind.CONTROL->{weaken=(weaken+p).coerceAtMost(100);events.add("${r.spell.name}: ослабление +$p");effects.add(BattleEffect(false,true,if(r.glyph=="ᛁ")EffectKind.ICE else EffectKind.CONTROL,p,r.spell.name))}
                MagicKind.BOOST->boost(p,r.spell.name)
            }
        }
        val factor=combo.runes.map { RuneRecognizer.multiplier(it.accuracy) }.average()
        fun scaled(n:Int)=(n*factor).roundToInt()
        if(enemy.hp>0) when(combo.recipe) {
            "Огненный взрыв"->attack(scaled(12),"Комбо: Огненный взрыв",false)
            "Ледяной барьер"->{shield(scaled(10),"Комбо: Ледяной барьер");weaken+=scaled(5)}
            "Пламя хаоса"->{
                val before=enemy.shield
                if(before>0)effects.add(BattleEffect(false,true,EffectKind.CONTROL,before,"Разрушение щита",shieldBefore=before,shieldAfter=0))
                enemy=enemy.copy(shield=0);attack(scaled(20),"Комбо: Пламя хаоса",false)
            }
            "Благословение"->{heal(scaled(10),"Комбо: Благословение");shield(scaled(8),"Оберег")}
        }
        return finish(state,mage,enemy,weaken,events,effects,prepared)
    }
    fun pass(state:BattleState):BattleState? {
        if(state.outcome!=BattleOutcome.ACTIVE)return null
        return finish(state,state.mage,state.enemy,0,mutableListOf("Ход ${state.turn} · пропуск"),mutableListOf())
    }
    private fun prepareEnemy(initial:Combatant,move:EnemyMove,events:MutableList<String>,effects:MutableList<BattleEffect>):Combatant {
        val enemy=initial.copy(mana=initial.mana-move.mana)
        return when(move.action){
            EnemyAction.SHIELD->{
                val next=enemy.defend(move.damage)
                effects.add(BattleEffect(true,true,EffectKind.SHIELD,next.shield-enemy.shield,move.name,shieldBefore=enemy.shield,shieldAfter=next.shield))
                events.add("${enemy.name} · ${move.name}: щит +${next.shield-enemy.shield}")
                next
            }
            EnemyAction.HEAL->{
                val next=enemy.heal(move.damage)
                effects.add(BattleEffect(true,true,EffectKind.HEAL,next.hp-enemy.hp,move.name))
                events.add("${enemy.name} · ${move.name}: HP +${next.hp-enemy.hp}")
                next
            }
            else->initial
        }
    }
    private fun finish(state:BattleState,initialMage:Combatant,initialEnemy:Combatant,weaken:Int,events:MutableList<String>,effects:MutableList<BattleEffect>,prepared:Boolean=false):BattleState {
        var mage=initialMage;var enemy=initialEnemy
        if(enemy.hp==0) {
            events.add("Победа! ${enemy.name} повержен.")
            return state.copy(mage=mage,enemy=enemy,log=(state.log+events).takeLast(80),effects=effects.toList())
        }
        val move=state.forecast(1).first()
        if(!prepared){
        enemy=enemy.copy(mana=enemy.mana-move.mana)
        when(move.action) {
            EnemyAction.SHIELD->{
                val before=enemy.shield;enemy=enemy.defend(move.damage)
                effects.add(BattleEffect(true,true,EffectKind.SHIELD,enemy.shield-before,move.name,shieldBefore=before,shieldAfter=enemy.shield))
                events.add("${enemy.name} · ${move.name}: щит +${enemy.shield-before}")
            }
            EnemyAction.HEAL->{
                val before=enemy.hp;enemy=enemy.heal(move.damage)
                effects.add(BattleEffect(true,true,EffectKind.HEAL,enemy.hp-before,move.name))
                events.add("${enemy.name} · ${move.name}: HP +${enemy.hp-before}")
            }
            EnemyAction.ATTACK,EnemyAction.DRAIN->{
                val damage=(move.damage-weaken).coerceAtLeast(0)
                val before=mage;mage=mage.hit(damage)
                val kind=when(state.enemyKind){EnemyKind.DRAGON->EffectKind.FIRE;EnemyKind.GUARDIAN->EffectKind.STRIKE;EnemyKind.WITCH->EffectKind.ICE}
                effects.add(BattleEffect(true,false,kind,before.hp-mage.hp+before.shield-mage.shield,move.name,shieldBefore=before.shield,shieldAfter=mage.shield))
                if(move.action==EnemyAction.DRAIN&&damage>0) {
                    val drain=minOf(mage.mana,5);mage=mage.copy(mana=mage.mana-drain)
                    events.add("Мана −$drain")
                }
                events.add("${enemy.name} · ${move.name}: ${before.hp-mage.hp} урона"+
                    (if(before.shield>mage.shield)" · щит −${before.shield-mage.shield}" else "")+
                    (if(weaken>0)" · ослаблено на ${minOf(move.damage,weaken)}" else ""))
            }
        }
        }
        if(mage.hp==0) {
            events.add("Поражение. Попробуй новую тактику.")
            return state.copy(mage=mage,enemy=enemy,log=(state.log+events).takeLast(80),effects=effects.toList())
        }
        val oldMana=mage.mana
        mage=mage.recover();enemy=enemy.recover()
        events.add("Восстановление маны: +${mage.mana-oldMana}")
        return state.copy(mage=mage,enemy=enemy,turn=state.turn+1,log=(state.log+events).takeLast(80),effects=effects.toList())
    }
}


/** Replay barrier state at the moment of each animation, rather than showing the end of the turn early. */
object ShieldPlayback {
    fun value(events:List<BattleEffect>,index:Int,phase:Float,toEnemy:Boolean,finalValue:Int):Int {
        if(index !in events.indices)return finalValue
        val relevant=events.filter{it.toEnemy==toEnemy&&it.shieldBefore!=null}
        var value=relevant.firstOrNull()?.shieldBefore?:finalValue
        for(i in 0..index){
            val e=events[i]
            if(e.toEnemy!=toEnemy||e.shieldAfter==null)continue
            val timing=if(e.kind==EffectKind.SHIELD).25f else .59f
            if(i<index||phase>=timing)value=e.shieldAfter
        }
        return value
    }
}
