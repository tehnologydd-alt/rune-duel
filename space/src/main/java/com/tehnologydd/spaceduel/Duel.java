package com.tehnologydd.spaceduel;

import java.util.ArrayList;
import java.util.List;

/** Local, deterministic turn rules. No rendering or Android dependencies. */
final class Duel {
    enum Weapon {
        LASER("Лазер",3,58), MISSILE("Ракеты",5,100), PLASMA("Плазма",6,132),
        SHIELD("Щит",4,95), REPAIR("Ремонт",4,80), EMP("ЭМИ",6,35),
        BOOST("Ускорение",3,0), RAIL("Рельсотрон",8,180);
        final String label; final int cost,power;
        Weapon(String label,int cost,int power){this.label=label;this.cost=cost;this.power=power;}
    }
    static final class Ship {
        final int maxHull,maxShield; int hull,shield,energy=32;
        boolean boosted;
        Ship(int hull,int shield){maxHull=this.hull=hull;maxShield=this.shield=shield;}
        int damage(int amount,boolean pierce){
            int absorb=Math.min(shield,pierce?amount/3:amount);
            shield-=absorb;int n=Math.min(hull,amount-absorb);hull-=n;return n;
        }
        void regenerate(){energy=Math.min(32,energy+12);shield=Math.min(maxShield,shield+16);}
    }
    final Ship player=new Ship(1000,280), enemy=new Ship(1200,240);
    final ArrayList<Weapon> combo=new ArrayList<>();
    final ArrayList<String> journal=new ArrayList<>();
    int turn=1;
    int cost(){int n=0;for(Weapon w:combo)n+=w.cost;return n;}
    boolean finished(){return player.hull==0||enemy.hull==0;}
    boolean add(Weapon w){if(finished()||combo.size()>=9||cost()+w.cost>player.energy)return false;combo.add(w);return true;}
    void remove(int i){if(i>=0&&i<combo.size())combo.remove(i);}
    ArrayList<Weapon> takeCombo(){ArrayList<Weapon> out=new ArrayList<>(combo);combo.clear();return out;}
    void execute(Weapon w,boolean own){
        Ship a=own?player:enemy,b=own?enemy:player;
        if(finished()||a.energy<w.cost)return;
        a.energy-=w.cost;int value=w.power;
        String who=own?"Вы: ":"Враг: ";
        switch(w){
            case SHIELD:a.shield=Math.min(a.maxShield,a.shield+value);log(who+"щит +"+value);break;
            case REPAIR:a.hull=Math.min(a.maxHull,a.hull+value);log(who+"ремонт");break;
            case BOOST:a.boosted=true;log(who+"усиление оружия");break;
            case EMP:b.energy=Math.max(0,b.energy-8);b.damage(value,false);log(who+"ЭМИ −8 EN");break;
            default:
                if(a.boosted){value=value*3/2;a.boosted=false;}
                int n=b.damage(value,w==Weapon.RAIL);
                log(who+w.label+" · −"+n+" HP");
        }
    }
    List<Weapon> enemyPlan(){
        ArrayList<Weapon> out=new ArrayList<>();int e=enemy.energy;
        if(enemy.shield<80&&e>=4){out.add(Weapon.SHIELD);e-=4;}
        if(enemy.hull<450&&e>=4){out.add(Weapon.REPAIR);e-=4;}
        Weapon w=turn%3==0?Weapon.MISSILE:turn%3==1?Weapon.LASER:Weapon.PLASMA;
        if(e>=w.cost){out.add(w);e-=w.cost;}
        if(e>=3)out.add(Weapon.LASER);
        return out;
    }
    void next(){if(!finished()){player.regenerate();enemy.regenerate();turn++;}}
    void log(String line){journal.add(line);if(journal.size()>40)journal.remove(0);}
}