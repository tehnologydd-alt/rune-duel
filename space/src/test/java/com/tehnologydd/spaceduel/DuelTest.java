package com.tehnologydd.spaceduel;
import org.junit.Test;
import static org.junit.Assert.*;
public class DuelTest {
 @Test public void energyAndSlots(){Duel d=new Duel();for(int i=0;i<9;i++)assertTrue(d.add(Duel.Weapon.LASER));assertFalse(d.add(Duel.Weapon.LASER));assertEquals(27,d.cost());d.remove(0);assertEquals(24,d.cost());}
 @Test public void shieldAndDamage(){Duel d=new Duel();d.execute(Duel.Weapon.LASER,true);assertEquals(182,d.enemy.shield);assertEquals(1200,d.enemy.hull);assertEquals(29,d.player.energy);}
 @Test public void boostAndRegen(){Duel d=new Duel();d.execute(Duel.Weapon.BOOST,true);d.execute(Duel.Weapon.LASER,true);assertEquals(153,d.enemy.shield);assertFalse(d.player.boosted);d.next();assertEquals(32,d.player.energy);assertEquals(2,d.turn);}
 @Test public void insufficientEnergy(){Duel d=new Duel();d.player.energy=2;assertFalse(d.add(Duel.Weapon.LASER));d.execute(Duel.Weapon.LASER,true);assertEquals(240,d.enemy.shield);}
 @Test public void victory(){Duel d=new Duel();d.enemy.shield=0;d.enemy.hull=30;d.execute(Duel.Weapon.LASER,true);assertTrue(d.finished());assertEquals(0,d.enemy.hull);d.next();assertEquals(1,d.turn);}
}