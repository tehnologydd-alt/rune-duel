package com.tehnologydd.spaceduel;
import android.graphics.*;

/** Cached cockpit art; the central window is fully transparent. */
final class CockpitArt {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap metal=SurfaceArt.metal();
    private Path path(float...xy){Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);a.close();return a;}
    private void face(Canvas c,int light,int dark,float x,float y,float x2,float y2,float... xy){
        Path a=path(xy);
        p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(x,y,x2,y2,light,dark,Shader.TileMode.CLAMP));c.drawPath(a,p);p.setShader(null);
        BitmapShader tex=new BitmapShader(metal,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        Matrix m=new Matrix();m.setScale(.42f,.42f);tex.setLocalMatrix(m);p.setShader(tex);p.setAlpha(38);c.drawPath(a,p);p.setAlpha(255);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.1f);p.setColor(0xff060b13);c.drawPath(a,p);p.setStyle(Paint.Style.FILL);
    }
    private void line(Canvas c,int color,float width,float...xy){p.setShader(null);p.setColor(color);p.setStrokeWidth(width);p.setStyle(Paint.Style.STROKE);Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);c.drawPath(a,p);p.setStyle(Paint.Style.FILL);}
    private void glow(Canvas c,int color,float...xy){line(c,(color&0xffffff)|0x22000000,8,xy);line(c,(color&0xffffff)|0x66000000,4,xy);line(c,color,1.5f,xy);line(c,0xffe8ffff,.45f,xy);}
    private void bolt(Canvas c,float x,float y){p.setColor(0xff050a12);c.drawCircle(x,y,2.2f,p);p.setColor(0xff8b9eb2);c.drawCircle(x-.45f,y-.45f,1,p);}
    void draw(Canvas c,float h,float bottom){
        float roof=151,deck=bottom-89;
        face(c,0xff465c71,0xff07101c,0,0,0,roof+18,0,0,360,0,360,roof+25,303,roof+8,221,roof+6,201,roof+18,159,roof+18,139,roof+6,57,roof+8,0,roof+25);
        for(int side=0;side<2;side++){
            c.save();if(side==1){c.translate(360,0);c.scale(-1,1);}
            face(c,0xff657a90,0xff101824,0,roof,55,roof+45,15,roof-9,66,roof-2,53,roof+16,0,roof+82,0,roof+44);
            face(c,0xff42596d,0xff090f19,0,roof+50,20,roof+82,0,roof+40,16,roof+61,6,roof+114,0,roof+139);
            glow(c,0xff49cfff,4,roof+59,13,roof+46);
            face(c,0xff3b5065,0xff080e1a,0,deck-65,48,deck,0,deck-119,12,deck-94,51,deck-12,47,deck+16,22,deck+17,0,deck-32);
            face(c,0xff182837,0xff50647a,0,deck-88,33,deck+8,0,deck-94,8,deck-77,37,deck-8,28,deck+8,17,deck+3,0,deck-45);
            glow(c,0xffff8a32,9,deck-69,18,deck-48);glow(c,0xff48ceff,2,deck-92,13,deck-68);
            bolt(c,26,deck-13);bolt(c,38,deck+4);bolt(c,6,roof+81);c.restore();
        }
        face(c,0xff53697d,0xff0b1725,0,roof-2,0,roof+27,64,roof-2,139,roof-2,150,roof+8,210,roof+8,221,roof-2,296,roof-2,280,roof+14,218,roof+17,208,roof+27,152,roof+27,142,roof+17,80,roof+14);
        glow(c,0xff36d8ff,154,roof+13,206,roof+13);glow(c,0xffff8b37,89,roof+6,119,roof+6);glow(c,0xffff8b37,241,roof+6,271,roof+6);
        face(c,0xff52657b,0xff060d18,0,deck-23,0,bottom+65,0,deck+9,46,deck-10,94,deck-4,117,deck-23,243,deck-23,266,deck-4,314,deck-10,360,deck+9,360,h,0,h);
        face(c,0xff22384a,0xff090e17,0,deck,0,bottom+10,0,deck+26,52,deck+8,99,deck+16,118,deck-15,242,deck-15,261,deck+16,308,deck+8,360,deck+26,360,bottom+12,0,bottom+12);
        face(c,0xff627589,0xff0d1a29,120,deck-17,230,deck+64,104,deck+5,120,deck-17,240,deck-17,256,deck+5,246,deck+59,114,deck+59);
        face(c,0xff174560,0xff04121f,120,deck-7,120,deck+43,119,deck-7,241,deck-7,245,deck+43,115,deck+43);
        face(c,0xff39536b,0xff071421,20,deck+15,80,deck+60,20,deck+17,93,deck+10,105,deck+50,23,deck+55);
        face(c,0xff39536b,0xff071421,280,deck+10,310,deck+60,267,deck+10,340,deck+17,337,deck+55,255,deck+50);
        for(int side=0;side<2;side++){
            c.save();if(side==1){c.translate(360,0);c.scale(-1,1);}
            face(c,0xff455b70,0xff101925,0,deck+30,20,deck+66,0,deck+39,17,deck+29,22,deck+51,13,deck+66,0,deck+61);
            glow(c,0xffff8533,3,deck+49,14,deck+43);bolt(c,29,deck+60);bolt(c,100,deck+56);c.restore();
        }
        glow(c,0xff3cdfff,124,deck-8,236,deck-8);glow(c,0xff279acc,118,deck+44,242,deck+44);
        c.save();c.clipPath(path(119,deck-7,241,deck-7,245,deck+43,115,deck+43));
        p.setColor(0x7046d7ff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.55f);
        for(int i=1;i<=4;i++)c.drawArc(180-i*12,deck+42-i*12,180+i*12,deck+42+i*12,180,180,false,p);
        for(int i=0;i<=6;i++){double a=Math.PI*i/6;c.drawLine(180,deck+42,180+48*(float)Math.cos(a),deck+42-48*(float)Math.sin(a),p);}
        p.setStyle(Paint.Style.FILL);p.setColor(0xff79efff);c.drawCircle(180,deck+41,2.1f,p);p.setColor(0xffff9d45);c.drawCircle(196,deck+18,1.7f,p);c.restore();
        line(c,0x603bbce7,.6f,31,deck+22,87,deck+22,94,deck+44,30,deck+48,31,deck+22);
        line(c,0xff55dfff,1,59,deck+21,65,deck+31,82,deck+40,65,deck+37,62,deck+45,56,deck+45,53,deck+37,36,deck+40,53,deck+31,59,deck+21);
        for(int i=0;i<7;i++){int k=(i*5+3)%7;float x=270+i*8;line(c,0x504ab9dc,.5f,x,deck+23,x,deck+47);p.setColor(0xff36c9ff);c.drawRect(x-2,deck+46-3*(k+1),x+2,deck+46,p);}
    }
}