package com.tehnologydd.runeduel

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.math.*

/** Continuous deformation of the coherent front-facing dragon illustration.
 * Feet stay grounded, wings flex independently, and no separately painted neck is exposed.
 */
internal object DragonMesh {
    fun deform(u:Float,v:Float,pose:RigPose):Offset {
        val x=u-.5f
        val wing=((abs(x)-.13f)/.37f).coerceIn(0f,1f)
        val head=(1f-v/.55f).coerceIn(0f,1f)*(1f-wing)
        val grounded=(1f-v).coerceIn(0f,1f)
        val breathe=pose.breathe*.008f*grounded
        val open=pose.anticipation*.035f-pose.release*.044f+pose.breathe*.012f+pose.secondary*.014f
        val wingLift=wing*wing*grounded*(pose.breathe*.017f+pose.anticipation*.045f-pose.release*.038f+pose.secondary*.012f)
        val dx=x*wing*open*grounded + head*(pose.sway*.007f-pose.recoil*.023f+pose.secondary*.012f) + pose.fall*grounded*.075f + pose.lean*.003f*grounded
        val dy=breathe + wingLift + head*(pose.anticipation*.035f-pose.release*.043f+pose.recoil*.033f) + pose.fall*grounded*.16f
        return Offset(u+dx,v+dy)
    }
}
internal fun DrawScope.drawDragonMesh(image:ImageBitmap,feet:Offset,availableWidth:Float,availableHeight:Float,pose:RigPose):RigAnchors {
    val fit=min(availableWidth/image.width,availableHeight/image.height)
    val width=image.width*fit
    val height=image.height*fit
    val origin=feet-Offset(width/2,height)
    fun world(u:Float,v:Float):Offset {
        val p=DragonMesh.deform(u,v,pose)
        return origin+Offset(p.x*width,p.y*height)
    }
    val columns=24
    val rows=16
    val vertices=FloatArray((columns+1)*(rows+1)*2)
    var i=0
    for(y in 0..rows)for(x in 0..columns){
        val p=world(x.toFloat()/columns,y.toFloat()/rows)
        vertices[i++]=p.x;vertices[i++]=p.y
    }
    drawOval(androidx.compose.ui.graphics.Color.Black.copy(alpha=.27f),
        feet-Offset(width*.23f,height*.045f),androidx.compose.ui.geometry.Size(width*.46f,height*.09f))
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{
        alpha=((1f-pose.fall*.56f)*255).roundToInt().coerceIn(0,255)
    }
    drawIntoCanvas{canvas->
        canvas.nativeCanvas.drawBitmapMesh(image.asAndroidBitmap(),columns,rows,vertices,0,null,0,paint)
    }
    return RigAnchors(world(.50f,.34f),world(.50f,.57f),world(.50f,.52f))
}
