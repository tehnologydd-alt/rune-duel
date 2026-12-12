package com.tehnologydd.runeduel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal data class JointSpec(val elbowX:Float,val elbowY:Float,val wristX:Float,val wristY:Float,val reverse:Boolean=false)
internal object JointCatalog {
    fun spec(actor:String,id:String):JointSpec?=when(actor){
        "guardian"->when(id){
            "arm_01"->JointSpec(.38f,.48f,.63f,.81f)
            "arm_03"->JointSpec(.62f,.48f,.37f,.81f)
            "leg_front_left"->JointSpec(.49f,.35f,.43f,.78f)
            "leg_front_right"->JointSpec(.51f,.35f,.54f,.78f)
            else->null
        }
        "witch"->when(id){
            "arm_01"->JointSpec(.48f,.47f,.19f,.78f)
            "arm_02"->JointSpec(.53f,.47f,.80f,.78f)
            else->null
        }
        "mage"->when(id){
            "grip_hand_basic"->JointSpec(.40f,.77f,.56f,.40f,true)
            "grip_hand_gold"->JointSpec(.40f,.77f,.56f,.40f,true)
            "cast_hand_basic"->JointSpec(.33f,.78f,.49f,.48f,true)
            "cast_hand_gold"->JointSpec(.33f,.78f,.51f,.43f,true)
            "cast_hand_royal"->JointSpec(.36f,.78f,.54f,.44f,true)
            else->null
        }
        else->null
    }
    fun weapon(id:String)=id in setOf("staff_ice","staff_fire","staff_amethyst","staff_nature","staff_skull","hammer","spear")
    fun gripY(id:String)=if(id=="hammer").70f else .61f
    fun gripBand(id:String)=if(id=="hammer").075f else .055f
    const val HERO_GRIP_TOP=.12f
    const val HERO_GRIP_BOTTOM=.42f
    fun heroGripX(id:String)=if(id=="grip_hand_gold").735f else .755f
    fun segments(actor:String,id:String):List<String> = when{
        actor=="mage"&&id.startsWith("grip_hand_")->emptyList()
        actor=="witch"&&id=="hood_01"->listOf("hood_front")
        spec(actor,id)!=null->listOf(id+"_lower",id+"_hand")
        weapon(id)->listOf(id+"_tip",id+"_tail")
        else->emptyList()
    }
}
/** Keep full source canvas and coordinate system for every crop.
 * Overlap at the joints avoids holes when a limb is flexed.
 */
internal fun prepareJointLayers(actor:String,source:Map<String,ImageBitmap>):Map<String,ImageBitmap>{
    val out=source.toMutableMap()
    fun slice(image:ImageBitmap,low:Float,high:Float):ImageBitmap {
        val src=image.asAndroidBitmap()
        val w=src.width;val h=src.height
        val y0=(low.coerceIn(0f,1f)*h).toInt()
        val y1=(high.coerceIn(0f,1f)*h).toInt()
        val copy=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        if(y1>y0){
            val rect=Rect(0,y0,w,y1)
            Canvas(copy).drawBitmap(src,rect,rect,Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return copy.asImageBitmap()
    }
    for((id,im) in source){
        val j=JointCatalog.spec(actor,id)
        if(actor=="witch"&&id=="hood_01"){
            // Mask follows the gold rim of the original 178x179 hood. The dark
            // inside fabric stays behind the face; the embroidered crown stays above it.
            val src=im.asAndroidBitmap()
            val w=src.width;val h=src.height
            val mask=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val polygon=listOf(0f to 0f,1f to 0f,1f to .60f,.92f to .59f,.74f to .45f,.57f to .35f,.50f to .43f,.42f to .35f,.24f to .47f,.08f to .60f,0f to .64f)
            val path=Path().apply{moveTo(polygon[0].first*w,polygon[0].second*h);polygon.drop(1).forEach{(x,y)->lineTo(x*w,y*h)};close()}
            Canvas(mask).drawPath(path,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.WHITE})
            fun layer(mode:PorterDuff.Mode):ImageBitmap{
                val copy=src.copy(Bitmap.Config.ARGB_8888,true)?:return im
                Canvas(copy).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=PorterDuffXfermode(mode)})
                return copy.asImageBitmap()
            }
            out["hood_back"]=layer(PorterDuff.Mode.DST_OUT)
            out["hood_front"]=layer(PorterDuff.Mode.DST_IN)
            mask.recycle()
        }else if(j!=null&&!(actor=="mage"&&id.startsWith("grip_hand_"))){
            val overlap=.025f
            if(j.reverse){
                out[id+"_upper"]=slice(im,j.elbowY-overlap,1f)
                out[id+"_lower"]=slice(im,j.wristY-overlap,j.elbowY+overlap)
                out[id+"_hand"]=slice(im,0f,j.wristY+overlap)
            }else{
                out[id+"_upper"]=slice(im,0f,j.elbowY+overlap)
                out[id+"_lower"]=slice(im,j.elbowY-overlap,j.wristY+overlap)
                out[id+"_hand"]=slice(im,j.wristY-overlap,1f)
            }
        }else if(JointCatalog.weapon(id)){
            val y=JointCatalog.gripY(id);val band=JointCatalog.gripBand(id)
            out[id+"_tip"]=slice(im,0f,y-band+.006f)
            out[id+"_grip"]=slice(im,y-band,y+band)
            out[id+"_tail"]=slice(im,y+band-.006f,1f)
        }
    }
    return out
}
