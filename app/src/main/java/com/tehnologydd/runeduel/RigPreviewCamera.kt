package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.*

internal data class RigPreviewCamera(val zoom:Float=1f,val pan:Offset=Offset.Zero){
    fun project(point:Offset,center:Offset)=center+pan+(point-center)*zoom
    fun unproject(point:Offset,center:Offset)=center+(point-center-pan)/zoom
    fun transform(multiplier:Float,panDelta:Offset,anchor:Offset,center:Offset):RigPreviewCamera{
        val next=(zoom*multiplier).coerceIn(.35f,8f)
        val source=unproject(anchor,center)
        return RigPreviewCamera(next,anchor+panDelta-center-(source-center)*next)
    }
    fun centerOn(point:Offset,center:Offset)=copy(pan=(center-point)*zoom)
    companion object {
        fun fit(bounds:Rect,width:Float,height:Float,padding:Float=.86f):RigPreviewCamera{
            val z=min(width/bounds.width.coerceAtLeast(1f),height/bounds.height.coerceAtLeast(1f))
            return RigPreviewCamera((z*padding).coerceIn(.35f,8f)).centerOn(bounds.center,Offset(width/2,height/2))
        }
    }
}
internal fun unionRigBounds(a:Rect?,b:Rect):Rect =
    if(a==null)b else Rect(min(a.left,b.left),min(a.top,b.top),max(a.right,b.right),max(a.bottom,b.bottom))

/** Inspect only once when the artwork changes; transparent margins do not affect fit. */
internal fun spriteAlphaBounds(image:ImageBitmap):Rect? {
    val bmp=image.asAndroidBitmap()
    val w=bmp.width;val h=bmp.height
    val row=IntArray(w)
    var l=w;var r=-1;var t=h;var b=-1
    for(y in 0 until h){
        bmp.getPixels(row,0,w,0,y,w,1)
        for(x in 0 until w)if((row[x] ushr 24)>12){
            l=min(l,x);r=max(r,x);t=min(t,y);b=max(b,y)
        }
    }
    if(r<l||b<t)return null
    return Rect(l.toFloat()/w,t.toFloat()/h,(r+1f)/w,(b+1f)/h)
}
internal fun renderedRigBounds(part:RigPart,images:Map<String,ImageBitmap>,alpha:Rect,world:(Offset)->Offset):Rect{
    val corners=listOf(alpha.topLeft,alpha.topRight,alpha.bottomLeft,alpha.bottomRight).map{world(part.socket(images,it.x,it.y))}
    return Rect(corners.minOf{it.x},corners.minOf{it.y},corners.maxOf{it.x},corners.maxOf{it.y})
}
internal object RigEditLocks {
    fun change(profile:RigProfile,key:String,value:RigAdjustment):RigProfile =
        if(profile[key]?.locked==true)profile else profile+(key to value.bounded())
    fun toggle(profile:RigProfile,key:String):RigProfile {
        val old=profile[key]?:RigAdjustment()
        return profile+(key to old.copy(locked=!old.locked))
    }
    fun setAll(profile:RigProfile,keys:Collection<String>,locked:Boolean):RigProfile=
        profile+keys.associateWith{(profile[it]?:RigAdjustment()).copy(locked=locked)}
    fun resetUnlocked(profile:RigProfile)=profile.filterValues{it.locked}
}
