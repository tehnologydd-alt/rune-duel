package com.tehnologydd.runeduel.domain

enum class GearSlot { STAFF, GLOVES }
data class GearItem(val id:String,val name:String,val slot:GearSlot,val price:Int,val level:Int,
    val hp:Int=0,val mana:Int=0,val regen:Int=0,val attack:Int=0,val defense:Int=0,val heal:Int=0)
object GearCatalog {
    val all=listOf(
        GearItem("staff_ice","Ледяной посох",GearSlot.STAFF,0,1),
        GearItem("staff_fire","Огненный посох",GearSlot.STAFF,80,2,attack=3),
        GearItem("staff_amethyst","Аметистовый посох",GearSlot.STAFF,140,3,mana=5,regen=2),
        GearItem("staff_nature","Посох природы",GearSlot.STAFF,210,4,hp=12,heal=4),
        GearItem("staff_skull","Посох некроманта",GearSlot.STAFF,320,6,attack=7,mana=4),
        GearItem("cast_hand_basic","Кисти ученика",GearSlot.GLOVES,0,1),
        GearItem("cast_hand_gold","Золотые перчатки",GearSlot.GLOVES,100,2,defense=4),
        GearItem("cast_hand_royal","Королевские перчатки",GearSlot.GLOVES,240,5,hp=16,defense=7,regen=1)
    )
    fun find(id:String)=all.firstOrNull{it.id==id}
    val starter=setOf("staff_ice","cast_hand_basic")
}
data class SpellBonuses(val attack:Int=0,val defense:Int=0,val heal:Int=0)
data class DuelReward(val xp:Int,val gold:Int)
data class MageProgress(val xp:Int=0,val gold:Int=0,val wins:Int=0,val losses:Int=0,
    val owned:Set<String> = GearCatalog.starter,val staff:String="staff_ice",val gloves:String="cast_hand_basic"){
    val level get()=(1..10).last{xp>=Progression.threshold(it)}
    val unlocked get()=RuneCatalog.all.filter{Progression.requiredLevel(it.glyph)<=level}.map{it.glyph}.toSet()
    private val gear get()=listOfNotNull(GearCatalog.find(staff),GearCatalog.find(gloves))
    val maxHp get()=112+(level-1)*5+gear.sumOf{it.hp}
    val maxMana get()=32+(level-1)+gear.sumOf{it.mana}
    val regen get()=13+(level-1)/3+gear.sumOf{it.regen}
    val bonuses get()=SpellBonuses(gear.sumOf{it.attack},gear.sumOf{it.defense},gear.sumOf{it.heal})
    fun newDuel(kind:EnemyKind)=BattleState.newDuel(kind).copy(
        mage=Combatant("Твой маг",maxHp,maxHp,maxMana,maxMana,regen),
        allowedRunes=unlocked,spellBonuses=bonuses)
    fun buy(id:String):MageProgress? {
        val item=GearCatalog.find(id)?:return null
        if(id in owned||level<item.level||gold<item.price)return null
        return copy(gold=gold-item.price,owned=owned+id)
    }
    fun equip(id:String):MageProgress? {
        val item=GearCatalog.find(id)?:return null
        if(id !in owned||level<item.level)return null
        return when(item.slot){GearSlot.STAFF->copy(staff=id);GearSlot.GLOVES->copy(gloves=id)}
    }
    fun settle(kind:EnemyKind,outcome:BattleOutcome):MageProgress {
        if(outcome==BattleOutcome.ACTIVE)return this
        val reward=Progression.reward(kind,outcome)
        return copy(xp=(xp.toLong()+reward.xp).coerceAtMost(1_000_000L).toInt(),
            gold=(gold.toLong()+reward.gold).coerceAtMost(1_000_000L).toInt(),
            wins=wins+if(outcome==BattleOutcome.VICTORY)1 else 0,
            losses=losses+if(outcome==BattleOutcome.DEFEAT)1 else 0)
    }
}
object Progression {
    fun threshold(level:Int):Int {val n=(level.coerceIn(1,10)-1);return 50*n*(n+1)}
    private val tiers=listOf("ᚠᚢᚦᚨᚲᛉᛚᛁ","ᚱᛒ","ᚷᛇ","ᚹᛊ","ᚺᛏ","ᚾᛃ","ᛈᛖ","ᛗᛞ","ᛜᛟ")
    fun requiredLevel(glyph:String)=tiers.indexOfFirst{glyph in it}.let{if(it<0)10 else it+1}
    fun reward(kind:EnemyKind,outcome:BattleOutcome):DuelReward {
        if(outcome!=BattleOutcome.VICTORY)return DuelReward(0,0)
        return when(kind){EnemyKind.DRAGON->DuelReward(100,45);EnemyKind.GUARDIAN->DuelReward(110,50);EnemyKind.WITCH->DuelReward(120,55)}
    }
}
