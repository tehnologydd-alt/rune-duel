package com.tehnologydd.runeduel.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DuelRulesTest {
    @Test fun comboLimitIsNine() = assertEquals(9, DuelRules.MAX_COMBO_RUNES)
    @Test fun spendingManaReducesOnlyMana() {
        val initial = Resources(112, 112, 32, 32)
        assertEquals(Resources(112, 112, 28, 32), initial.spendMana(4))
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsOverspending() { Resources(112, 112, 32, 32).spendMana(33) }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidHealth() { Resources(113, 112, 32, 32) }
}
