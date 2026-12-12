package com.tehnologydd.runeduel.domain
import org.junit.Assert.*
import org.junit.Test

class ProgressionTest {
    @Test fun unlocksCoverAllRunes(){
        assertEquals(8,MageProgress().unlocked.size)
        assertEquals(10,MageProgress(xp=100).unlocked.size)
        assertEquals(24,MageProgress(xp=Progression.threshold(9)).unlocked.size)
        assertTrue(RuneCatalog.all.all{Progression.requiredLevel(it.glyph) in 1..9})
    }
    @Test fun victoryRewardAndLoss(){
        val p=MageProgress().settle(EnemyKind.DRAGON,BattleOutcome.VICTORY)
        assertEquals(2,p.level)
        assertEquals(45,p.gold)
        assertEquals(1,p.wins)
        val q=p.settle(EnemyKind.WITCH,BattleOutcome.DEFEAT)
        assertEquals(p.xp,q.xp);assertEquals(p.gold,q.gold);assertEquals(1,q.losses)
        assertEquals(q,q.settle(EnemyKind.WITCH,BattleOutcome.ACTIVE))
    }
    @Test fun shopRequiresGoldAndLevelAndOwnership(){
        assertNull(MageProgress(gold=1000).buy("staff_fire"))
        assertNull(MageProgress(xp=100).buy("staff_fire"))
        val p=MageProgress(xp=100,gold=100).buy("staff_fire")!!
        assertEquals(20,p.gold);assertNull(p.buy("staff_fire"))
        assertNull(p.equip("staff_skull"))
        val q=p.equip("staff_fire")!!
        assertEquals(3,q.bonuses.attack)
        val b=q.newDuel(EnemyKind.DRAGON)
        assertEquals(117,b.mage.maxHp)
        val cast=CombatEngine.cast(b,RuneCombo(listOf(ChargedRune("ᚠ",70))),{1.0})!!
        assertEquals(122,cast.enemy.hp)
    }
    @Test fun lockedRuneCannotBeCastEvenFromMemory(){
        val b=MageProgress().newDuel(EnemyKind.DRAGON)
        assertNull(CombatEngine.cast(b,RuneCombo(listOf(ChargedRune("ᛟ",100)))))
        assertNotNull(CombatEngine.cast(b,RuneCombo(listOf(ChargedRune("ᚠ",70))),{1.0}))
    }
}
