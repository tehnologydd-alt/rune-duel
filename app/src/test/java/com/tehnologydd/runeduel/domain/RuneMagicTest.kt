package com.tehnologydd.runeduel.domain
import org.junit.Assert.*
import org.junit.Test

class RuneMagicTest {
    @Test fun everyTemplateRecognizesItself() {
        assertEquals(24,RuneCatalog.all.size)
        assertEquals(24,RuneCatalog.all.map{it.glyph}.toSet().size)
        RuneCatalog.all.forEach { r->
            val match=RuneRecognizer.recognize(r.drawing,r.glyph)!!
            assertEquals(r.glyph,match.rune.glyph)
            assertEquals(100,match.accuracy)
            assertTrue(r.name,match.accepted)
        }
    }
    @Test fun orderDirectionSizeAndPositionDoNotMatter() {
        val r=RuneCatalog.get("ᚠ")
        val transformed=r.drawing.reversed().map{line->line.reversed().map{RunePoint(it.x*2+15,it.y*2-9)}}
        val m=RuneRecognizer.recognize(transformed,r.glyph)!!
        assertTrue(m.accepted);assertTrue(m.accuracy>=95)
    }
    @Test fun distinctRuneRejectedInPractice() {
        val m=RuneRecognizer.recognize(RuneCatalog.get("ᛁ").drawing,"ᚠ")!!
        assertFalse(m.accepted)
    }
    @Test fun emptyAndDotRejected() {
        assertNull(RuneRecognizer.recognize(emptyList()))
        assertNull(RuneRecognizer.recognize(listOf(listOf(RunePoint(0.0,0.0),RunePoint(0.0,0.0)))))
    }
    @Test fun comboLimitsAndRecipe() {
        fun match(g:String)=RuneRecognizer.recognize(RuneCatalog.get(g).drawing,g)!!
        val first=RuneCombo().add(match("ᚠ"),32)!!
        assertEquals(4,first.mana);assertNull(first.add(match("ᚢ"),6))
        assertEquals("Огненный взрыв",first.add(match("ᚢ"),32)!!.recipe)
        var combo=RuneCombo()
        repeat(9){combo=combo.add(match("ᛁ"),100)!!}
        assertNull(combo.add(match("ᛁ"),100))
        assertEquals(8,combo.removeLast().runes.size)
    }
    @Test fun accuracyBands() {
        assertEquals(1.25,RuneRecognizer.multiplier(95),0.0)
        assertEquals(1.10,RuneRecognizer.multiplier(80),0.0)
        assertEquals(1.0,RuneRecognizer.multiplier(60),0.0)
        assertEquals(.75,RuneRecognizer.multiplier(40),0.0)
        assertEquals(0.0,RuneRecognizer.multiplier(39),0.0)
    }
}
