package com.tehnologydd.spaceduel;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

final class DuelHud extends View {
    interface Actions {void play(boolean pass);void restart();}
    private final Paint p=new Paint(3);private final SpaceRenderer renderer;private final Actions actions;
    private Duel duel;boolean busy=false;String action="Выберите оружие";
    private boolean arsenal=false,menu=false,journal=false;
    private float scale=1,H;
    private final int ink=Color.rgb(5,17,32),blue=0xff49cfff,orange=0xffff9654,white=0xffdef5ff;
    DuelHud(Context ctx,Duel d,SpaceRenderer r,Actions a){super(ctx);duel=d;renderer=r;actions=a;setLayerType(View.LAYER_TYPE_HARDWARE,null);}
    void setDuel(Duel d){duel=d;arsenal=menu=journal=false;action="Выберите оружие";}
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.FILL);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));c.drawText(s,x,y,p);
    }
    private void center(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));text(c,s,x-p.measureText(s)/2,y,size,color,bold);
    }
    private void rect(Canvas c,float l,float t,float r,float b,int color){p.setColor(color);p.setStyle(Paint.Style.FILL);p.setShader(null);c.drawRect(l,t,r,b,p);}
    private Path panel(float l,float t,float r,float b,float k){
        Path a=new Path();a.moveTo(l+k,t);a.lineTo(r-k,t);a.lineTo(r,t+k);a.lineTo(r,b-k);a.lineTo(r-k,b);a.lineTo(l+k,b);a.lineTo(l,b-k);a.lineTo(l,t+k);a.close();return a;
    }
    private void plate(Canvas c,float l,float t,float r,float b,int color,int border){
        Path a=panel(l,t,r,b,8);p.setShader(new LinearGradient(l,t,l,b,new int[]{color,ink},null,Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);c.drawPath(a,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.4f);p.setColor((border&0x00ffffff)|0x20000000);c.drawPath(a,p);p.setStrokeWidth(1.1f);p.setColor(border);c.drawPath(a,p);p.setStyle(Paint.Style.FILL);
    }
    private void bar(Canvas c,float x,float y,float w,float amount,int color){rect(c,x,y,x+w,y+5,0xff24364b);rect(c,x,y,x+w*Math.max(0,Math.min(1,amount)),y+5,color);rect(c,x,y,x+w*Math.max(0,Math.min(1,amount)),y+1,0x90ffffff);}
    private void status(Canvas c,Duel.Ship s,boolean own,float x){
        int edge=own?blue:orange;plate(c,x,59,x+166,147,0xed10293c,edge);
        text(c,own?"Твой корабль":"Противник",x+9,75,12,white,true);
        text(c,"Щит  "+s.shield+"/"+s.maxShield,x+9,89,10,white,false);bar(c,x+9,93,148,(float)s.shield/s.maxShield,blue);
        text(c,"Корпус  "+s.hull+"/"+s.maxHull,x+9,108,10,white,false);bar(c,x+9,112,148,(float)s.hull/s.maxHull,0xff52da84);
        text(c,"Энергия  "+s.energy+"/32 EN",x+9,127,10,white,false);bar(c,x+9,132,148,s.energy/32f,own?blue:orange);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);scale=getWidth()/360f;H=getHeight()/scale;c.save();c.scale(scale,scale);
        plate(c,6,6,354,50,0xe711263f,blue);
        plate(c,10,12,44,43,0xff16344b,blue);center(c,"≡",27,36,23,white,true);
        center(c,"КОСМИЧЕСКАЯ",180,24,14,white,true);center(c,"ДУЭЛЬ",180,43,19,blue,true);
        plate(c,314,12,350,43,0xff16344b,blue);center(c,"↻",332,35,20,white,true);
        status(c,duel.player,true,8);status(c,duel.enemy,false,186);
        float bottom=H-154,cy=(147+bottom-55)/2;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.8f);p.setColor(0x9054d7ff);c.drawCircle(180,cy,72,p);c.drawCircle(180,cy,68,p);
        p.setColor(0xcfff8153);p.setStrokeWidth(2);for(int sx:new int[]{-1,1})for(int sy:new int[]{-1,1}){float x=180+sx*91,y=cy+sy*52;c.drawLine(x,y,x-sx*15,y,p);c.drawLine(x,y,x,y-sy*14,p);}p.setStyle(Paint.Style.FILL);
        text(c,"ДАЛЬНОСТЬ",10,cy-69,9,blue,true);for(int i=0;i<5;i++){rect(c,11,cy-54+i*24,21,cy-53+i*24,0x9054d7ff);text(c,String.format(java.util.Locale.US,"%.1f км",3f-i*.5f),25,cy-51+i*24,8,white,false);}
        text(c,"1.7 км",13,cy+70,12,blue,true);
        p.setStyle(Paint.Style.STROKE);p.setColor(0x9066dfff);p.setStrokeWidth(1);c.drawCircle(318,bottom-87,27,p);c.drawCircle(318,bottom-87,15,p);c.drawLine(291,bottom-87,345,bottom-87,p);c.drawLine(318,bottom-114,318,bottom-60,p);p.setStyle(Paint.Style.FILL);
        center(c,"▲",318,bottom-87,11,orange,true);center(c,"▲",318,bottom-70,11,blue,true);
        if(!renderer.externalView){
            Path cockpit=new Path();cockpit.moveTo(0,bottom-55);cockpit.lineTo(45,bottom-82);cockpit.lineTo(108,bottom-65);cockpit.lineTo(252,bottom-65);cockpit.lineTo(315,bottom-82);cockpit.lineTo(360,bottom-55);cockpit.lineTo(360,bottom+1);cockpit.lineTo(0,bottom+1);cockpit.close();
            p.setShader(new LinearGradient(0,bottom-82,0,bottom,new int[]{0xff314458,0xff101a28,0xff060c17},null,Shader.TileMode.CLAMP));c.drawPath(cockpit,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0xff50718c);c.drawPath(cockpit,p);p.setStyle(Paint.Style.FILL);
            for(int side:new int[]{-1,1}){float x=180+side*168;rect(c,x-7,bottom-70,x+7,bottom-66,orange);}
            plate(c,11,bottom-52,106,bottom-12,0xff103949,0xff226f91);
            plate(c,112,bottom-61,248,bottom-12,0xff104059,blue);
            plate(c,254,bottom-52,349,bottom-12,0xff103949,0xff226f91);
                        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.65f);p.setColor(0x9946c8ff);
            c.drawCircle(58,bottom-32,14,p);c.drawCircle(58,bottom-32,8,p);c.drawLine(44,bottom-32,72,bottom-32,p);c.drawLine(58,bottom-46,58,bottom-18,p);
            Path outline=new Path();outline.moveTo(180,bottom-55);outline.lineTo(188,bottom-39);outline.lineTo(222,bottom-25);outline.lineTo(189,bottom-29);outline.lineTo(184,bottom-17);outline.lineTo(176,bottom-17);outline.lineTo(171,bottom-29);outline.lineTo(138,bottom-25);outline.lineTo(172,bottom-39);outline.close();c.drawPath(outline,p);
            p.setStyle(Paint.Style.FILL);rect(c,60,bottom-38,63,bottom-35,orange);
            for(int i=0;i<7;i++)rect(c,267+i*10,bottom-18-(i%4+1)*5,273+i*10,bottom-18,0xff36a9cf);
        }
        plate(c,48,bottom-29,312,bottom-1,0xe817304c,blue);
        center(c,"Ход "+duel.turn+" · "+action,180,bottom-11,11,white,true);
        plate(c,6,bottom+4,354,H-57,0xf2112039,blue);
        text(c,"КОМБО "+duel.combo.size()+"/9",16,bottom+23,14,white,true);
        text(c,duel.cost()+"/"+duel.player.energy+" EN",263,bottom+23,13,blue,true);
        for(int i=0;i<9;i++){float x=13+i*37.2f;boolean filled=i<duel.combo.size();plate(c,x,bottom+36,x+34,bottom+75,filled?0xff164d6d:0xff10263c,filled?blue:0xff456a88);
            center(c,filled?shortName(duel.combo.get(i)):String.valueOf(i+1),x+17,bottom+59,filled?9:13,white,true);}
        button(c,7,H-50,113,H-9,arsenal?"Закрыть":"Оружие ↑",blue);
        button(c,120,H-50,240,H-9,busy?"Выполняется":"Сыграть комбо",0xffbe83ff);
        button(c,247,H-50,353,H-9,"Пропуск",0xff779ebd);
        if(arsenal){
            float top=bottom-205;plate(c,7,top,353,bottom-33,0xff112a43,blue);
            text(c,"БОЕВЫЕ СИСТЕМЫ",17,top+18,12,white,true);
            Duel.Weapon[] all=Duel.Weapon.values();
            for(int i=0;i<all.length;i++){float x=14+(i%2)*167,y=top+25+(i/2)*35;boolean ok=!busy&&duel.cost()+all[i].cost<=duel.player.energy;
                plate(c,x,y,x+160,y+31,ok?0xff15445d:0xff1b2534,ok?blue:0xff466071);
                text(c,all[i].label,x+7,y+14,11,white,true);text(c,all[i].cost+" EN",x+112,y+25,9,blue,false);}
        }
        if(menu||journal){rect(c,0,0,360,H,0xb9000710);plate(c,16,165,344,Math.min(H-65,430),0xff132940,blue);
            center(c,journal?"ЖУРНАЛ БОЯ":"УПРАВЛЕНИЕ",180,188,16,white,true);
            if(journal){int start=Math.max(0,duel.journal.size()-9);for(int i=start;i<duel.journal.size();i++)text(c,duel.journal.get(i),27,214+(i-start)*20,11,white,false);}
            else{button(c,32,207,328,245,renderer.externalView?"Вид из кабины":"Внешняя камера",blue);button(c,32,253,328,291,"Журнал боя",blue);button(c,32,299,328,337,"Новый бой",orange);}
            button(c,32,Math.min(H-110,382),328,Math.min(H-72,420),"Закрыть",blue);
        }
        c.restore();
    }
    private String shortName(Duel.Weapon w){return switch(w){case LASER->"ЛАЗ";case MISSILE->"РКТ";case PLASMA->"ПЛЗ";case SHIELD->"ЩИТ";case REPAIR->"РЕМ";case EMP->"ЭМИ";case BOOST->"УСК";case RAIL->"РЛС";};}
    private void button(Canvas c,float l,float t,float r,float b,String s,int color){plate(c,l,t,r,b,0xff18344f,color);center(c,s,(l+r)/2,(t+b)/2+4,11,white,true);}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getAction()!=MotionEvent.ACTION_UP)return true;
        float x=e.getX()/scale,y=e.getY()/scale,bt=H-154;
        if(menu||journal){
            if(y>=Math.min(H-110,382)){menu=journal=false;}
            else if(menu&&y>=207&&y<=245){renderer.externalView=!renderer.externalView;menu=false;}
            else if(menu&&y>=253&&y<=291){menu=false;journal=true;}
            else if(menu&&y>=299&&y<=337){actions.restart();}
        }else if(y<50&&x<50){menu=true;}
        else if(y<50&&x>310){renderer.externalView=!renderer.externalView;}
        else if(y>=H-52){if(x<117)arsenal=!arsenal;else if(x<243){arsenal=false;actions.play(false);}else{arsenal=false;actions.play(true);}}
        else if(!busy&&arsenal&&y>=bt-180&&y<bt-40){
            int row=(int)((y-(bt-180))/35),col=x<180?0:1,idx=row*2+col;
            if(idx>=0&&idx<Duel.Weapon.values().length)duel.add(Duel.Weapon.values()[idx]);
        }else if(!busy&&y>=bt+36&&y<=bt+75){duel.remove((int)((x-13)/37.2f));}
        else if(duel.finished()){menu=true;}
        invalidate();return true;
    }
}