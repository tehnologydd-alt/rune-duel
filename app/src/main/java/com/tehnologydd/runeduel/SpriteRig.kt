package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
internal data class RigPose(val breathe:Float,val sway:Float,val anticipation:Float,val release:Float,val recoil:Float,val fall:Float,val guard:Float=0f)
internal object RigMotion {
    fun pose(seconds:Float,phase:Float,attacking:Boolean,hit:Boolean,dead:Boolean,defending:Boolean=false):RigPose {
        val p=phase.coerceIn(0f,1f)
        fun pulse(a:Float,b:Float):Float=if(p>a&&p<b)sin((p-a)/(b-a)*PI).toFloat().coerceAtLeast(0f).let{it*it*(3f-2f*it)} else 0f
        return RigPose(
            if(dead)0f else sin(seconds*1.8f),
            if(dead)0f else sin(seconds*1.05f),
            if(attacking)pulse(0f,.42f) else 0f,
            if(attacking)pulse(.23f,.86f) else 0f,
            if(hit)pulse(.56f,1f) else 0f,
            if(dead)1f else 0f,
            if(defending)pulse(0f,1f) else 0f)
    }
}
internal data class RigPart(val id:String,val x:Float,val y:Float,val width:Float,val height:Float,
    val px:Float=.5f,val py:Float=.5f,val angle:Float=0f,val mirror:Boolean=false) {
    val pivot get()=Offset(x,y)
}
internal data class RigAnchors(val cast:Offset,val impact:Offset,val ward:Offset)
internal fun rotatePoint(point:Offset,center:Offset,degrees:Float):Offset {
    val angle=degrees*PI/180
    val d=point-center
    return center+Offset((d.x*cos(angle)-d.y*sin(angle)).toFloat(),(d.x*sin(angle)+d.y*cos(angle)).toFloat())
}
private fun RigPart.extent(im:ImageBitmap):Offset {
    val fit=min(width/im.width,height/im.height)
    return Offset(im.width*fit,im.height*fit)
}
internal fun RigPart.socket(images:Map<String,ImageBitmap>,u:Float,v:Float):Offset {
    val im=images[id]?:return pivot
    val extent=extent(im)
    val local=Offset((u-px)*extent.x*(if(mirror)-1 else 1),(v-py)*extent.y)
    return rotatePoint(pivot+local,pivot,angle)
}
private fun DrawScope.part(images:Map<String,ImageBitmap>,p:RigPart,alpha:Float,lowerSlice:Float=0f){
    val im=images[p.id]?:return
    val extent=p.extent(im)
    val w=extent.x;val h=extent.y
    withTransform({
        rotate(p.angle,p.pivot)
        if(p.mirror)scale(-1f,1f,p.pivot)
    }){
        val x=p.x-p.px*w;val y=p.y-p.py*h
        clipRect(left=x-1,top=y+h*lowerSlice-1,right=x+w+1,bottom=y+h+1){
            withTransform({translate(x,y);scale(w/im.width,h/im.height,Offset.Zero)}){
                drawImage(im,dstSize=IntSize(im.width,im.height),alpha=alpha,filterQuality=FilterQuality.Medium)
            }
        }
    }
}
/** Foreground fingers inherit the complete wrist transform, including mirroring.
 * Their own calibration is relative to that wrist, never to screen coordinates.
 */
private fun DrawScope.gripFingers(
    actor:String,hand:RigPart,images:Map<String,ImageBitmap>,alpha:Float,
    calibration:RigCalibration,unit:Float=1f,world:(Offset)->Offset={it},worldAngle:Float=0f
){
    val sourceId=hand.id.removeSuffix("_hand")
    val id=sourceId+"_fingers"
    if(id !in images)return
    val (u,v)=GripMasks.center(actor,sourceId)
    val pivot=hand.socket(images,u,v)
    val item=hand.copy(id=id,x=pivot.x,y=pivot.y,px=u,py=v)
    val calibrated=calibration.adjust("$actor/$id",item,unit=unit,parentAngle=hand.angle,world=world,worldAngle=worldAngle)
    part(images,calibrated,alpha)
}
/** The parent carries its original calibration. Every child uses the same source
 * image coordinate system, but has a pivot of its own. */
internal fun attachedPart(parent:RigPart,id:String,pivot:Offset,u:Float,v:Float,bend:Float):RigPart =
    parent.copy(id=id,x=pivot.x,y=pivot.y,px=u,py=v,angle=parent.angle+bend)

private fun DrawScope.articulate(
    actor:String,root:RigPart,images:Map<String,ImageBitmap>,alpha:Float,
    elbow:Float,wrist:Float,cal:RigCalibration,unit:Float=1f,
    world:(Offset)->Offset={it},worldAngle:Float=0f
):RigPart {
    val j=JointCatalog.spec(actor,root.id)
    if(j==null||root.id+"_upper" !in images){part(images,root,alpha);return root}
    val upper=root.copy(id=root.id+"_upper")
    val joint=root.socket(images,j.elbowX,j.elbowY)
    val lower=cal.adjust("$actor/${root.id}_lower",attachedPart(root,root.id+"_lower",joint,j.elbowX,j.elbowY,elbow),
        unit=unit,parentAngle=root.angle,world=world,worldAngle=worldAngle)
    val next=lower.socket(images,j.wristX,j.wristY)
    val hand=cal.adjust("$actor/${root.id}_hand",attachedPart(lower,root.id+"_hand",next,j.wristX,j.wristY,wrist),
        unit=unit,parentAngle=lower.angle,world=world,worldAngle=worldAngle)
    // The cuff / knee guard on the lower section covers the joint overlap.
    part(images,upper,alpha);part(images,lower,alpha);part(images,hand,alpha)
    return hand
}

private fun legacySocket(actor:String,root:RigPart,part:RigPart,images:Map<String,ImageBitmap>,cal:RigCalibration,u:Float,v:Float):Offset {
    if(root.id==part.id)return cal.socket("$actor/${root.id}",part,images,u,v)
    val legacy=cal.profile["$actor/${root.id}"]?:RigAdjustment()
    return cal.socket("$actor/${part.id}",part,images,(u+legacy.socketX).coerceIn(0f,1f),(v+legacy.socketY).coerceIn(0f,1f))
}

/** The short held shaft is the parent of the interchangeable head and tail.
 * All three PNG sections use identical source dimensions, maintaining alignment. */
private fun DrawScope.modularWeapon(
    actor:String,weapon:RigPart,images:Map<String,ImageBitmap>,alpha:Float,
    cal:RigCalibration,unit:Float=1f,world:(Offset)->Offset={it},worldAngle:Float=0f
):RigPart {
    val id=weapon.id
    if(id+"_grip" !in images){part(images,weapon,alpha);return weapon}
    val y=JointCatalog.gripY(id)
    val band=JointCatalog.gripBand(id)
    val center=weapon.socket(images,.5f,y)
    val grip=cal.adjust("$actor/${id}_grip",attachedPart(weapon,id+"_grip",center,.5f,y,0f),
        unit=unit,parentAngle=weapon.angle,world=world,worldAngle=worldAngle)
    fun end(suffix:String,v:Float):RigPart {
        val pivot=grip.socket(images,.5f,v)
        return cal.adjust("$actor/${id}_$suffix",attachedPart(grip,id+"_"+suffix,pivot,.5f,v,0f),
            unit=unit,parentAngle=grip.angle,world=world,worldAngle=worldAngle)
    }
    val tip=end("tip",y-band)
    val tail=end("tail",y+band)
    part(images,tail,alpha);part(images,tip,alpha);part(images,grip,alpha)
    return tip
}

internal fun DrawScope.drawEnemyRig(kind:EnemyKind,images:Map<String,ImageBitmap>,feet:Offset,height:Float,pose:RigPose,attacking:Boolean,hit:Boolean,calibration:RigCalibration=RigCalibration()):RigAnchors?{
    if(!images.keys.containsAll(RigCatalog.parts(kind)))return null
    val k=(height/300f).coerceAtLeast(.01f)
    val b=pose.breathe;val a=pose.anticipation;val r=pose.release;val hitP=pose.recoil
    val body=150f
    val y=0f
    val turn=pose.sway*.12f-a*.8f+r*1.3f-hitP*1.8f+pose.fall*24f
    val root=feet-Offset(150*k,300*k)+Offset((r*2f-hitP*2f)*k,0f)
    val pivot=Offset(150f,280f)
    val breathScale=if(kind==EnemyKind.DRAGON)1f else 1f+b*.012f-a*.012f+r*.009f-pose.guard*.014f
    val bodyPivot=Offset(150f,300f)
    fun breathing(p:Offset)=Offset(p.x,bodyPivot.y+(p.y-bodyPivot.y)*breathScale)
    val alpha=1f-pose.fall*.50f
    var cast=Offset(body,125f+y);var impact=Offset(body,155f+y);var guardPoint:Offset?=null
    val g=pose.guard
    val prefix=kind.name.lowercase()+"/"
    fun world(p:Offset)=root+rotatePoint(breathing(p),pivot,turn)*k
    fun adjusted(p:RigPart,parentAngle:Float=0f)=calibration.adjust(prefix+p.id,p,parentAngle=parentAngle,world=::world,worldAngle=turn)
    fun socket(p:RigPart,u:Float,v:Float)=calibration.socket(prefix+p.id,p,images,u,v)
    withTransform({
        translate(root.x,root.y)
        scale(k,k,Offset.Zero)
        rotate(turn,pivot)
        scale(1f,breathScale,bodyPivot)
    }){
        fun p(id:String,x:Float,yy:Float,w:Float,h:Float,px:Float=.5f,py:Float=.5f,angle:Float=0f,mirror:Boolean=false):RigPart {
            val item=adjusted(RigPart(id,x,yy,w,h,px,py,angle,mirror))
            part(images,item,alpha)
            return item
        }
        when(kind){
            EnemyKind.DRAGON->{
                // Wing roots use the inner shoulder edges, not the middle of the membranes.
                p("tail_full",body+26,214f+y,146f,49f,.10f,.48f,pose.sway*6)
                p("wing_left",body-36,130f+y,146f,165f,.87f,.36f,-b*3-a*6+r*9)
                p("wing_right",body+36,130f+y,146f,165f,.13f,.36f,b*3+a*6-r*9)
                p("hindleg_01",body-32,198f+y*.4f,65f,108f,.68f,.12f,-a*2)
                p("hindleg_01",body+32,198f+y*.4f,65f,108f,.68f,.12f,a*2,true)
                val neck=p("neck_01",body,125f+y,67f,93f,.54f,.84f,-r*5+hitP*5)
                p("torso_front",body,166f+y,140f,135f,.5f,.5f)
                p("foreleg_01",body-47,158f+y,65f,128f,.56f,.12f,-r*6+hitP*3)
                p("foreleg_02",body+47,158f+y,82f,126f,.74f,.13f,r*6-hitP*3,true)
                val headId=when{hit&&hitP>.24f->"head_hurt";attacking&&r>.48f->"head_fire";attacking&&a>.28f->"head_attack";else->"head_idle"}
                val n=neck.socket(images,.60f,.18f)
                val head=p(headId,n.x,n.y,104f,104f,.71f,.80f,neck.angle-a*3+r*5-hitP*5)
                cast=head.socket(images,.24f,if(headId=="head_fire").62f else .70f)
                impact=Offset(body,164f+y)
            }
            EnemyKind.GUARDIAN->{
                // Small coordinated knee flex; ankle counter-rotation keeps feet stable.
                val crouch=3.8f*a+4.5f*g+2.5f*hitP
                val legL=adjusted(RigPart("leg_front_left",body-30,197f+y*.3f,61f,108f,.50f,.08f,-crouch*.45f))
                val legR=adjusted(RigPart("leg_front_right",body+30,197f+y*.3f,61f,108f,.50f,.08f,crouch*.45f))
                articulate("guardian",legL,images,alpha,crouch,-crouch*.55f,calibration,world=::world,worldAngle=turn)
                articulate("guardian",legR,images,alpha,-crouch,crouch*.55f,calibration,world=::world,worldAngle=turn)
                p("torso_front",body,158f+y,145f,125f)
                // One transform per arm and weapon. Grip is the center of the actual fist.
                val left=adjusted(RigPart("arm_01",body-48,120f+y,78f,130f,.66f,.16f, b*.9f-a*12f+r*25f-hitP*4f))
                val right=adjusted(RigPart("arm_03",body+48,120f+y,78f,130f,.34f,.16f, -b*.65f+g*31f))
                val fist=articulate("guardian",left,images,alpha,-a*18f+r*11f,a*4f-r*5f,calibration,world=::world,worldAngle=turn)
                val grip=legacySocket("guardian",left,fist,images,calibration,.65f,.90f)
                val hammer=adjusted(RigPart("hammer",grip.x,grip.y,74f,158f,.50f,.70f,fist.angle-58f),fist.angle)
                val hammerTip=modularWeapon("guardian",hammer,images,alpha,calibration,world=::world,worldAngle=turn)
                gripFingers("guardian",fist,images,alpha,calibration,world=::world,worldAngle=turn)
                val guardHand=articulate("guardian",right,images,alpha,g*19f,-g*12f,calibration,world=::world,worldAngle=turn)
                val hold=legacySocket("guardian",right,guardHand,images,calibration,.38f,.88f)
                val shield=adjusted(RigPart("shield",hold.x,hold.y,84f,115f,.50f,.68f,guardHand.angle*.65f),guardHand.angle)
                part(images,shield,alpha)
                p("head_idle",body,107f+y,69f,75f,.5f,.80f,0f)
                cast=legacySocket("guardian",hammer,hammerTip,images,calibration,.50f,.13f)
                guardPoint=socket(shield,.50f,.44f)
                impact=Offset(body,158f+y)
            }
            EnemyKind.WITCH->{
                p("cloak_01",body,176f+y,156f,142f,.5f,.12f,b*.6f-r*1.5f)
                p("robe_01",body,176f+y,127f,132f,.5f,.12f,0f)
                p("torso_02",body,140f+y,85f,104f)
                val left=adjusted(RigPart("arm_01",body-27,111f+y,63f,101f,.72f,.12f,b*1.1f-a*10f+r*21f))
                val right=adjusted(RigPart("arm_02",body+27,111f+y,63f,101f,.28f,.12f,-b*.8f+g*76f))
                val fist=articulate("witch",left,images,alpha,-a*15f+r*9f,a*5f-r*4f,calibration,world=::world,worldAngle=turn)
                val grip=legacySocket("witch",left,fist,images,calibration,.12f,.86f)
                val staff=adjusted(RigPart("staff_ice",grip.x,grip.y,45f,224f,.50f,.61f,fist.angle-17f),fist.angle)
                val staffTip=modularWeapon("witch",staff,images,alpha,calibration,world=::world,worldAngle=turn)
                gripFingers("witch",fist,images,alpha,calibration,world=::world,worldAngle=turn)
                val guardHand=articulate("witch",right,images,alpha,g*24f,-g*10f,calibration,world=::world,worldAngle=turn)
                p("hood_01",body,78f+y,89f,91f,.50f,.48f)
                p("head_idle",body,96f+y,43f,51f,.5f,.82f)
                cast=legacySocket("witch",staff,staffTip,images,calibration,.50f,.10f)
                guardPoint=legacySocket("witch",right,guardHand,images,calibration,.83f,.86f)
                impact=Offset(body,143f+y)
            }
        }
    }
    return RigAnchors(world(cast),world(impact),world(guardPoint?:impact))
}

internal fun DrawScope.drawMageRig(images:Map<String,ImageBitmap>,width:Float,height:Float,pose:RigPose,staffId:String,handId:String,calibration:RigCalibration=RigCalibration(),drawWard:(Offset)->Unit={}):RigAnchors?{
    val gripId=if(handId=="cast_hand_gold"||handId=="cast_hand_royal")"grip_hand_gold" else "grip_hand_basic"
    if(!images.keys.containsAll(listOf(handId,gripId,staffId)))return null
    val alpha=1f-pose.fall*.58f
    val rise=pose.release*height*.045f-pose.anticipation*height*.017f-pose.recoil*height*.021f
    val handH=min(height*.42f,width*.57f)
    val gripH=min(height*.34f,width*.45f)
    val staffH=min(height*.78f,width*1.35f)
    val angle=pose.sway*.45f-pose.release*8f+pose.anticipation*5f+pose.recoil*2f
    fun adjusted(p:RigPart,parentAngle:Float=0f)=calibration.adjust("mage/"+p.id,p,unit=width/300f,parentAngle=parentAngle)
    fun socket(p:RigPart,u:Float,v:Float)=calibration.socket("mage/"+p.id,p,images,u,v)
    val grip=adjusted(RigPart(gripId,width*.91f,height+height*.025f+pose.breathe*height*.003f-pose.release*height*.018f,width*.36f,gripH,.30f,.97f,angle,mirror=true))
    // The PNG already includes a short shaft. Align the independent staff to its centerline.
    val fist=articulate("mage",grip,images,alpha,pose.anticipation*5f-pose.release*6f,pose.release*3f,calibration,unit=width/300f)
    val gripPoint=legacySocket("mage",grip,fist,images,calibration,if(gripId=="grip_hand_gold").735f else .755f,.22f)
    val staff=adjusted(RigPart(staffId,gripPoint.x,gripPoint.y,width*.30f,staffH,.50f,.61f,fist.angle),fist.angle)
    val staffTip=modularWeapon("mage",staff,images,alpha,calibration,unit=width/300f)
    gripFingers("mage",fist,images,alpha,calibration,unit=width/300f)
    val hand=adjusted(RigPart(handId,width*(.12f+pose.guard*.23f),height+height*.025f+pose.breathe*height*.004f-pose.guard*height*.13f-rise*.25f,width*.47f,handH,.30f,.95f,
        -pose.sway*.7f-pose.guard*12f))
    // Ward callback stays behind the raised hand, as in the original renderer.
    val wardPreview=socket(hand,.65f,.37f)-Offset(0f,height*.035f)
    drawWard(wardPreview)
    val palm=articulate("mage",hand,images,alpha,-pose.guard*9f,pose.guard*6f,calibration,unit=width/300f)
    val ward=legacySocket("mage",hand,palm,images,calibration,.65f,.37f)-Offset(0f,height*.035f)
    return RigAnchors(legacySocket("mage",staff,staffTip,images,calibration,.50f,.10f),Offset(width*.50f,height*.82f),ward)
}


/** Remove the shaft painted below the fingers, preserving the sleeve and the grasp.
 * The selected staff is then one continuous layer through the hand. The two source
 * grip images were calibrated individually against their alpha silhouettes.
 */
internal fun cleanGripShaft(image:ImageBitmap,id:String):ImageBitmap {
    val bitmap=image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,true)?:return image
    val w=bitmap.width;val h=bitmap.height
    val left=if(id=="grip_hand_gold").665f else .665f
    val right=if(id=="grip_hand_gold").83f else .845f
    val pixels=IntArray(w*h)
    bitmap.getPixels(pixels,0,w,0,0,w,h)
    for(y in 0 until h){
        val v=y.toFloat()/h
        if(v<.345f)continue
        for(x in 0 until w){
            val u=x.toFloat()/w
            if(u in left..right)pixels[y*w+x]=0
        }
    }
    bitmap.setPixels(pixels,0,w,0,0,w,h)
    return bitmap.asImageBitmap()
}
