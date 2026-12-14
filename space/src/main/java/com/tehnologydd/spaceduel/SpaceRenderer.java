package com.tehnologydd.spaceduel;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import java.nio.*;
import java.util.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

final class SpaceRenderer implements GLSurfaceView.Renderer {
    volatile boolean externalView=false;
    volatile float damage=0;
    private volatile Shot shot;
    private static final class Shot {
        final Duel.Weapon type;final boolean own;final long start=SystemClock.uptimeMillis();
        Shot(Duel.Weapon type,boolean own){this.type=type;this.own=own;}
    }
    void effect(Duel.Weapon w,boolean own){shot=new Shot(w,own);}
    void clear(){shot=null;damage=0;}
    private int program,skyProgram,position,normal,mvpLoc,modelLoc,colorLoc,glowLoc;
    private final float[] projection=new float[16],view=new float[16],pv=new float[16],model=new float[16],mvp=new float[16];
    private Mesh box,cylinder,sphere,quad;
    private float aspect=1;
    private final ArrayList<Part> modules=new ArrayList<>();
    private static final class Mesh {
        final FloatBuffer data;final int count;
        Mesh(ArrayList<Float> a){count=a.size()/6;data=ByteBuffer.allocateDirect(a.size()*4).order(ByteOrder.nativeOrder()).asFloatBuffer();for(float f:a)data.put(f);data.position(0);}
    }
    private static final class Part {
        final Mesh mesh;final float x,y,z,sx,sy,sz,rx,ry,rz;final int material;
        Part(Mesh m,float x,float y,float z,float sx,float sy,float sz,float rx,float ry,float rz,int material){mesh=m;this.x=x;this.y=y;this.z=z;this.sx=sx;this.sy=sy;this.sz=sz;this.rx=rx;this.ry=ry;this.rz=rz;this.material=material;}
    }
    private void part(Mesh m,float x,float y,float z,float sx,float sy,float sz,float rx,float ry,float rz,int material){modules.add(new Part(m,x,y,z,sx,sy,sz,rx,ry,rz,material));}
    private static final String V="attribute vec3 aPosition;attribute vec3 aNormal;uniform mat4 uMvp,uModel;varying vec3 vN,vP;void main(){gl_Position=uMvp*vec4(aPosition,1.0);vN=normalize(mat3(uModel)*aNormal);vP=(uModel*vec4(aPosition,1.0)).xyz;}";
    private static final String F="precision mediump float;uniform vec4 uColor;uniform float uGlow;varying vec3 vN,vP;void main(){vec3 n=normalize(vN);vec3 l=normalize(vec3(-0.6,0.8,0.5));float d=max(dot(n,l),0.0);float s=pow(max(dot(n,normalize(vec3(-0.35,0.55,0.8))),0.0),18.0);float edge=pow(1.0-abs(n.z),3.0);float noise=fract(sin(dot(floor(vP*78.0),vec3(12.7,78.2,31.4)))*4375.1);vec3 col=uColor.rgb*(0.30+0.75*d+0.06*noise)+vec3(0.62,0.80,1.0)*s*0.33+vec3(0.08,0.17,0.29)*edge+uColor.rgb*uGlow;gl_FragColor=vec4(col,uColor.a);}";
    private static final String SV="attribute vec3 aPosition;varying vec2 uv;void main(){uv=aPosition.xy;gl_Position=vec4(aPosition.xy,0.999,1.0);}";
    private static final String SF="precision mediump float;varying vec2 uv;float h(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}void main(){vec2 p=uv;float neb=n(p*3.0)*.6+n(p*8.0)*.3+n(p*18.0)*.1;float band=exp(-pow((p.y-p.x*.45-.1)*2.3,2.0));vec3 col=vec3(.012,.023,.062)+vec3(.14,.055,.27)*neb*band+vec3(.025,.13,.25)*pow(neb,3.0);vec2 q=(p+1.0)*vec2(108.0,175.0);vec2 cell=floor(q);float r=h(cell);float star=pow(max(0.0,1.0-length(fract(q)-.5)*2.0),3.0)*step(.965,r);col+=star*vec3(.8,.91,1.0);gl_FragColor=vec4(col,1.0);}";
    private static int shader(int type,String source){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,source);GLES20.glCompileShader(s);int[] ok=new int[1];GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));return s;}
    private static int link(String v,String f){int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,shader(GLES20.GL_VERTEX_SHADER,v));GLES20.glAttachShader(p,shader(GLES20.GL_FRAGMENT_SHADER,f));GLES20.glLinkProgram(p);int[] ok=new int[1];GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetProgramInfoLog(p));return p;}
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        program=link(V,F);skyProgram=link(SV,SF);
        position=GLES20.glGetAttribLocation(program,"aPosition");normal=GLES20.glGetAttribLocation(program,"aNormal");
        mvpLoc=GLES20.glGetUniformLocation(program,"uMvp");modelLoc=GLES20.glGetUniformLocation(program,"uModel");colorLoc=GLES20.glGetUniformLocation(program,"uColor");glowLoc=GLES20.glGetUniformLocation(program,"uGlow");
        box=bevel();cylinder=tube();sphere=ball();quad=screen();
        modules.clear();
        // Armor plates, tapered hull, segmented fuselage and actual engine nozzles.
        part(box,0,0,0,1.35f,.48f,2.70f,0,0,0,0);
        part(box,0,.03f,1.36f,.88f,.37f,1.25f,0,0,0,1);
        part(box,0,.24f,.37f,.65f,.30f,.88f,0,0,0,2);
        part(box,0,-.10f,-.95f,.74f,.42f,1.1f,0,0,0,1);
        for(int s:new int[]{-1,1}){
            part(box,s*.88f,-.01f,-.18f,.89f,.23f,1.35f,0,s*20,0,0);
            part(box,s*1.46f,-.06f,-.38f,.64f,.15f,.94f,0,s*25,0,1);
            part(box,s*.96f,.25f,-.72f,.12f,.57f,.84f,0,s*12,s*-18,1);
            part(box,s*.81f,.01f,.54f,.25f,.28f,.80f,0,0,0,1);
            part(box,s*1.47f,.025f,-.17f,.48f,.12f,.075f,0,s*20,0,3);
            part(box,s*.56f,.23f,.83f,.09f,.075f,.55f,0,0,0,3);
            part(cylinder,s*.58f,-.02f,-1.37f,.39f,.39f,.79f,0,0,0,1);
            part(cylinder,s*.58f,-.02f,-1.78f,.34f,.34f,.11f,0,0,0,3);
            part(box,s*1.02f,.08f,-.82f,.33f,.23f,.38f,0,0,0,4);
            for(int k=0;k<3;k++)part(box,s*.36f,.26f,-.64f+k*.27f,.28f,.08f,.19f,0,0,0,0);
        }
        GLES20.glClearColor(0,0,0,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }
    @Override public void onSurfaceChanged(GL10 unused,int w,int h){GLES20.glViewport(0,0,w,h);aspect=(float)w/Math.max(1,h);Matrix.perspectiveM(projection,0,47,aspect,.1f,160);}
    private static float[] rgb(int c){return new float[]{((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,1};}
    private void draw(Mesh mesh,float[] color,float glow){
        Matrix.multiplyMM(mvp,0,pv,0,model,0);
        GLES20.glUniformMatrix4fv(mvpLoc,1,false,mvp,0);GLES20.glUniformMatrix4fv(modelLoc,1,false,model,0);
        GLES20.glUniform4fv(colorLoc,1,color,0);GLES20.glUniform1f(glowLoc,glow);
        mesh.data.position(0);GLES20.glVertexAttribPointer(position,3,GLES20.GL_FLOAT,false,24,mesh.data);GLES20.glEnableVertexAttribArray(position);
        mesh.data.position(3);GLES20.glVertexAttribPointer(normal,3,GLES20.GL_FLOAT,false,24,mesh.data);GLES20.glEnableVertexAttribArray(normal);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.count);
    }
    private void transform(float[] parent,float x,float y,float z,float sx,float sy,float sz,float rx,float ry,float rz){
        System.arraycopy(parent,0,model,0,16);Matrix.translateM(model,0,x,y,z);
        Matrix.rotateM(model,0,ry,0,1,0);Matrix.rotateM(model,0,rx,1,0,0);Matrix.rotateM(model,0,rz,0,0,1);Matrix.scaleM(model,0,sx,sy,sz);
    }
    private void ship(float x,float y,float z,float heading,boolean enemy,float t,Shot fx,float phase){
        float[] root=new float[16];Matrix.setIdentityM(root,0);Matrix.translateM(root,0,x,y,z);Matrix.rotateM(root,0,heading,0,1,0);
        int[] palette=enemy?new int[]{0x784751,0x342b35,0x342332,0xff4825,0xba6c42}:new int[]{0x6587a6,0x273a54,0x1e91c4,0x20bcff,0xe69536};
        for(Part a:modules){transform(root,a.x,a.y,a.z,a.sx,a.sy,a.sz,a.rx,a.ry,a.rz);draw(a.mesh,rgb(palette[a.material]),a.material==3?1.8f:0);}
        // Independent turret bases and twin cannon barrels.
        boolean firing=fx!=null&&fx.own!=enemy&&phase<1f;
        for(int s:new int[]{-1,1}){
            float[] turret=root.clone();Matrix.translateM(turret,0,s*.70f,.25f,.18f);Matrix.rotateM(turret,0,firing?0:8*s,0,1,0);
            transform(turret,0,.12f,0,.32f,.20f,.32f,0,0,0);draw(cylinder,rgb(palette[1]),0);
            transform(turret,0,.23f,.04f,.40f,.23f,.38f,0,0,0);draw(box,rgb(palette[0]),0);
            for(int k:new int[]{-1,1}){transform(turret,k*.09f,.22f,.30f,.065f,.065f,.60f,0,0,0);draw(cylinder,rgb(palette[1]),0);}
        }
        for(int s:new int[]{-1,1}){
            transform(root,s*.58f,-.02f,-2.0f,.19f,.19f,.45f+.08f*(float)Math.sin(t*6+s),0,0,0);draw(cylinder,rgb(palette[3]),2.4f);
        }
        if(fx!=null&&fx.own!=enemy&&fx.type==Duel.Weapon.SHIELD&&phase<1f){
            GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE);GLES20.glDepthMask(false);
            transform(root,0,0,0,2.05f,.86f,2.65f,0,0,0);float[] col=rgb(palette[3]);col[3]=.14f*(1-phase);draw(sphere,col,1);
            GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
        }
    }
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glUseProgram(skyProgram);int a=GLES20.glGetAttribLocation(skyProgram,"aPosition");quad.data.position(0);GLES20.glVertexAttribPointer(a,3,GLES20.GL_FLOAT,false,24,quad.data);GLES20.glEnableVertexAttribArray(a);GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,quad.count);GLES20.glDisableVertexAttribArray(a);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glUseProgram(program);
        Matrix.setLookAtM(view,0,0,2.5f,12.8f,0,1.0f,0,0,1,0);Matrix.multiplyMM(pv,0,projection,0,view,0);
        float t=(SystemClock.uptimeMillis()%600000)/1000f;Shot fx=shot;float phase=fx==null?1:(SystemClock.uptimeMillis()-fx.start)/850f;if(phase>=1)fx=null;
        float[] id=new float[16];Matrix.setIdentityM(id,0);
        // Planet limb behind the combat scene; modeled sphere, not a flat icon.
        transform(id,-8,-8,-18,10,10,10,0,0,0);draw(sphere,rgb(0x1c4d82),0);
        transform(id,6,7,-25,2.2f,2.2f,2.2f,0,0,0);draw(sphere,rgb(0x46546e),0);
        float hit=fx!=null&&fx.own&&phase>.38f?.08f*(1-phase):0;
        ship(0,1.5f,-2.6f-hit,8+(float)Math.sin(t*.42)*2,true,t,fx,phase);
        if(externalView)ship(-.65f,-2.0f,5.2f,180,false,t,fx,phase);
        if(fx!=null&&fx.type!=Duel.Weapon.SHIELD&&fx.type!=Duel.Weapon.REPAIR&&fx.type!=Duel.Weapon.BOOST){
            float z=fx.own?6-phase*8:-1+phase*8;float y=fx.own?-1.7f+phase*3.1f:1.4f-phase*3.1f;
            int col=fx.type==Duel.Weapon.EMP?0xc479ff:fx.own?0x35d8ff:0xff4b23;
            for(int s:new int[]{-1,1}){transform(id,s*.38f,y,z,.045f,.045f,fx.type==Duel.Weapon.MISSILE?.38f:1.45f,-19,0,0);draw(cylinder,rgb(col),2);}
            if(phase>.44f&&phase<.85f&&fx.own){float k=.16f+(phase-.44f)*.7f;transform(id,0,1.5f,-1.4f,k,k,k,0,0,0);draw(sphere,rgb(0xffa64a),2.5f);}
        }
    }
    private static void vertex(ArrayList<Float> a,float[] p,float[] n){for(float x:p)a.add(x);for(float x:n)a.add(x);}
    private static void tri(ArrayList<Float> a,float[] p,float[] q,float[] r){
        float x=q[0]-p[0],y=q[1]-p[1],z=q[2]-p[2],u=r[0]-p[0],v=r[1]-p[1],w=r[2]-p[2];
        float[] n={y*w-z*v,z*u-x*w,x*v-y*u};float l=(float)Math.sqrt(n[0]*n[0]+n[1]*n[1]+n[2]*n[2]);if(l<1e-8)return;for(int i=0;i<3;i++)n[i]/=l;vertex(a,p,n);vertex(a,q,n);vertex(a,r,n);
    }
    private static Mesh bevel(){
        ArrayList<Float> a=new ArrayList<>();
        float[][] outline={{-.37f,-.5f},{.37f,-.5f},{.5f,-.37f},{.5f,.37f},{.37f,.5f},{-.37f,.5f},{-.5f,.37f},{-.5f,-.37f}};
        float[] z={-.5f,-.38f,.38f,.5f},s={.76f,1,1,.76f};float[][][] p=new float[4][8][3];
        for(int i=0;i<4;i++)for(int j=0;j<8;j++)p[i][j]=new float[]{outline[j][0]*s[i],outline[j][1]*s[i],z[i]};
        for(int i=0;i<3;i++)for(int j=0;j<8;j++){int k=(j+1)%8;tri(a,p[i][j],p[i][k],p[i+1][k]);tri(a,p[i][j],p[i+1][k],p[i+1][j]);}
        for(int j=0;j<8;j++){int k=(j+1)%8;tri(a,new float[]{0,0,z[0]},p[0][k],p[0][j]);tri(a,new float[]{0,0,z[3]},p[3][j],p[3][k]);}
        return new Mesh(a);
    }
    private static Mesh tube(){
        ArrayList<Float> a=new ArrayList<>();
        for(int i=0;i<24;i++){double q=i*Math.PI/12,r=(i+1)*Math.PI/12;float x=(float)Math.cos(q)*.5f,y=(float)Math.sin(q)*.5f,u=(float)Math.cos(r)*.5f,v=(float)Math.sin(r)*.5f;
            float[] b={x,y,-.5f},c={u,v,-.5f},d={u,v,.5f},e={x,y,.5f};tri(a,b,c,d);tri(a,b,d,e);tri(a,new float[]{0,0,-.5f},c,b);tri(a,new float[]{0,0,.5f},e,d);}
        return new Mesh(a);
    }
    private static float[] globe(int i,int j){double a=Math.PI*i/20,b=2*Math.PI*j/32;return new float[]{(float)(Math.sin(a)*Math.cos(b)),(float)Math.cos(a),(float)(Math.sin(a)*Math.sin(b))};}
    private static Mesh ball(){ArrayList<Float> a=new ArrayList<>();for(int i=0;i<20;i++)for(int j=0;j<32;j++){float[] p=globe(i,j),q=globe(i+1,j),r=globe(i+1,j+1),s=globe(i,j+1);tri(a,p,r,q);tri(a,p,s,r);}return new Mesh(a);}
    private static Mesh screen(){ArrayList<Float> a=new ArrayList<>();float[] n={0,0,1};for(float[] p:new float[][]{{-1,-1,0},{1,-1,0},{1,1,0},{-1,-1,0},{1,1,0},{-1,1,0}})vertex(a,p,n);return new Mesh(a);}
}