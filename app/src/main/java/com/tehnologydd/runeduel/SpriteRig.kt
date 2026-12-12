package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.tehnologydd.runeduel.domain.*
import kotlin.math.*

internal object RigCatalog {
    val mage=listOf("cast_hand_basic","cast_hand_gold","cast_hand_royal","grip_hand_basic","grip_hand_gold","staff_ice","staff_fire","staff_amethyst","staff_nature","staff_skull")
    val dragon=listOf("wing_left","wing_right","tail_full","hindleg_01","foreleg_01","foreleg_02","torso_front","neck_01","head_idle","head_attack","head_fire","head_hurt")
    val guardian=listOf("leg_front_left","leg_front_right","torso_front","arm_01","arm_03","head_idle","head_enraged","head_broken","shield","hammer")
    val witch=listOf("cloak_01","robe_01","torso_02","hood_01","head_idle","head_cast","head_angry","arm_01","arm_02","staff_ice","hand_magic")
    fun parts(kind:EnemyKind)=when(kind){EnemyKind.DRAGON->dragon;EnemyKind.GUARDIAN->guardian;EnemyKind.WITCH->witch}
}
internal data class RigPose(val breathe:Float,val sway:Float,val anticipation:Float,val release:Float,val recoil:Float,val fall:Float)
internal object RigMotion {
    fun pose(seconds:Float,phase:Float,attacking:Boolean,hit:Boolean,dead:Boolean):RigPose {
        val p=phase.coerceIn(0f,1f)
        fun pulse(a:Float,b:Float):Float=if(p>a&&p<b)sin((p-a)/(b-a)*PI).toFloat().coerceAtLeast(0f) else 0f
        return RigPose(
            if(dead)0f else sin(seconds*2.1f),
            if(dead)0f else sin(seconds*1.3f),
            if(attacking)pulse(0f,.42f) else 0f,
            if(attacking)pulse(.23f,.86f) else 0f,
            if(hit)pulse(.56f,1f) else 0f,
            if(dead)1f else 0f)
    }
}
internal data class RigPart(val id:String,val x:Float,val y:Float,val width:Float,val height:Float,
    val px:Float=.5f,val py:Float=.5f,val angle:Float=0f,val mirror:Boolean=false)

private fun DrawScope.part(images:Map<String,ImageBitmap>,p:RigPart,alpha:Float){
    val im=images[p.id]?:return
    val fit=min(p.width/im.width,p.height/im.height)
    val w=im.width*fit;val h=im.height*fit
    val pivot=Offset(p.x,p.y)
    withTransform({
        rotate(p.angle,pivot)
        if(p.mirror)scale(-1f,1f,pivot)
    }){
        drawImage(im,dstOffset=IntOffset((p.x-p.px*w).roundToInt(),(p.y-p.py*h).roundToInt()),
            dstSize=IntSize(w.roundToInt().coerceAtLeast(1),h.roundToInt().coerceAtLeast(1)),alpha=alpha,filterQuality=FilterQuality.Medium)
    }
}
internal fun DrawScope.drawEnemyRig(kind:EnemyKind,images:Map<String,ImageBitmap>,feet:Offset,height:Float,pose:RigPose,attacking:Boolean,hit:Boolean):Boolean{
    if(!images.keys.containsAll(RigCatalog.parts(kind)))return false
    val k=(height/300f).coerceAtLeast(.01f)
    val b=pose.breathe;val a=pose.anticipation;val r=pose.release;val hitP=pose.recoil
    val body=150f+pose.sway*1.6f
    val y=b*2f+a*6f-r*8f+hitP*7f
    val turn= -a*4f+r*6f-hitP*8f
    val alpha=if(pose.fall>0f).48f else 1f
    withTransform({
        translate(feet.x-150*k,feet.y-300*k)
        scale(k,k,Offset.Zero)
        rotate(turn+pose.fall*14f,Offset(150f,280f))
    }){
        fun p(id:String,x:Float,yy:Float,w:Float,h:Float,px:Float=.5f,py:Float=.5f,angle:Float=0f,mirror:Boolean=false)=part(images,RigPart(id,x,yy,w,h,px,py,angle,mirror),alpha)
        when(kind){
            EnemyKind.DRAGON->{
                p("tail_full",body+21,227f+y,140f,52f,.13f,.5f,pose.sway*9)
                p("wing_left",body-24,127f+y,142f,162f,.84f,.48f,-b*5-a*10+r*14)
                p("wing_right",body+24,127f+y,142f,162f,.16f,.48f,b*5+a*10-r*14)
                p("hindleg_01",body-32,220f,62f,90f,.45f,.3f,-a*4)
                p("hindleg_01",body+32,220f,62f,90f,.45f,.3f,a*4,true)
                p("neck_01",body,105f+y,58f,75f,.53f,.70f,-r*7+hitP*8)
                p("torso_front",body,170f+y,120f,142f)
                p("foreleg_01",body-42,190f+y,60f,106f,.5f,.17f,-r*12+hitP*6)
                p("foreleg_02",body+42,190f+y,60f,106f,.5f,.17f,r*12-hitP*6,true)
                val head=when{hit&&hitP>.2f->"head_hurt";attacking&&r>.45f->"head_fire";attacking&&a>.2f->"head_attack";else->"head_idle"}
                p(head,body+2,90f+y,94f,82f,.57f,.72f,-a*6+r*9-hitP*12)
            }
            EnemyKind.GUARDIAN->{
                p("leg_front_left",body-28,211f,55f,92f,.5f,.1f,-a*3+r*5)
                p("leg_front_right",body+28,211f,55f,92f,.5f,.1f,a*3-r*5)
                p("torso_front",body,159f+y,142f,134f)
                p("arm_01",body-51,119f+y,75f,123f,.62f,.18f,-a*18+r*34-hitP*8)
                p("arm_03",body+51,119f+y,75f,123f,.38f,.18f,a*8-r*13)
                val head=if(hit&&hitP>.25f)"head_broken" else if(attacking&&r>.2f)"head_enraged" else "head_idle"
                p(head,body,82f+y,74f,76f,.5f,.80f,-a*4+r*4-hitP*9)
                p("hammer",body-77-r*7,194f+y,49f,126f,.5f,.72f,-a*40+r*50)
                p("shield",body+75,186f+y-a*16,80f,111f,.5f,.5f,a*12-r*5)
            }
            EnemyKind.WITCH->{
                p("cloak_01",body,179f+y,145f,205f,.5f,.20f,pose.sway*4-r*5)
                p("robe_01",body,193f+y,106f,126f,.5f,.08f,pose.sway*2)
                p("torso_02",body,132f+y,81f,100f)
                p("arm_01",body-31,102f+y,48f,105f,.65f,.12f,-a*10+r*15)
                p("arm_02",body+31,102f+y,48f,105f,.35f,.12f,a*12-r*45)
                p("hood_01",body,69f+y,91f,83f,.5f,.6f)
                val head=if(hit&&hitP>.2f)"head_angry" else if(attacking&&r>.25f)"head_cast" else "head_idle"
                p(head,body,65f+y,45f,52f,.5f,.5f,hitP*7)
                p("staff_ice",body-60,176f+y,39f,213f,.5f,.60f,-a*12+r*8)
            }
        }
    }
    return true
}

internal fun DrawScope.drawMageRig(images:Map<String,ImageBitmap>,width:Float,height:Float,pose:RigPose,staffId:String,handId:String):Offset?{
    if(!images.keys.containsAll(listOf(handId,"grip_hand_basic",staffId)))return null
    val alpha=if(pose.fall>0).42f else 1f
    val rise=pose.release*height*.035f-pose.anticipation*height*.02f-pose.recoil*height*.018f
    val left=Offset(width*.04f,height+height*.025f-rise)
    val right=Offset(width*.86f,height+height*.025f-pose.release*height*.016f)
    val handW=min(width*.37f,height*.43f)
    val handH=height*.39f
    val staffH=height*.76f
    val gripW=min(width*.26f,height*.32f)
    val gripH=height*.32f
    val angle=pose.sway*1.4f-pose.release*7f+pose.recoil*4f
    part(images,RigPart(staffId,right.x-gripW*.18f,right.y-gripH*.34f,width*.24f,staffH,.5f,.78f,angle),alpha)
    part(images,RigPart("grip_hand_basic",right.x,right.y,gripW,gripH,.72f,.93f,angle),alpha)
    part(images,RigPart(handId,left.x+handW*.24f,left.y,handW,handH,.25f,.95f,-pose.sway*2-pose.release*8+pose.anticipation*5),alpha)
    return Offset(left.x+handW*.54f,left.y-handH*.72f)
}
