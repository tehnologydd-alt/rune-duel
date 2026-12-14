package com.tehnologydd.spaceduel;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.opengl.GLSurfaceView;
import android.widget.FrameLayout;
import android.view.View;
import java.util.ArrayList;

public final class MainActivity extends Activity {
    private GLSurfaceView gl;
    private SpaceRenderer renderer;
    private DuelHud hud;
    private Duel duel;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean playing=false;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        duel=new Duel();
        renderer=new SpaceRenderer();
        gl=new GLSurfaceView(this);gl.setEGLContextClientVersion(2);gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(renderer);
        hud=new DuelHud(this,duel,renderer,new DuelHud.Actions(){
            @Override public void play(boolean pass){playTurn(pass);}
            @Override public void restart(){handler.removeCallbacksAndMessages(null);duel=new Duel();hud.setDuel(duel);playing=false;hud.busy=false;renderer.clear();hud.invalidate();}
        });
        FrameLayout root=new FrameLayout(this);root.addView(gl);root.addView(hud);setContentView(root);
    }
    private void playTurn(boolean pass){
        if(playing||duel.finished()||(!pass&&duel.combo.isEmpty()))return;
        ArrayList<Duel.Weapon> actions=duel.takeCombo();if(pass)actions.clear();
        playing=true;hud.busy=true;hud.invalidate();run(actions,0,true);
    }
    private void run(java.util.List<Duel.Weapon> list,int i,boolean own){
        if(duel.finished()){finishTurn();return;}
        if(i>=list.size()){if(own)run(duel.enemyPlan(),0,false);else finishTurn();return;}
        Duel.Weapon w=list.get(i);
        renderer.effect(w,own);
        hud.action=(own?"Вы · ":"Враг · ")+w.label;
        hud.invalidate();
        handler.postDelayed(()->{
            duel.execute(w,own);syncVisualState();hud.invalidate();
            handler.postDelayed(()->run(list,i+1,own),420);
        },390);
    }
    private void syncVisualState(){renderer.damage=1f-(float)duel.enemy.hull/duel.enemy.maxHull;renderer.playerDamage=1f-(float)duel.player.hull/duel.player.maxHull;renderer.enemyShield=duel.enemy.shield>0;renderer.playerShield=duel.player.shield>0;}
    private void finishTurn(){duel.next();syncVisualState();playing=false;hud.busy=false;hud.action=duel.finished()?(duel.enemy.hull==0?"ПОБЕДА":"ПОРАЖЕНИЕ"):"Выберите оружие";hud.invalidate();}
    @Override protected void onPause(){super.onPause();gl.onPause();}
    @Override protected void onResume(){super.onResume();if(gl!=null)gl.onResume();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}