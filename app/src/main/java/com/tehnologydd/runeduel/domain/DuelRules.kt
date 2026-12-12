package com.tehnologydd.runeduel.domain

/** Shared limits and validated resource model; combat resolution follows in stage 4. */
object DuelRules {
    const val MAX_COMBO_RUNES = 9
}

data class Resources(val hp: Int, val maxHp: Int, val mana: Int, val maxMana: Int) {
    init {
        require(maxHp > 0 && maxMana >= 0)
        require(hp in 0..maxHp && mana in 0..maxMana)
    }
    fun spendMana(cost: Int): Resources {
        require(cost in 0..mana)
        return copy(mana = mana - cost)
    }
}
