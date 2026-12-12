package com.tehnologydd.runeduel.domain

/** Decide from public pre-turn state. The first forecast is exactly the action used this turn. */
object EnemyTactics {
    fun choose(s:BattleState):EnemyMove {
        val e=s.enemy; val m=s.mage
        val fallback=when(s.enemyKind) {
            EnemyKind.DRAGON->EnemyMove("Укус",18,0)
            EnemyKind.GUARDIAN->EnemyMove("Удар кулаком",15,0)
            EnemyKind.WITCH->EnemyMove("Ледяной осколок",12,0)
        }
        val preferred=when(s.enemyKind) {
            EnemyKind.DRAGON->when {
                m.hp<=30->EnemyMove("Драконье пламя",27,9)
                e.hp*100/e.maxHp<=35 && e.shield<12 && s.turn%3==0->EnemyMove("Огненная чешуя",22,6,EnemyAction.SHIELD)
                m.shield>=25->EnemyMove("Драконье пламя",27,9)
                else->CombatEngine.moves[(s.turn-1)%CombatEngine.moves.size]
            }
            EnemyKind.GUARDIAN->when {
                e.shield<12 && s.turn%2==1->EnemyMove("Каменная броня",30,6,EnemyAction.SHIELD)
                m.hp<=24 || m.shield>=20->EnemyMove("Тяжёлый удар",29,8)
                s.turn%3==0->EnemyMove("Каменный обвал",24,7)
                else->EnemyMove("Удар молота",19,4)
            }
            EnemyKind.WITCH->when {
                e.hp*100/e.maxHp<=45 && s.turn%2==0->EnemyMove("Ледяное исцеление",24,8,EnemyAction.HEAL)
                m.mana>=12 && s.turn%3!=0->EnemyMove("Похищение маны",12,5,EnemyAction.DRAIN)
                e.shield<8 && s.turn%3==0->EnemyMove("Морозный купол",18,5,EnemyAction.SHIELD)
                else->EnemyMove("Ледяная буря",23,7)
            }
        }
        return if(preferred.mana<=e.mana)preferred else fallback
    }
}
