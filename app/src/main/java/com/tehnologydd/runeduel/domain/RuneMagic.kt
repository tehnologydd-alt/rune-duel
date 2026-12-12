package com.tehnologydd.runeduel.domain

import kotlin.math.*

data class RunePoint(val x: Double, val y: Double)
typealias RuneDrawing = List<List<RunePoint>>
enum class MagicKind { ATTACK, DEFENSE, HEAL, CONTROL, BOOST }
data class RuneSpell(val glyph: String, val name: String, val description: String,
    val kind: MagicKind, val mana: Int, val power: Int, val drawing: RuneDrawing)

object RuneCatalog {
    // Hand-authored geometric templates. Coordinates are in a square, y grows downward.
    private fun shape(vararg lines: String): RuneDrawing = lines.map { line ->
        line.split(" ").map { pair -> val (x,y)=pair.split(","); RunePoint(x.toDouble(),y.toDouble()) }
    }
    private fun r(g:String,n:String,d:String,k:MagicKind,m:Int,p:Int,vararg lines:String)=
        RuneSpell(g,n,d,k,m,p,shape(*lines))
    private val A=MagicKind.ATTACK; private val D=MagicKind.DEFENSE
    private val H=MagicKind.HEAL; private val C=MagicKind.CONTROL; private val B=MagicKind.BOOST
    val all = listOf(
        r("ᚠ","Феху","Огненный импульс",A,4,20,"1,0 1,6","1,2 4,0","1,4 4,2"),
        r("ᚢ","Уруз","Первобытная сила",B,3,12,"1,6 1,0 4,2 4,6"),
        r("ᚦ","Турисаз","Шип великана",A,5,23,"1,0 1,6","1,1 4,3 1,5"),
        r("ᚨ","Ансуз","Голос ветра",C,3,9,"1,0 1,6","1,0 4,2","1,2 4,4"),
        r("ᚱ","Райдо","Рывок",B,4,14,"1,0 1,6","1,0 4,2 1,3 4,6"),
        r("ᚲ","Кеназ","Пламя факела",A,3,14,"4,0 1,3 4,6"),
        r("ᚷ","Гебо","Равновесие",B,4,10,"1,0 5,6","5,0 1,6"),
        r("ᚹ","Вуньо","Благословение",B,3,10,"1,0 1,6","1,0 4,2 1,3"),
        r("ᚺ","Хагалаз","Разрушение",C,5,16,"1,0 1,6","4,0 4,6","1,1 4,4"),
        r("ᚾ","Наутиз","Оковы",C,3,10,"3,0 3,6","0,2 6,4"),
        r("ᛁ","Иса","Ледяная магия",C,3,8,"3,0 3,6"),
        r("ᛃ","Йера","Цикл жизни",H,4,15,"2,0 0,2 2,4","4,2 6,4 4,6"),
        r("ᛇ","Эйваз","Защита древа",D,4,17,"1,2 3,0 3,6 5,4"),
        r("ᛈ","Перт","Скрытая судьба",B,5,15,"1,0 1,6","4,0 2,2 1,2","4,6 2,4 1,4"),
        r("ᛉ","Альгиз","Магический щит",D,4,20,"3,0 3,6","0,0 3,3 6,0"),
        r("ᛊ","Соулу","Солнечная молния",A,5,25,"5,0 1,2 5,4 1,6"),
        r("ᛏ","Тейваз","Копьё воина",A,4,19,"3,0 3,6","0,3 3,0 6,3"),
        r("ᛒ","Беркана","Восстановление",H,5,22,"1,0 1,6","1,0 4,1.5 1,3 4,4.5 1,6"),
        r("ᛖ","Эваз","Союз",B,4,13,"0,6 0,0 3,3 6,0 6,6"),
        r("ᛗ","Манназ","Ясность разума",B,4,12,"0,6 0,0 6,4","6,6 6,0 0,4"),
        r("ᛚ","Лагуз","Водный поток",H,3,12,"1,6 1,0 4,2"),
        r("ᛜ","Ингуз","Семя силы",B,5,18,"3,0 6,3 3,6 0,3 3,0"),
        r("ᛞ","Дагаз","Рассвет",D,5,23,"0,0 0,6 6,0 6,6 0,0"),
        r("ᛟ","Отала","Родовой оберег",D,5,25,"3,0 6,3 0,6","3,0 0,3 6,6")
    )
    fun get(glyph:String)=all.first { it.glyph==glyph }
}

data class RuneMatch(val rune: RuneSpell, val accuracy:Int, val accepted:Boolean, val margin:Int)
object RuneRecognizer {
    private data class Cloud(val points: List<RunePoint>,val length:Double)
    private fun distance(a:RunePoint,b:RunePoint)=hypot(a.x-b.x,a.y-b.y)
    private fun cloud(drawing:RuneDrawing):Cloud? {
        val lines=drawing.filter { it.size>=2 }
        val points=lines.flatten()
        if(points.isEmpty() || points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        val minX=points.minOf{it.x};val minY=points.minOf{it.y}
        val width=points.maxOf{it.x}-minX;val height=points.maxOf{it.y}-minY
        val scale=max(width,height)
        if(scale<1e-6) return null
        fun norm(p:RunePoint)=RunePoint((p.x-minX-width/2)/scale,(p.y-minY-height/2)/scale)
        val samples=mutableListOf<RunePoint>();var length=0.0
        for(line in lines) for((a,b) in line.zipWithNext()) {
            val p=norm(a);val q=norm(b);val d=distance(p,q)
            if(d<1e-8)continue
            length+=d
            val count=ceil(d/.035).toInt().coerceAtLeast(1)
            for(i in 0..count) {
                val t=i.toDouble()/count
                samples.add(RunePoint(p.x+(q.x-p.x)*t,p.y+(q.y-p.y)*t))
            }
        }
        return if(samples.size<2) null else Cloud(samples,length)
    }
    private val templates by lazy { RuneCatalog.all.associateWith { cloud(it.drawing)!! } }
    private fun score(a:Cloud,b:Cloud):Int {
        fun directed(x:List<RunePoint>,y:List<RunePoint>)=x.sumOf { p-> y.minOf { distance(p,it) } }/x.size
        val error=(directed(a.points,b.points)+directed(b.points,a.points))/2
        val lengthError=abs(a.length-b.length)/max(a.length,b.length)
        return (100-360*error-20*lengthError).roundToInt().coerceIn(0,100)
    }
    fun recognize(drawing:RuneDrawing, expected:String?=null):RuneMatch? {
        val a=cloud(drawing)?:return null
        val ranked=templates.map { (r,b)->r to score(a,b) }.sortedByDescending{it.second}
        val candidate=if(expected==null) ranked.first() else ranked.firstOrNull { it.first.glyph==expected }?:return null
        val other=ranked.first { it.first.glyph!=candidate.first.glyph }.second
        val margin=candidate.second-other
        // Chosen-rune practice is more forgiving, but a clearly different rune is rejected.
        val accepted=candidate.second>=40 && if(expected==null) margin>=5 else margin>=-5
        return RuneMatch(candidate.first,candidate.second,accepted,margin)
    }
    fun multiplier(accuracy:Int):Double=when {
        accuracy>=95->1.25
        accuracy>=80->1.10
        accuracy>=60->1.0
        accuracy>=40->.75
        else->0.0
    }
}

data class ChargedRune(val glyph:String,val accuracy:Int) {
    init { require(accuracy in 40..100); RuneCatalog.get(glyph) }
    val spell get()=RuneCatalog.get(glyph)
    val effectivePower get()=(spell.power*RuneRecognizer.multiplier(accuracy)).roundToInt()
}
data class RuneCombo(val runes:List<ChargedRune> = emptyList()) {
    init { require(runes.size<=DuelRules.MAX_COMBO_RUNES) }
    val mana get()=runes.sumOf{it.spell.mana}
    fun add(match:RuneMatch,availableMana:Int):RuneCombo? {
        if(!match.accepted || runes.size>=DuelRules.MAX_COMBO_RUNES || mana+match.rune.mana>availableMana)return null
        return RuneCombo(runes+ChargedRune(match.rune.glyph,match.accuracy))
    }
    fun removeLast()=RuneCombo(runes.dropLast(1))
    val recipe get()=when(runes.map{it.glyph}) {
        listOf("ᚠ","ᚢ")->"Огненный взрыв"
        listOf("ᛉ","ᛁ")->"Ледяной барьер"
        listOf("ᚠ","ᚢ","ᚺ")->"Пламя хаоса"
        listOf("ᛒ","ᛉ","ᚹ")->"Благословение"
        else->null
    }
}
