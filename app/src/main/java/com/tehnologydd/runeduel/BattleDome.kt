package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

internal object ArenaPerspective {
    fun feet(w:Float,h:Float)=Offset(w*.53f,h*.56f)
    fun rigHeight(w:Float,h:Float)=min(h*.40f,w*.67f)
    fun dragonBounds(w:Float,h:Float)=Size(w*.74f,h*.37f)
    fun spriteHeight(w:Float,h:Float,ratio:Float)=min(h*.315f,w*.535f*ratio)
}
internal data class DomeGeometry(val base:Offset,val radius:Float,val height:Float,val depth:Float){
    // Hemisphere projected onto the arena plane. Latitude 0 is the ground rim.
    fun surface(latitude:Float,longitude:Float):Offset {
        val ring=cos(latitude)
        return base+Offset(radius*ring*cos(longitude),-height*sin(latitude)+depth*ring*sin(longitude))
    }
    val apex get()=base-Offset(0f,height)
    fun silhouette():Path=Path().apply{
        moveTo(base.x-radius,base.y)
        cubicTo(base.x-radius,base.y-height*.57f,base.x-radius*.55f,apex.y,apex.x,apex.y)
        cubicTo(base.x+radius*.55f,apex.y,base.x+radius,base.y-height*.57f,base.x+radius,base.y)
        cubicTo(base.x+radius,base.y+depth*1.33f,base.x-radius,base.y+depth*1.33f,base.x-radius,base.y)
        close()
    }
}
internal fun enemyDome(feet:Offset,rigHeight:Float,w:Float,h:Float,dragon:Boolean):DomeGeometry =
    if(dragon) DomeGeometry(feet,min(w*.43f,rigHeight*1.03f),rigHeight*1.15f,rigHeight*.15f)
    else DomeGeometry(feet,min(w*.45f,rigHeight*.74f),rigHeight*1.18f,rigHeight*.14f)

internal fun mageDome(w:Float,h:Float)=DomeGeometry(Offset(w*.5f,h*.98f),w*.53f,h*.74f,h*.12f)

/** Back hemisphere is drawn before the character; front shell after it. */
internal fun DrawScope.magicDome(d:DomeGeometry,tint:Color,opacity:Float,time:Float,front:Boolean,impact:Float=0f){
    val a=opacity.coerceIn(0f,1f)
    if(a<=.001f||d.radius<=0f||d.height<=0f)return
    val shape=d.silhouette()
    val width=(d.radius*.009f).coerceAtLeast(.7f)
    val pi=PI.toFloat()
    fun arc(lat:Float,start:Float,end:Float):Path=Path().apply{
        val p=d.surface(lat,start);moveTo(p.x,p.y)
        for(i in 1..36){val q=d.surface(lat,start+(end-start)*i/36f);lineTo(q.x,q.y)}
    }
    fun meridian(lon:Float):Path=Path().apply{
        val p=d.surface(0f,lon);moveTo(p.x,p.y)
        for(i in 1..20){val q=d.surface(pi*.5f*i/20f,lon);lineTo(q.x,q.y)}
    }
    val lo=if(front)0f else pi
    val hi=lo+pi
    if(!front){
        drawOval(Brush.radialGradient(listOf(tint.copy(alpha=.15f*a),Color.Transparent),d.base,d.radius),
            d.base-Offset(d.radius,d.depth),Size(d.radius*2,d.depth*2))
        drawPath(arc(0f,lo,hi),tint.copy(alpha=.65f*a),style=Stroke(width*1.6f))
        for(i in 1..5)drawPath(meridian(lo+pi*i/6),tint.copy(alpha=.16f*a),style=Stroke(width))
        return
    }
    // Fresnel-like edge, translucent interior and animated longitude/latitude lattice.
    drawPath(shape,Brush.radialGradient(listOf(Color.Transparent,tint.copy(alpha=.035f*a),tint.copy(alpha=.19f*a)),
        d.base-Offset(0f,d.height*.45f),max(d.radius,d.height)*1.05f))
    drawPath(shape,tint.copy(alpha=.10f*a),style=Stroke(width*8))
    drawPath(shape,tint.copy(alpha=.26f*a),style=Stroke(width*3))
    drawPath(shape,tint.copy(alpha=.84f*a),style=Stroke(width))
    drawPath(arc(0f,lo,hi),Color.White.copy(alpha=.75f*a),style=Stroke(width*1.5f))
    clipPath(shape){
        for(i in 1..4){
            val lat=i*pi/10
            drawPath(arc(lat,lo,hi),tint.copy(alpha=.26f*a),style=Stroke(width*.8f))
        }
        for(i in 0..6){
            val lon=pi*i/6
            drawPath(meridian(lon),tint.copy(alpha=.28f*a),style=Stroke(width*.8f))
        }
        // Small luminous nodes drift on the curved shell, not across the body.
        repeat(22){i->
            val lat=(.12f+(i%6)*.19f).coerceAtMost(1.48f)
            val lon=((i*.618034f+time*.065f)%1f)*pi
            val q=d.surface(lat,lon)
            val shimmer=.35f+.65f*(.5f+.5f*sin(time*2.1f+i))
            drawCircle(tint.copy(alpha=.14f*a*shimmer),width*3,q)
            drawCircle(Color.White.copy(alpha=.8f*a*shimmer),width*.85f,q)
        }
        // Spherical shock front centred on the front-facing point of impact.
        if(impact in 0f..1f && impact>0f){
            val q=impact
            val point=d.surface(.52f,pi*.5f)
            val fade=(1f-q)*a
            for(i in 0..2){
                val f=(q-i*.12f).coerceAtLeast(0f)
                if(f>0f)drawOval(tint.copy(alpha=fade*(.85f-i*.17f)),
                    point-Offset(d.radius*f,d.height*f*.65f),Size(d.radius*f*2,d.height*f*1.3f),style=Stroke(width*(3-i*.6f)))
            }
            val glow=d.radius*(.13f+q*.28f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=fade*.7f),tint.copy(alpha=fade*.38f),Color.Transparent),point,glow),glow,point)
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.8f*a),tint.copy(alpha=.28f*a),Color.Transparent),d.apex,d.radius*.12f),d.radius*.12f,d.apex)
}
