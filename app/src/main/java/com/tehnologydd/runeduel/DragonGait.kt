package com.tehnologydd.runeduel

import kotlin.math.*

/** Four-beat walk: at least three feet are on the ground. Joint positions
 * are solved from world-space foot anchors, not from an unrelated walk loop. */
internal object DragonGait {
    const val HEIGHT=2.42f
    const val WIDTH=4.65f
    const val CYCLE=2.0f
    const val STANCE=.76f
    const val UPPER=.47f
    const val LOWER=.46f
    private val legs=listOf("FL","FR","HL","HR")
    val jointNames=listOf("Body","NeckBase","NeckTop","Head","Jaw","LWing","LWingTip","RWing","RWingTip","Tail1","Tail2","Tail3","Tail4")+legs.flatMap{listOf(it+"Upper",it+"Lower",it+"Paw")}
    private fun path(t:Float)=V3(.39f*sin(t*.60f),0f,.23f*sin(t*.73f+.5f))
    private fun heading(t:Float):Float{
        val v=SpatialMotion.velocity(t,::path)
        return (v.x*76f+v.z*18f).coerceIn(-25f,25f)
    }
    private fun offset(id:String)=when(id){"FL"->0f;"HR"->.25f;"FR"->.5f;else->.75f}
    private fun side(id:String)=if(id.endsWith("L"))-1f else 1f
    private fun front(id:String)=id.startsWith("F")
    private fun mount(id:String)=V3(side(id)*.36f,.12f,if(front(id)).62f else -.61f)
    private fun anchor(t:Float,id:String)=path(t)+mount(id).yaw(heading(t))
    private fun smooth(v:Float):Float{val x=v.coerceIn(0f,1f);return x*x*(3f-2f*x)}
    private fun cycleStart(t:Float,id:String)=floor(t/CYCLE+offset(id))*CYCLE-offset(id)*CYCLE
    internal fun footPhase(t:Float,id:String)=(t-cycleStart(t,id))/CYCLE
    internal fun paw(t:Float,id:String):V3{
        val start=cycleStart(t,id)
        val phase=footPhase(t,id)
        val current=anchor(start+CYCLE*STANCE*.5f,id)
        if(phase<=STANCE)return current
        val next=anchor(start+CYCLE*(1f+STANCE*.5f),id)
        val u=(phase-STANCE)/(1f-STANCE)
        return SpatialMotion.swing(current,next,u,.105f)
    }
    private fun pawHeading(t:Float,id:String):Float{
        val start=cycleStart(t,id);val p=footPhase(t,id)
        val a=heading(start+CYCLE*STANCE*.5f)
        val b=heading(start+CYCLE*(1f+STANCE*.5f))
        return a+(b-a)*SpatialMotion.ease((p-STANCE)/(1f-STANCE))
    }
    internal fun knee(hip:V3,paw:V3,front:Boolean):V3{
        val delta=paw-hip;val direction=delta.unit()
        val distance=delta.length().coerceIn(.025f,UPPER+LOWER-.0001f)
        val along=(UPPER*UPPER-LOWER*LOWER+distance*distance)/(2f*distance)
        val height=sqrt((UPPER*UPPER-along*along).coerceAtLeast(0f))
        val hint=V3(0f,0f,if(front)-1f else 1f)
        val bend=(hint-direction*direction.dot(hint)).unit()
        return hip+direction*along+bend*height
    }
    fun sample(time:Float,attack:Float,guard:Float,hit:Float,dead:Boolean):GuardianPose3{
        val t=if(dead)0f else time
        val a=if(dead)0f else attack.coerceIn(0f,1f)
        val g=if(dead)0f else guard.coerceIn(0f,1f)
        val r=if(dead)0f else hit.coerceIn(0f,1f)
        val root=path(t);val yaw=heading(t)
        val bones=linkedMapOf<String,Bone3>()
        val v=SpatialMotion.velocity(t,::path).yaw(-yaw)
        val feet=legs.associateWith{id->(if(dead)root+mount(id).yaw(yaw) else paw(t,id)).let{(it-root).yaw(-yaw)}}
        val ceiling=feet.minOf{(id,foot)->SpatialMotion.hipCeiling(foot,side(id)*.36f,if(front(id)).62f else -.61f,UPPER+LOWER-.075f)}
        val bodyY=if(dead).53f else min(.82f+.013f*cos(t*4f*PI.toFloat()/CYCLE)-.035f*g-.045f*r,ceiling)
        val body=Bone3(V3(0f,bodyY+.15f,0f),V3(-v.x*.10f,-1f,-v.z*.10f+.08f*r),-yaw*.12f)
        bones["Body"]=body
        for(id in legs){
            val hip=body.local(V3(side(id)*.36f,-.13f,if(front(id)).62f else -.61f))
            val foot=feet.getValue(id)
            val k=knee(hip,foot,front(id))
            bones[id+"Upper"]=Bone3(hip,k-hip)
            bones[id+"Lower"]=Bone3(k,foot-k)
            val footYaw=pawHeading(t,id)-yaw
            val swing=((footPhase(t,id)-STANCE)/(1f-STANCE)).coerceIn(0f,1f)
            bones[id+"Paw"]=Bone3(foot,SpatialMotion.footPitch(swing).yaw(footYaw),footYaw)
        }
        val n0=body.local(V3(0f,.18f,.71f))
        val nDir=V3(.07f*sin(t*1.25f),.77f-.22f*a,.54f+.32f*a-.14f*r).unit()
        val n1=n0+nDir*.48f
        bones["NeckBase"]=Bone3(n0,nDir,90f)
        val topDir=V3(.05f*sin(t*1.4f+.6f),.82f-.38f*a,.44f+.43f*a-.15f*r).unit()
        val n2=n1+topDir*.46f
        bones["NeckTop"]=Bone3(n1,topDir,90f)
        val head=Bone3(n2,V3(.03f*sin(t*1.45f),-1f,-.20f*a+.12f*r),-yaw*.36f)
        bones["Head"]=head
        val jaw=Bone3(head.local(V3(0f,-.095f,.15f)),V3(0f,-1f,-.65f*a),-yaw*.36f)
        bones["Jaw"]=jaw
        for(side in listOf(-1f,1f)){
            val id=if(side<0f)"L" else "R"
            val start=body.local(V3(side*.33f,.29f,.20f))
            val flap=.065f*sin(t*1.65f+side*.16f)+.23f*a-.19f*g+side*v.x*.12f
            val direction=V3(side*.86f,.44f+flap,-.20f).unit()
            val wing=Bone3(start,direction)
            bones[id+"Wing"]=wing
            val end=wing.local(V3(0f,-1.04f,0f))
            val outer=V3(side*.91f,.18f+flap*.8f,-.30f-.24f*g).unit()
            bones[id+"WingTip"]=Bone3(end,outer)
        }
        var tail=body.local(V3(0f,.01f,-.79f))
        for(i in 1..4){
            // Traveling wave from the root to the tip. Each segment has
            // a larger amplitude and a small phase lag; the tail can pass
            // naturally behind the torso when changing sides.
            val phase=t*1.28f-(i-1)*.38f
            val amplitude=when(i){1->.58f;2->1.12f;3->1.62f;else->1.95f}
            val angle=amplitude*sin(phase)-v.x*.13f*i/4f
            val y=when(i){1->-.20f;2->-.14f;3->.05f;else->.17f}
            val dir=V3(sin(angle),y+.035f*sin(phase),-cos(angle)).unit()
            val b=Bone3(tail,dir,90f)
            bones["Tail$i"]=b
            tail=b.local(V3(0f,-.52f,0f))
        }
        return GuardianPose3(root,yaw,bones,head.local(V3(0f,-.065f,.49f)),body.local(V3(0f,.13f,.63f)),body.local(V3(0f,.24f,.82f)))
    }
}
