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
internal data class RigPose(val breathe:Float,val sway:Float,val anticipation:Float,val release:Float,val recoil:Float,val fall:Float,val guard:Float=0f,val lean:Float=0f,val stride:Float=0f,val secondary:Float=0f)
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
/** Stable z-order overrides, independent of parent-child transform evaluation. */
private class RigPainter(val actor:String,val cal:RigCalibration,val images:Map<String,ImageBitmap>,val alpha:Float){
    var world:(Offset)->Offset={it}
    private val items=mutableListOf<Pair<Int,RigPart>>()
    fun add(p:RigPart,key:String=p.id){items.add(cal.layer("$actor/$key") to p);cal.observePart?.invoke("$actor/$key",p,world)}
    fun draw(scope:DrawScope){with(scope){items.sortedBy{it.first}.forEach{part(images,it.second,alpha)}}}
}
internal fun inheritPart(base:RigPart,parent:RigPart,child:RigPart):RigPart {
    val scale=parent.width/base.width
    val d=(child.pivot-base.pivot)*scale
    val local=if(parent.mirror!=base.mirror)Offset(-d.x,d.y) else d
    val turn=parent.angle-base.angle
    val at=parent.pivot+rotatePoint(local,Offset.Zero,turn)
    return child.copy(x=at.x,y=at.y,width=child.width*scale,height=child.height*scale,angle=child.angle+turn,mirror=child.mirror xor (parent.mirror!=base.mirror))
}

/** Foreground fingers inherit the complete wrist transform, including mirroring.
 * Their own calibration is relative to that wrist, never to screen coordinates.
 */
private fun DrawScope.gripFingers(
    actor:String,hand:RigPart,images:Map<String,ImageBitmap>,alpha:Float,
    calibration:RigCalibration,painter:RigPainter,unit:Float=1f,world:(Offset)->Offset={it},worldAngle:Float=0f
){
    val sourceId=hand.id.removeSuffix("_hand")
    val id=sourceId+"_fingers"
    if(id !in images)return
    val (u,v)=GripMasks.center(actor,sourceId)
    val pivot=hand.socket(images,u,v)
    val item=hand.copy(id=id,x=pivot.x,y=pivot.y,px=u,py=v)
    val calibrated=calibration.adjust("$actor/$id",item,unit=unit,parentAngle=hand.angle,world=world,worldAngle=worldAngle)
    painter.add(calibrated)
}
/** The parent carries its original calibration. Every child uses the same source
 * image coordinate system, but has a pivot of its own. */
internal fun attachedPart(parent:RigPart,id:String,pivot:Offset,u:Float,v:Float,bend:Float):RigPart =
    parent.copy(id=id,x=pivot.x,y=pivot.y,px=u,py=v,angle=parent.angle+bend)

private fun DrawScope.articulate(
    actor:String,root:RigPart,images:Map<String,ImageBitmap>,alpha:Float,
    elbow:Float,wrist:Float,cal:RigCalibration,painter:RigPainter,unit:Float=1f,
    world:(Offset)->Offset={it},worldAngle:Float=0f
):RigPart {
    val j=JointCatalog.spec(actor,root.id)
    if(j==null||root.id+"_upper" !in images){painter.add(root);return root}
    val upper=root.copy(id=root.id+"_upper")
    val joint=root.socket(images,j.elbowX,j.elbowY)
    val lower=cal.adjust("$actor/${root.id}_lower",attachedPart(root,root.id+"_lower",joint,j.elbowX,j.elbowY,elbow),
        unit=unit,parentAngle=root.angle,world=world,worldAngle=worldAngle)
    val next=lower.socket(images,j.wristX,j.wristY)
    val hand=cal.adjust("$actor/${root.id}_hand",attachedPart(lower,root.id+"_hand",next,j.wristX,j.wristY,wrist),
        unit=unit,parentAngle=lower.angle,world=world,worldAngle=worldAngle)
    // The cuff / knee guard on the lower section covers the joint overlap.
    painter.add(upper,root.id);painter.add(lower);painter.add(hand)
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
    cal:RigCalibration,painter:RigPainter,unit:Float=1f,world:(Offset)->Offset={it},worldAngle:Float=0f
):RigPart {
    val id=weapon.id
    if(id+"_grip" !in images){painter.add(weapon);return weapon}
    val y=JointCatalog.gripY(id)
    val band=JointCatalog.gripBand(id)
    val center=weapon.socket(images,.5f,y)
    // The held grip is fixed to the weapon root; only the two ends are editable.
    val grip=attachedPart(weapon,id+"_grip",center,.5f,y,0f)
    fun end(suffix:String,v:Float):RigPart {
        val pivot=grip.socket(images,.5f,v)
        return cal.adjust("$actor/${id}_$suffix",attachedPart(grip,id+"_"+suffix,pivot,.5f,v,0f),
            unit=unit,parentAngle=grip.angle,world=world,worldAngle=worldAngle)
    }
    val tip=end("tip",y-band)
    val tail=end("tail",y+band)
    painter.add(tail,if(cal.profile.containsKey("$actor/${tail.id}"))tail.id else id);painter.add(tip,if(cal.profile.containsKey("$actor/${tip.id}"))tip.id else id);painter.add(grip,id)
    return tip
}

internal fun DrawScope.drawEnemyRig(kind:EnemyKind,images:Map<String,ImageBitmap>,feet:Offset,height:Float,pose:RigPose,attacking:Boolean,hit:Boolean,calibration:RigCalibration=RigCalibration()):RigAnchors?{
    if(!images.keys.containsAll(RigCatalog.parts(kind)))return null
    val k=(height/300f).coerceAtLeast(.01f)
    val b=pose.breathe;val a=pose.anticipation;val r=pose.release;val hitP=pose.recoil
    val body=150f
    val y=0f
    val turn=pose.sway*.12f-a*.8f+r*1.3f-hitP*1.8f+pose.fall*24f+pose.lean
    val root=feet-Offset(150*k,300*k)+Offset((r*2f-hitP*2f)*k,0f)
    val pivot=Offset(150f,280f)
    val breathScale=if(kind==EnemyKind.DRAGON)1f else 1f+b*.012f-a*.012f+r*.009f-pose.guard*.014f
    val bodyPivot=Offset(150f,300f)
    fun breathing(p:Offset)=Offset(p.x,bodyPivot.y+(p.y-bodyPivot.y)*breathScale)
    val alpha=1f-pose.fall*.50f
    var cast=Offset(body,125f+y);var impact=Offset(body,155f+y);var guardPoint:Offset?=null
    val g=pose.guard
    val prefix=kind.name.lowercase()+"/"
    val painter=RigPainter(kind.name.lowercase(),calibration,images,alpha)
    val bodyBase=when(kind){EnemyKind.GUARDIAN->RigPart("torso_front",body,158f,145f,125f);EnemyKind.WITCH->RigPart("torso_02",body,140f,85f,104f);else->null}
    var bodyActual:RigPart?=null
    fun world(p:Offset)=root+rotatePoint(breathing(p),pivot,turn)*k
    painter.world=::world
    bodyActual=bodyBase?.let{calibration.adjust(prefix+it.id,it,world=::world,worldAngle=turn)}
    fun adjusted(p:RigPart,parentAngle:Float=0f):RigPart {
        val base=bodyBase;val actual=bodyActual
        if(base!=null&&actual!=null&&p.id==base.id)return actual
        val isBodyChild=base!=null&&actual!=null&&(p.id.startsWith("arm_")||p.id.startsWith("leg_")||p.id.startsWith("head_")||p.id=="hood_01"||p.id=="cloak_01"||p.id=="robe_01")
        val item=if(isBodyChild)inheritPart(base!!,actual!!,p) else p
        return calibration.adjust(prefix+p.id,item,parentAngle=parentAngle+if(isBodyChild)actual!!.angle-base!!.angle else 0f,world=::world,worldAngle=turn)
    }
    fun socket(p:RigPart,u:Float,v:Float)=calibration.socket(prefix+p.id,p,images,u,v)
    withTransform({
        translate(root.x,root.y)
        scale(k,k,Offset.Zero)
        rotate(turn,pivot)
        scale(1f,breathScale,bodyPivot)
    }){
        fun p(id:String,x:Float,yy:Float,w:Float,h:Float,px:Float=.5f,py:Float=.5f,angle:Float=0f,mirror:Boolean=false):RigPart {
            val item=adjusted(RigPart(id,x,yy,w,h,px,py,angle,mirror))
            painter.add(item)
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
                val legL=adjusted(RigPart("leg_front_left",body-30,197f+y*.3f-2f*pose.stride.coerceAtLeast(0f),61f,108f,.50f,.08f,-crouch*.45f+pose.stride*5f))
                val legR=adjusted(RigPart("leg_front_right",body+30,197f+y*.3f+2f*pose.stride.coerceAtMost(0f),61f,108f,.50f,.08f,crouch*.45f-pose.stride*5f))
                articulate("guardian",legL,images,alpha,crouch+pose.stride*3f,-crouch*.55f-pose.stride*2f,calibration,painter,world=::world,worldAngle=turn)
                articulate("guardian",legR,images,alpha,-crouch-pose.stride*3f,crouch*.55f+pose.stride*2f,calibration,painter,world=::world,worldAngle=turn)
                p("torso_front",body,158f+y,145f,125f)
                // One transform per arm and weapon. Grip is the center of the actual fist.
                val left=adjusted(RigPart("arm_01",body-48,120f+y,78f,130f,.66f,.16f, b*.9f-a*12f+r*25f-hitP*4f+pose.secondary*2.8f))
                val right=adjusted(RigPart("arm_03",body+48,120f+y,78f,130f,.34f,.16f, -b*.65f+g*31f-pose.secondary*2.2f))
                val fist=articulate("guardian",left,images,alpha,-a*18f+r*11f,a*4f-r*5f,calibration,painter,world=::world,worldAngle=turn)
                val grip=legacySocket("guardian",left,fist,images,calibration,.65f,.90f)
                val hammer=adjusted(RigPart("hammer",grip.x,grip.y,74f,158f,.50f,.70f,fist.angle-58f),fist.angle)
                val hammerTip=modularWeapon("guardian",hammer,images,alpha,calibration,painter,world=::world,worldAngle=turn)
                gripFingers("guardian",fist,images,alpha,calibration,painter,world=::world,worldAngle=turn)
                val guardHand=articulate("guardian",right,images,alpha,g*19f,-g*12f,calibration,painter,world=::world,worldAngle=turn)
                val hold=legacySocket("guardian",right,guardHand,images,calibration,.38f,.88f)
                val shield=adjusted(RigPart("shield",hold.x,hold.y,84f,115f,.50f,.68f,guardHand.angle*.65f),guardHand.angle)
                painter.add(shield)
                p("head_idle",body,107f+y,69f,75f,.5f,.80f,0f)
                cast=legacySocket("guardian",hammer,hammerTip,images,calibration,.50f,.13f)
                guardPoint=socket(shield,.50f,.44f)
                impact=Offset(body,158f+y)
            }
            EnemyKind.WITCH->{
                p("cloak_01",body,176f+y,156f,142f,.5f,.12f,b*.6f-r*1.5f+pose.secondary*2.1f)
                p("robe_01",body,176f+y,127f,132f,.5f,.12f,0f)
                p("torso_02",body,140f+y,85f,104f)
                val left=adjusted(RigPart("arm_01",body-27,111f+y,63f,101f,.72f,.12f,b*1.1f-a*10f+r*21f+pose.secondary*3.5f))
                val right=adjusted(RigPart("arm_02",body+27,111f+y,63f,101f,.28f,.12f,-b*.8f+g*76f-pose.secondary*5f))
                val fist=articulate("witch",left,images,alpha,-a*15f+r*9f,a*5f-r*4f,calibration,painter,world=::world,worldAngle=turn)
                val grip=legacySocket("witch",left,fist,images,calibration,.12f,.86f)
                val staff=adjusted(RigPart("staff_ice",grip.x,grip.y,45f,224f,.50f,.61f,fist.angle-17f),fist.angle)
                val staffTip=modularWeapon("witch",staff,images,alpha,calibration,painter,world=::world,worldAngle=turn)
                gripFingers("witch",fist,images,alpha,calibration,painter,world=::world,worldAngle=turn)
                val guardHand=articulate("witch",right,images,alpha,g*24f+pose.secondary*4f,-g*10f-pose.secondary*3f,calibration,painter,world=::world,worldAngle=turn)
                val head=adjusted(RigPart("head_idle",body,96f+y,43f,51f,.5f,.82f))
                val hood=adjusted(RigPart("hood_01",body,78f+y,89f,91f,.50f,.48f))
                // Both hood layers follow head edits. Preserve the original calibrated hood.
                val neutralHead=bodyBase?.let{base->bodyActual?.let{inheritPart(base,it,RigPart("head_idle",body,96f+y,43f,51f,.5f,.82f))}}?:RigPart("head_idle",body,96f+y,43f,51f,.5f,.82f)
                val attachedHood=inheritPart(neutralHead,head,hood)
                if("hood_back" in images&&"hood_front" in images){
                    painter.add(attachedHood.copy(id="hood_back"),"hood_01")
                    painter.add(head)
                    val front=calibration.adjust(prefix+"hood_front",attachedHood.copy(id="hood_front"),parentAngle=attachedHood.angle,world=::world,worldAngle=turn)
                    painter.add(front)
                }else{painter.add(head);painter.add(attachedHood)}

                cast=legacySocket("witch",staff,staffTip,images,calibration,.50f,.10f)
                guardPoint=legacySocket("witch",right,guardHand,images,calibration,.83f,.86f)
                impact=Offset(body,143f+y)
            }
        }
        painter.draw(this)
    }
    return RigAnchors(world(cast),world(impact),world(guardPoint?:impact))
}

/** Two real weapon halves attach to opposite ends of the original painted
 * shaft. No separate fingers or overlapping full staff is drawn over the fist. */
private fun DrawScope.heroWeaponHalves(
    hand:RigPart,staff:RigPart,images:Map<String,ImageBitmap>,cal:RigCalibration,painter:RigPainter,unit:Float
):RigPart {
    val id=staff.id
    if(id+"_tip" !in images||id+"_tail" !in images){
        painter.add(staff)
        return staff
    }
    val x=JointCatalog.heroGripX(hand.id)
    val top=hand.socket(images,x,JointCatalog.HERO_GRIP_TOP)
    val bottom=hand.socket(images,x,JointCatalog.HERO_GRIP_BOTTOM)
    val axis=bottom-top
    val angle=atan2(-axis.x,axis.y)*180f/PI.toFloat()
    val y=JointCatalog.gripY(id)
    val band=JointCatalog.gripBand(id)
    fun half(suffix:String,at:Offset,v:Float):RigPart {
        val item=staff.copy(id=id+"_"+suffix,x=at.x,y=at.y,px=.5f,py=v,angle=angle,mirror=false)
        return cal.adjust("mage/${item.id}",item,unit=unit,parentAngle=angle)
    }
    val upper=half("tip",top,y-band)
    val lower=half("tail",bottom,y+band)
    painter.add(upper)
    painter.add(lower)
    return upper
}

internal fun DrawScope.drawMageRig(images:Map<String,ImageBitmap>,width:Float,height:Float,pose:RigPose,staffId:String,handId:String,calibration:RigCalibration=RigCalibration(),drawWard:(Offset)->Unit={}):RigAnchors?{
    val gripId=if(handId=="cast_hand_gold"||handId=="cast_hand_royal")"grip_hand_gold" else "grip_hand_basic"
    if(!images.keys.containsAll(listOf(handId,gripId,staffId)))return null
    val alpha=1f-pose.fall*.58f
    val painter=RigPainter("mage",calibration,images,alpha)
    val rise=pose.release*height*.045f-pose.anticipation*height*.017f-pose.recoil*height*.021f
    val handH=min(height*.42f,width*.57f)
    val gripH=min(height*.34f,width*.45f)
    val staffH=min(height*.78f,width*1.35f)
    val angle=pose.sway*.45f-pose.release*8f+pose.anticipation*5f+pose.recoil*2f
    fun adjusted(p:RigPart,parentAngle:Float=0f)=calibration.adjust("mage/"+p.id,p,unit=width/300f,parentAngle=parentAngle)
    fun socket(p:RigPart,u:Float,v:Float)=calibration.socket("mage/"+p.id,p,images,u,v)
    val grip=adjusted(RigPart(gripId,width*.91f,height+height*.025f+pose.breathe*height*.003f-pose.release*height*.018f,width*.36f,gripH,.30f,.97f,angle,mirror=true))
    // The PNG already includes a short shaft. Align the independent staff to its centerline.
    // Restore the approved original right-arm silhouette and wrist pose.
    val fist=grip
    val gripPoint=socket(fist,JointCatalog.heroGripX(gripId),.22f)
    // Preserve the old overall weapon size, but its old free-position/angle
    // calibration must not pull the two ends away from the fixed hand shaft.
    val staffScale=calibration.profile["mage/$staffId"]?.scale?:1f
    val staff=RigPart(staffId,gripPoint.x,gripPoint.y,width*.30f*staffScale,staffH*staffScale,.50f,.61f,fist.angle)
    val staffTip=heroWeaponHalves(fist,staff,images,calibration,painter,width/300f)
    // Intact palm and painted short grip are in front of the join.
    painter.add(fist)
    val hand=adjusted(RigPart(handId,width*(.12f+pose.guard*.23f),height+height*.025f+pose.breathe*height*.004f-pose.guard*height*.13f-rise*.25f,width*.47f,handH,.30f,.95f,
        -pose.sway*.7f-pose.guard*12f))
    // Ward callback stays behind the raised hand, as in the original renderer.
    val wardPreview=socket(hand,.65f,.37f)-Offset(0f,height*.035f)
    drawWard(wardPreview)
    val palm=articulate("mage",hand,images,alpha,-pose.guard*9f,pose.guard*6f,calibration,painter,unit=width/300f)
    val ward=legacySocket("mage",hand,palm,images,calibration,.65f,.37f)-Offset(0f,height*.035f)
    painter.draw(this)
    return RigAnchors(legacySocket("mage",staff,staffTip,images,calibration,.50f,.10f),Offset(width*.50f,height*.82f),ward)
}


/** Trim only the long shaft below the retained grip; never mask the fingers.
 * The original wrist, palm and short shaft remain one indivisible sprite. */
internal fun cleanGripShaft(image:ImageBitmap,id:String):ImageBitmap {
    val bitmap=image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,true)?:return image
    val w=bitmap.width;val h=bitmap.height
    val left=if(id=="grip_hand_gold").665f else .665f
    val right=if(id=="grip_hand_gold").83f else .845f
    val pixels=IntArray(w*h)
    bitmap.getPixels(pixels,0,w,0,0,w,h)
    for(y in 0 until h){
        val v=y.toFloat()/h
        if(v<JointCatalog.HERO_GRIP_BOTTOM)continue
        for(x in 0 until w){
            val u=x.toFloat()/w
            if(u in left..right)pixels[y*w+x]=0
        }
    }
    bitmap.setPixels(pixels,0,w,0,0,w,h)
    return bitmap.asImageBitmap()
}
