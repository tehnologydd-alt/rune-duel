package com.tehnologydd.spaceduel;

import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.graphics.Bitmap;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import java.nio.*;
import java.util.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

final class SpaceRenderer implements GLSurfaceView.Renderer {
    volatile boolean externalView=false;
    volatile float damage=0,playerDamage=0;
    volatile boolean enemyShield=true,playerShield=true;
    private volatile Shot shot;
    private static final class Shot {
        final Duel.Weapon type;final boolean own;final long start=SystemClock.uptimeMillis();
        Shot(Duel.Weapon type,boolean own){this.type=type;this.own=own;}
    }
    void effect(Duel.Weapon w,boolean own){shot=new Shot(w,own);}
    void clear(){shot=null;damage=playerDamage=0;enemyShield=playerShield=true;}
    private int program,skyProgram,position,normal,mvpLoc,modelLoc,colorLoc,glowLoc,modeLoc,damageLoc,metalLoc,metalTex;
    private final float[] projection=new float[16],view=new float[16],pv=new float[16],model=new float[16],mvp=new float[16];
    private Mesh box,cylinder,sphere,quad,hull,wing,ring;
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
    // Local surface coordinates keep wear and armor seams attached to each
    // moving module. Inverse scale corrects lighting on nonuniform primitives.
    private static final String V="attribute vec3 aPosition;attribute vec3 aNormal;uniform mat4 uMvp,uModel;varying vec3 vN,vP,vLocal,vLocalN;void main(){gl_Position=uMvp*vec4(aPosition,1.0);vec3 x=uModel[0].xyz,y=uModel[1].xyz,z=uModel[2].xyz;vN=normalize(x*aNormal.x/max(dot(x,x),.0001)+y*aNormal.y/max(dot(y,y),.0001)+z*aNormal.z/max(dot(z,z),.0001));vP=(uModel*vec4(aPosition,1.0)).xyz;vLocal=aPosition;vLocalN=aNormal;}";
    private static final String F=
        "precision mediump float;uniform vec4 uColor;uniform float uGlow,uMode,uDamage;uniform sampler2D uMetal;varying vec3 vN,vP,vLocal,vLocalN;"+
        "float hash(vec2 p){p=fract(p*vec2(.1031,.11369));p+=dot(p,p.yx+3.19);return fract(p.x*p.y);}"+
        "float noise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),mix(hash(i+vec2(0.,1.)),hash(i+vec2(1.,1.)),f.x),f.y);}"+
        "void main(){vec3 n=normalize(vN);vec3 eye=normalize(vec3(0.,2.5,12.8)-vP);vec3 light=normalize(vec3(-.6,.85,.45));float nd=max(dot(n,light),0.);float rim=pow(1.-abs(dot(n,eye)),3.);float spec=pow(max(dot(n,normalize(light+eye)),0.),32.);"+
        "if(uMode>1.5&&uMode<2.5){vec3 p=normalize(vLocal);vec2 q=vec2(atan(p.z,p.x)*3.0,p.y*8.0);float land=noise(q)*.58+noise(q*2.7)*.28+noise(q*7.2)*.14;float cloud=smoothstep(.54,.72,noise(q*2.1+3.0)*.7+noise(q*7.0)*.3);vec3 terrain=mix(vec3(.018,.095,.24),vec3(.24,.32,.18),smoothstep(.45,.53,land));terrain=mix(terrain,vec3(.68,.78,.89),cloud*.85+smoothstep(.77,.97,abs(p.y))*(1.-cloud));vec3 city=vec3(1.,.49,.15)*step(.75,hash(floor(q*45.0)))*smoothstep(.47,.60,land)*pow(1.-nd,4.);gl_FragColor=vec4(terrain*(.10+.95*nd)+city*.35+vec3(.14,.48,1.)*rim*.8,1.);return;}"+
        "if(uMode>2.5&&uMode<3.5){vec3 p=normalize(vLocal);vec2 q=vec2(atan(p.z,p.x)*8.,p.y*12.);vec2 k=abs(fract(q)-.5);float grid=smoothstep(.43,.49,max(k.x,k.y));gl_FragColor=vec4(uColor.rgb*(.6+rim+grid*.45),uColor.a*(.12+.7*rim+grid*.25));return;}"+
        "if(uMode>3.5){gl_FragColor=vec4(uColor.rgb*(.65+uGlow),uColor.a);return;}"+
        "vec3 a=abs(vLocalN);vec2 uv=a.y>a.x&&a.y>a.z?vLocal.xz:(a.x>a.z?vLocal.zy:vLocal.xy);"+
        "vec2 cell=uv*3.0+.5;float seam=1.-smoothstep(.012,.042,min(fract(cell.x),1.-fract(cell.x)));float crossSeam=1.-smoothstep(.012,.035,min(fract(cell.y),1.-fract(cell.y)));"+
        "float grain=noise(uv*95.0);float scratch=smoothstep(.89,.98,noise(vec2(uv.x*170.,uv.y*12.)));float patch=noise(floor(cell));float scorch=smoothstep(.48,.78,noise(uv*9.+7.))*uDamage;"+
        "float metal=texture2D(uMetal,uv+.5).r;vec3 base=uColor.rgb*(.55+.85*metal+.09*grain+.08*patch);base*=1.-.14*max(seam,crossSeam);base=mix(base,vec3(.045,.028,.026),scorch*.65);"+
        "vec3 col=base*(.40+.85*nd)+vec3(.72,.85,1.)*(spec*.65+scratch*.09)+vec3(.10,.28,.48)*rim*.85+uColor.rgb*uGlow;"+
        "if(uMode>.5){col=uColor.rgb*(.7+uGlow)+vec3(.3,.45,.55)*spec;}gl_FragColor=vec4(col,uColor.a);}";
    private static final String SV="attribute vec3 aPosition;varying vec2 uv;void main(){uv=aPosition.xy;gl_Position=vec4(aPosition.xy,0.999,1.0);}";
    private static final String SF="precision mediump float;varying vec2 uv;float h(vec2 p){p=fract(p*vec2(.1031,.11369));p+=dot(p,p.yx+3.19);return fract(p.x*p.y);}float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}void main(){vec2 p=uv;vec2 q=p*vec2(1.,1.8);float a=n(q*3.)*.5+n(q*7.)*.27+n(q*15.)*.15+n(q*33.)*.08;float bandAxis=(p.y-p.x*.65-.16)*2.8;float band=exp(-bandAxis*bandAxis);float neb=smoothstep(.28,.78,a)*band;vec3 col=vec3(.008,.014,.042)+vec3(.15,.045,.30)*neb+vec3(.04,.18,.36)*pow(a,2.)+vec3(.28,.09,.21)*pow(neb,3.);vec2 cell=(p+1.)*vec2(75.,125.);float r=h(floor(cell));float dist=length(fract(cell)-.5);float star=pow(max(0.,1.-dist*2.),3.)*step(.968,r);float bright=exp(-dist*7.)*step(.996,r);col+=star*mix(vec3(.6,.8,1.),vec3(1.,.83,.6),r)*1.4+bright*.85;col+=vec3(.035,.065,.15)*neb;gl_FragColor=vec4(col,1.);}";
    private static int shader(int type,String source){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,source);GLES20.glCompileShader(s);int[] ok=new int[1];GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));return s;}
    private static int link(String v,String f){int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,shader(GLES20.GL_VERTEX_SHADER,v));GLES20.glAttachShader(p,shader(GLES20.GL_FRAGMENT_SHADER,f));GLES20.glLinkProgram(p);int[] ok=new int[1];GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetProgramInfoLog(p));return p;}
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        program=link(V,F);skyProgram=link(SV,SF);
        position=GLES20.glGetAttribLocation(program,"aPosition");normal=GLES20.glGetAttribLocation(program,"aNormal");
        mvpLoc=GLES20.glGetUniformLocation(program,"uMvp");modelLoc=GLES20.glGetUniformLocation(program,"uModel");colorLoc=GLES20.glGetUniformLocation(program,"uColor");glowLoc=GLES20.glGetUniformLocation(program,"uGlow");
        modeLoc=GLES20.glGetUniformLocation(program,"uMode");damageLoc=GLES20.glGetUniformLocation(program,"uDamage");
        metalLoc=GLES20.glGetUniformLocation(program,"uMetal");
        int[] tex=new int[1];GLES20.glGenTextures(1,tex,0);metalTex=tex[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,metalTex);
        Bitmap metal=SurfaceArt.metal();GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,metal,0);metal.recycle();
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR_MIPMAP_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_REPEAT);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        box=bevel();cylinder=tube();sphere=ball();quad=screen();hull=loft();wing=wingMesh();ring=nozzle();
        modules.clear();
        // Armor plates, tapered hull, segmented fuselage and actual engine nozzles.
        part(hull,0,0,0,1.53f,.77f,3.42f,0,0,0,0);
        part(hull,0,-.25f,.12f,1.12f,.44f,2.82f,0,0,0,1);
        part(hull,0,.035f,1.18f,.91f,.37f,1.38f,0,0,0,1);
        part(hull,0,.38f,.39f,.72f,.36f,1.08f,0,0,0,2);
        part(box,0,.32f,-.61f,.54f,.30f,.70f,0,0,0,1);
        part(box,0,.51f,-.61f,.40f,.07f,.46f,0,0,0,0);
        part(box,0,-.10f,-.95f,.74f,.42f,1.1f,0,0,0,1);
        for(int s:new int[]{-1,1}){
            part(wing,s*.99f,-.025f,-.25f,s*1.06f,.31f,1.91f,0,0,0,0);
            part(hull,s*.93f,.025f,.03f,.52f,.52f,2.05f,0,0,0,1);
            part(wing,s*1.50f,-.06f,-.42f,s*.55f,.17f,1.08f,0,0,0,1);
            part(box,s*.96f,.25f,-.72f,.12f,.57f,.84f,0,s*12,s*-18,1);
            part(box,s*.81f,.01f,.54f,.25f,.28f,.80f,0,0,0,1);
            part(box,s*1.47f,.025f,-.17f,.48f,.12f,.075f,0,s*20,0,3);
            part(box,s*.56f,.23f,.83f,.09f,.075f,.55f,0,0,0,3);
            part(cylinder,s*.58f,-.02f,-1.37f,.39f,.39f,.79f,0,0,0,1);
            part(ring,s*.58f,-.02f,-1.78f,.44f,.44f,.25f,0,0,0,1);
            part(cylinder,s*.58f,-.02f,-1.80f,.29f,.29f,.055f,0,0,0,3);
            part(box,s*1.02f,.08f,-.82f,.33f,.23f,.38f,0,0,0,4);
            // Segmented armor, vent banks, small recessed power strips.
            for(int k=0;k<4;k++){
                part(box,s*.40f,.30f,-.83f+k*.33f,.29f,.075f,.27f,0,0,0,k%2==0?0:1);
                part(box,s*.73f,.125f,-.68f+k*.22f,.065f,.055f,.15f,0,0,0,4);
            }
            part(box,s*1.16f,.13f,-.36f,.37f,.11f,.52f,0,s*15,0,1);
            for(int k=0;k<3;k++)part(box,s*1.16f,.197f,-.52f+k*.15f,.28f,.026f,.045f,0,s*15,0,0);
            part(box,s*1.56f,.043f,-.65f,.07f,.07f,.36f,0,s*15,0,3);
            part(box,s*.38f,.24f,1.18f,.055f,.055f,.38f,0,0,0,3);
            part(box,s*.70f,.37f,.43f,.32f,.11f,.51f,0,s*10,0,0);
            part(box,s*.72f,.32f,-.28f,.30f,.13f,.52f,0,s*10,0,0);
            part(box,s*1.19f,.21f,.01f,.29f,.10f,.34f,0,s*15,0,0);
            part(box,s*1.20f,.05f,.44f,.12f,.16f,.36f,0,s*15,0,3);
            part(box,s*.67f,-.12f,1.07f,.13f,.10f,.40f,0,0,0,4);
            part(box,s*.84f,-.18f,-.34f,.13f,.11f,.66f,0,0,0,4);
            for(int k=0;k<3;k++)part(box,s*1.20f,-.045f,-.47f+k*.19f,.12f,.11f,.075f,0,0,0,3);
        }
        GLES20.glClearColor(0,0,0,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }
    @Override public void onSurfaceChanged(GL10 unused,int w,int h){GLES20.glViewport(0,0,w,h);aspect=(float)w/Math.max(1,h);Matrix.perspectiveM(projection,0,47,aspect,.1f,160);}
    private static float[] rgb(int c){return new float[]{((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,1};}
    private void draw(Mesh mesh,float[] color,float glow){draw(mesh,color,glow,glow>0?1:0,0);}
    private void draw(Mesh mesh,float[] color,float glow,float mode,float wear){
        Matrix.multiplyMM(mvp,0,pv,0,model,0);
        GLES20.glUniformMatrix4fv(mvpLoc,1,false,mvp,0);GLES20.glUniformMatrix4fv(modelLoc,1,false,model,0);
        GLES20.glUniform4fv(colorLoc,1,color,0);GLES20.glUniform1f(glowLoc,glow);GLES20.glUniform1f(modeLoc,mode);GLES20.glUniform1f(damageLoc,wear);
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
        int[] palette=enemy?new int[]{0x8995a8,0x333c4d,0x27516a,0xff762c,0xbd7538}:new int[]{0x92a5b9,0x35475e,0x257db0,0x20bcff,0xe69536};
        for(Part a:modules){transform(root,a.x,a.y,a.z,a.sx,a.sy,a.sz,a.rx,a.ry,a.rz);draw(a.mesh,rgb(palette[a.material]),a.material==3?1.5f:0,a.material==3?1:0,enemy?damage:playerDamage);}
        // Independent turret bases and twin cannon barrels.
        boolean firing=fx!=null&&fx.own!=enemy&&isAttack(fx.type)&&phase<.60f;
        for(int s:new int[]{-1,1}){
            float[] turret=root.clone();Matrix.translateM(turret,0,s*.70f,.25f,.18f);Matrix.rotateM(turret,0,firing?(enemy?-heading:180-heading):8*s,0,1,0);
            float recoil=firing?.09f*(float)Math.sin(Math.PI*Math.min(1,phase/.55f)):0;
            transform(turret,0,.12f,0,.32f,.20f,.32f,0,0,0);draw(cylinder,rgb(palette[1]),0);
            transform(turret,0,.23f,.04f,.40f,.23f,.38f,0,0,0);draw(box,rgb(palette[0]),0);
            for(int k:new int[]{-1,1}){transform(turret,k*.09f,.22f,.30f-recoil,.065f,.065f,.60f,0,0,0);draw(cylinder,rgb(palette[1]),0);}
        }
        // Layered additive exhaust, held inside the nozzle at its base.
        GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE);GLES20.glDepthMask(false);
        for(int side:new int[]{-1,1}){
            float boost=fx!=null&&fx.own!=enemy&&fx.type==Duel.Weapon.BOOST?1.7f:1f;
            float len=(.58f+.05f*(float)Math.sin(t*7+side))*boost;
            for(int layer=0;layer<3;layer++){
                float radius=.16f+layer*.065f;
                transform(root,side*.58f,-.02f,-1.83f-len*.45f,radius,radius,len*(1+layer*.15f),0,0,0);
                float[] col=rgb(layer==0?0xd6faff:palette[3]);col[3]=layer==0?.72f:layer==1?.24f:.09f;draw(sphere,col,.7f,4,0);
            }
        }
        boolean shield=enemy?enemyShield:playerShield;
        boolean impact=fx!=null&&fx.own==enemy&&isAttack(fx.type)&&phase>.46f;
        boolean activate=fx!=null&&fx.own!=enemy&&fx.type==Duel.Weapon.SHIELD;
        if((shield&&impact)||activate){
            transform(root,0,0,0,2.05f,.83f,2.5f,0,0,0);float[] col=rgb(0x42c8ff);
            col[3]=(activate?.28f:.36f)*(1-phase);draw(sphere,col,0,3,0);
        }
        GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
    }
    private static boolean isAttack(Duel.Weapon w){return w==Duel.Weapon.LASER||w==Duel.Weapon.MISSILE||w==Duel.Weapon.PLASMA||w==Duel.Weapon.EMP||w==Duel.Weapon.RAIL;}
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glUseProgram(skyProgram);int a=GLES20.glGetAttribLocation(skyProgram,"aPosition");quad.data.position(0);GLES20.glVertexAttribPointer(a,3,GLES20.GL_FLOAT,false,24,quad.data);GLES20.glEnableVertexAttribArray(a);GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,quad.count);GLES20.glDisableVertexAttribArray(a);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,metalTex);GLES20.glUniform1i(metalLoc,0);
        Matrix.setLookAtM(view,0,0,2.5f,12.8f,0,1.0f,0,0,1,0);Matrix.multiplyMM(pv,0,projection,0,view,0);
        float t=(SystemClock.uptimeMillis()%600000)/1000f;Shot fx=shot;float phase=fx==null?1:(SystemClock.uptimeMillis()-fx.start)/850f;if(phase>=1)fx=null;
        float[] id=new float[16];Matrix.setIdentityM(id,0);
        // Planet limb behind the combat scene; modeled sphere, not a flat icon.
        transform(id,-8,-8,-18,10,10,10,0,0,0);draw(sphere,rgb(0x1c4d82),0,2,0);
        transform(id,6,7,-25,2.2f,2.2f,2.2f,0,0,0);draw(sphere,rgb(0x46546e),0);
        float hit=fx!=null&&fx.own&&phase>.38f?.08f*(1-phase):0;
        ship(0,1.5f,-2.6f-hit,-48+(float)Math.sin(t*.42)*2,true,t,fx,phase);
        if(externalView)ship(-.50f,-1.75f,3.7f,155,false,t,fx,phase);
        if(fx!=null)renderEffect(id,fx,phase);
    }
    private void renderEffect(float[] id,Shot fx,float phase){
        boolean own=fx.own;float from=own?5.7f:-.8f,to=own?-1.0f:5.5f;
        float startY=own?-1.4f:1.5f,endY=own?1.5f:-1.4f;
        float travel=Math.min(1,phase/.46f),z=from+(to-from)*travel,y=startY+(endY-startY)*travel;
        int tint=own?0x36ceff:0xff4b25;
        if(fx.type==Duel.Weapon.MISSILE&&phase<.51f){
            for(int side:new int[]{-1,1}){
                float x=side*(.4f+.55f*(float)Math.sin(Math.PI*travel));
                transform(id,x,y,z,.085f,.085f,.34f,own?24:-24,0,0);draw(cylinder,rgb(0xadb8c5),0);
                for(int k=0;k<5;k++){
                    float f=k*.085f;transform(id,x,y+(own?-f:f)*.3f,z+(own?f:-f),.075f+k*.018f,.075f+k*.018f,.17f,0,0,0);
                    float[] col=rgb(k<2?0xffd078:0xff7534);col[3]=.65f-k*.10f;
                    additive(sphere,col,.7f);
                }
            }
        }else if((fx.type==Duel.Weapon.LASER||fx.type==Duel.Weapon.RAIL)&&phase<.49f){
            float len=fx.type==Duel.Weapon.RAIL?2.7f:1.18f;
            for(int side:new int[]{-1,1}){
                transform(id,side*.36f,y,z,.035f,.035f,len,own?24:-24,0,0);draw(cylinder,rgb(0xd5f8ff),1.7f);
                transform(id,side*.36f,y,z,.115f,.115f,len,own?24:-24,0,0);float[] col=rgb(tint);col[3]=.34f;additive(cylinder,col,1.3f);
            }
        }else if((fx.type==Duel.Weapon.PLASMA||fx.type==Duel.Weapon.EMP)&&phase<.49f){
            int c=fx.type==Duel.Weapon.EMP?0xae6dff:0x4dfaff;
            transform(id,0,y,z,.20f,.20f,.30f,0,0,0);draw(sphere,rgb(c),1.8f);
            transform(id,0,y,z,.39f,.39f,.45f,0,0,0);float[] col=rgb(c);col[3]=.30f;additive(sphere,col,1);
        }
        if(isAttack(fx.type)&&phase>=.46f){
            float p=(phase-.46f)/.54f;float radius=.12f+p*.60f;
            int c=fx.type==Duel.Weapon.EMP?0xb373ff:0xffad55;
            for(int i=0;i<10;i++){
                float a=i*2.39996f,dist=p*.57f;
                transform(id,(float)Math.cos(a)*dist,endY+(float)Math.sin(a)*dist,to+(i%3-1)*dist*.45f,
                    radius*.20f,radius*.20f,radius*.26f,0,0,0);
                float[] col=rgb(c);col[3]=(1-p)*.64f;additive(sphere,col,1.4f);
            }
        }
        if(fx.type==Duel.Weapon.REPAIR||fx.type==Duel.Weapon.SHIELD||fx.type==Duel.Weapon.BOOST){
            int c=fx.type==Duel.Weapon.REPAIR?0x48ffa5:fx.type==Duel.Weapon.SHIELD?0x4edbff:0xffc45a;
            // A visible first-person feedback field even with the own ship offscreen.
            float yy=own?-1.65f:1.5f,zz=own?5.6f:-1.3f;
            transform(id,0,yy,zz,1.15f,.53f,1.1f,0,0,0);
            float[] col=rgb(c);col[3]=(1-phase)*.15f;additive(sphere,col,.6f);
        }
    }
    private void additive(Mesh mesh,float[] col,float glow){
        GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE);GLES20.glDepthMask(false);
        draw(mesh,col,glow,4,0);
        GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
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
    // Lofted octagonal fuselage: tapered nose, bevels and broad aft section.
    private static Mesh loft(){
        ArrayList<Float> a=new ArrayList<>();
        float[][] outline={{-.35f,-.5f},{.35f,-.5f},{.5f,-.25f},{.5f,.25f},{.35f,.5f},{-.35f,.5f},{-.5f,.25f},{-.5f,-.25f}};
        float[] z={-.5f,-.38f,.06f,.28f,.5f},width={.78f,1f,.94f,.65f,.13f},height={.75f,1f,.88f,.66f,.32f};
        float[][][] p=new float[z.length][8][3];
        for(int i=0;i<z.length;i++)for(int j=0;j<8;j++)p[i][j]=new float[]{outline[j][0]*width[i],outline[j][1]*height[i],z[i]};
        for(int i=0;i<z.length-1;i++)for(int j=0;j<8;j++){int k=(j+1)%8;tri(a,p[i][j],p[i][k],p[i+1][k]);tri(a,p[i][j],p[i+1][k],p[i+1][j]);}
        for(int j=0;j<8;j++){int k=(j+1)%8;tri(a,new float[]{0,0,z[0]},p[0][k],p[0][j]);tri(a,new float[]{0,0,z[4]},p[4][j],p[4][k]);}
        return new Mesh(a);
    }
    private static Mesh wingMesh(){
        ArrayList<Float> a=new ArrayList<>();
        float[][] outline={{-.5f,-.46f},{.5f,-.48f},{.46f,-.05f},{-.42f,.49f}};
        float[][] top=new float[4][3],bot=new float[4][3];
        for(int i=0;i<4;i++){top[i]=new float[]{outline[i][0],.5f,outline[i][1]};bot[i]=new float[]{outline[i][0],-.5f,outline[i][1]};}
        tri(a,top[0],top[2],top[1]);tri(a,top[0],top[3],top[2]);tri(a,bot[0],bot[1],bot[2]);tri(a,bot[0],bot[2],bot[3]);
        for(int i=0;i<4;i++){int j=(i+1)%4;tri(a,bot[i],top[i],top[j]);tri(a,bot[i],top[j],bot[j]);}
        return new Mesh(a);
    }
    private static Mesh nozzle(){
        ArrayList<Float> a=new ArrayList<>();
        for(int i=0;i<24;i++){
            double q=i*Math.PI/12,r=(i+1)*Math.PI/12;
            float x=(float)Math.cos(q),y=(float)Math.sin(q),u=(float)Math.cos(r),v=(float)Math.sin(r);
            float[] a0={x*.5f,y*.5f,-.5f},b0={u*.5f,v*.5f,-.5f},c0={x*.34f,y*.34f,-.5f},d0={u*.34f,v*.34f,-.5f};
            float[] a1={x*.43f,y*.43f,.5f},b1={u*.43f,v*.43f,.5f},c1={x*.27f,y*.27f,.5f},d1={u*.27f,v*.27f,.5f};
            tri(a,a0,b0,b1);tri(a,a0,b1,a1);tri(a,c0,c1,d1);tri(a,c0,d1,d0);tri(a,a0,d0,b0);tri(a,a0,c0,d0);
        }
        return new Mesh(a);
    }
    private static Mesh tube(){
        ArrayList<Float> a=new ArrayList<>();
        for(int i=0;i<24;i++){double q=i*Math.PI/12,r=(i+1)*Math.PI/12;float x=(float)Math.cos(q)*.5f,y=(float)Math.sin(q)*.5f,u=(float)Math.cos(r)*.5f,v=(float)Math.sin(r)*.5f;
            float[] b={x,y,-.5f},c={u,v,-.5f},d={u,v,.5f},e={x,y,.5f};tri(a,b,c,d);tri(a,b,d,e);tri(a,new float[]{0,0,-.5f},c,b);tri(a,new float[]{0,0,.5f},e,d);}
        return new Mesh(a);
    }
    private static float[] globe(int i,int j){double a=Math.PI*i/20,b=2*Math.PI*j/32;return new float[]{(float)(Math.sin(a)*Math.cos(b)),(float)Math.cos(a),(float)(Math.sin(a)*Math.sin(b))};}
    private static Mesh ball(){ArrayList<Float> a=new ArrayList<>();for(int i=0;i<20;i++)for(int j=0;j<32;j++){float[] p=globe(i,j),q=globe(i+1,j),r=globe(i+1,j+1),s=globe(i,j+1);for(float[] point:new float[][]{p,r,q,p,s,r})vertex(a,point,point);}return new Mesh(a);}
    private static Mesh screen(){ArrayList<Float> a=new ArrayList<>();float[] n={0,0,1};for(float[] p:new float[][]{{-1,-1,0},{1,-1,0},{1,1,0},{-1,-1,0},{1,1,0},{-1,1,0}})vertex(a,p,n);return new Mesh(a);}
}