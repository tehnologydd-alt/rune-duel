package com.tehnologydd.spaceduel;
import android.graphics.*;
import java.util.Random;

/** Original grayscale armor texture, shared by ship and cockpit materials. */
final class SurfaceArt {
    static Bitmap metal(){
        Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Random random=new Random(83019);
        c.drawColor(0xff303740);
        for(int row=0;row<4;row++)for(int col=-1;col<5;col++){
            int x=col*128+(row%2)*64,y=row*128,g=160+random.nextInt(34);
            p.setShader(new LinearGradient(x,y,x+128,y+128,new int[]{Color.rgb(g+35,g+35,g+35),Color.rgb(g,g,g),Color.rgb(g-35,g-35,g-35)},null,Shader.TileMode.CLAMP));
            c.drawRect(x+3,y+3,x+125,y+125,p);p.setShader(null);
            p.setColor(0xffe1e5eb);c.drawRect(x+4,y+4,x+124,y+6,p);
            p.setColor(0xff747a83);c.drawRect(x+4,y+121,x+124,y+124,p);
            for(int j=0;j<2;j++)for(int k=0;k<2;k++){
                float cx=x+12+104*j,cy=y+12+104*k;
                p.setColor(0xff45494f);c.drawCircle(cx,cy,4,p);
                p.setColor(0xffd1d6dc);c.drawCircle(cx-.8f,cy-.8f,2,p);
                p.setColor(0xff575c65);p.setStrokeWidth(1);c.drawLine(cx-2,cy,cx+2,cy,p);
            }
            if((row+col+1)%3==0){
                p.setColor(0xff747b82);c.drawRect(x+26,y+85,x+77,y+88,p);
                p.setColor(0xffd0d4db);for(int k=0;k<4;k++)c.drawRect(x+26+k*12,y+92,x+34+k*12,y+95,p);
            }
        }
        for(int i=0;i<6500;i++){
            float x=random.nextInt(512),y=random.nextInt(512);p.setColor(random.nextBoolean()?0x20ffffff:0x22000000);
            p.setStrokeWidth(.45f+random.nextFloat());c.drawLine(x,y,x+2+random.nextInt(18),y+random.nextInt(2),p);
        }
        return b;
    }
}