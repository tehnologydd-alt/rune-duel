package com.tehnologydd.runeduel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Polygon masks are in the source PNG's normalized coordinates. Both outputs retain
 * the original dimensions, so they align exactly under the existing arm transform.
 * No generated finger geometry or destructive modifications to the installed pack.
 */
internal object GripMasks {
    fun forPart(actor:String,id:String):List<Pair<Float,Float>>?=when {
        actor=="mage"&&id=="grip_hand_basic"->listOf(
            .61f to .045f,.76f to .028f,.85f to .055f,.95f to .105f,.96f to .21f,
            .92f to .29f,.86f to .35f,.76f to .36f,.70f to .31f,.71f to .21f,
            .75f to .15f,.69f to .12f,.60f to .10f)
        actor=="mage"&&id=="grip_hand_gold"->listOf(
            .60f to .04f,.76f to .03f,.90f to .07f,.98f to .15f,.96f to .27f,
            .88f to .36f,.74f to .38f,.68f to .32f,.71f to .23f,.73f to .15f,.63f to .12f)
        actor=="guardian"&&id=="arm_01"->listOf(
            .40f to .81f,.53f to .79f,.66f to .79f,.78f to .84f,.80f to .94f,
            .70f to .99f,.49f to .98f,.39f to .92f)
        actor=="witch"&&id=="arm_01"->listOf(
            .06f to .79f,.19f to .77f,.31f to .82f,.32f to .91f,.28f to .98f,
            .13f to .99f,.04f to .91f)
        else->null
    }
    fun center(actor:String,id:String):Pair<Float,Float> = when(actor){
        "mage"->.80f to .20f
        "guardian"->.60f to .90f
        else->.18f to .89f
    }
}
internal fun prepareGripLayers(actor:String,source:Map<String,ImageBitmap>):Map<String,ImageBitmap> {
    val result=source.toMutableMap()
    for((id,original) in source){
        if(actor=="mage"&&id.startsWith("grip_hand_")){
            // The approved hand is one bitmap, including all fingers and the short held shaft.
            result[id]=cleanGripShaft(original,id)
            continue
        }
        val polygon=GripMasks.forPart(actor,id)?:continue
        val image=original
        val bitmap=image.asAndroidBitmap()
        val w=bitmap.width;val h=bitmap.height
        val mask=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val path=Path().apply{
            moveTo(polygon.first().first*w,polygon.first().second*h)
            polygon.drop(1).forEach{(x,y)->lineTo(x*w,y*h)}
            close()
        }
        Canvas(mask).drawPath(path,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.WHITE})
        fun layer(mode:PorterDuff.Mode):ImageBitmap {
            val copy=bitmap.copy(Bitmap.Config.ARGB_8888,true)?:return image
            Canvas(copy).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=PorterDuffXfermode(mode)})
            return copy.asImageBitmap()
        }
        result[id]=layer(PorterDuff.Mode.DST_OUT)
        result[id+"_fingers"]=layer(PorterDuff.Mode.DST_IN)
        mask.recycle()
    }
    return prepareJointLayers(actor,result)
}
