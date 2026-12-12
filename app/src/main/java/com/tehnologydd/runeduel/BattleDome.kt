package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import com.tehnologydd.runeduel.domain.EnemyKind

internal object ArenaPerspective {
    fun feet(w:Float,h:Float)=Offset(w*.53f,h*.56f)
    fun rigHeight(w:Float,h:Float,dragon:Boolean=false)=min(h*.40f,w*.67f)*(if(dragon)1f else .82f)
    fun characterScale(kind:EnemyKind)=if(kind==EnemyKind.WITCH).85f else 1f
    fun enemyHeight(w:Float,h:Float,kind:EnemyKind)=rigHeight(w,h,kind==EnemyKind.DRAGON)*characterScale(kind)
    fun enemyFeet(w:Float,h:Float,kind:EnemyKind)=feet(w,h)-Offset(0f,if(kind==EnemyKind.WITCH)h*.025f else 0f)
    fun dragonBounds(w:Float,h:Float)=Size(w*.74f,h*.37f)
    fun spriteHeight(w:Float,h:Float,ratio:Float,dragon:Boolean=false)=min(h*.315f,w*.535f*ratio)*(if(dragon)1f else .82f)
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
    else DomeGeometry(feet,min(w*.45f,rigHeight*.85f),rigHeight*1.23f,rigHeight*.15f)

internal fun mageDome(w:Float,h:Float)=DomeGeometry(Offset(w*.5f,h*.98f),w*.53f,h*.74f,h*.12f)

/** Soft luminous membrane. No latitude/longitude grid or rigid solid outline. */
internal fun DrawScope.magicDome(d:DomeGeometry,tint:Color,opacity:Float,time:Float,front:Boolean,impact:Float=0f){
    val a=opacity.coerceIn(0f,1f)
    if(a<=.001f||d.radius<=0f||d.height<=0f)return
    val shape=d.silhouette()
    val unit=(d.radius*.012f).coerceAtLeast(.7f)
    val pi=PI.toFloat()
    fun rimPoint(t:Float):Offset {
        val angle=t*pi
        val ripple=1f+.007f*sin(t*23f+time*2.7f)+.004f*sin(t*47f-time*3f)
        return d.base+Offset(-cos(angle)*d.radius*ripple,-sin(angle)*d.height*ripple)
    }
    fun rim(start:Float,end:Float):Path=Path().apply{
        val p=rimPoint(start);moveTo(p.x,p.y)
        for(i in 1..32){val q=rimPoint(start+(end-start)*i/32f);lineTo(q.x,q.y)}
    }
    fun ground(start:Float,end:Float):Path=Path().apply{
        val p=d.surface(0f,start);moveTo(p.x,p.y)
        for(i in 1..40){val q=d.surface(0f,start+(end-start)*i/40f);lineTo(q.x,q.y)}
    }
    if(!front){
        drawOval(tint.copy(alpha=.045f*a),d.base-Offset(d.radius,d.depth),Size(d.radius*2,d.depth*2))
        drawPath(ground(pi,2*pi),tint.copy(alpha=.10f*a),style=Stroke(unit*7,cap=StrokeCap.Round))
        drawPath(ground(pi,2*pi),tint.copy(alpha=.28f*a),style=Stroke(unit*1.4f,cap=StrokeCap.Round))
        return
    }
    val center=d.base-Offset(0f,d.height*.48f)
    // Stretched radial light makes the centre nearly invisible; light accumulates at the shell.
    clipPath(shape){
        withTransform({translate(center.x,center.y);scale(d.radius,d.height*.57f,Offset.Zero)}){
            drawCircle(Brush.radialGradient(0f to Color.Transparent,.60f to tint.copy(alpha=.014f*a),
                .82f to tint.copy(alpha=.045f*a),.94f to tint.copy(alpha=.14f*a),
                1f to tint.copy(alpha=.21f*a),center=Offset.Zero,radius=1f),1.2f,Offset.Zero)
        }
        // Moving, diffuse caustics: soft islands of light, not drawn lines or mesh cells.
        repeat(12){i->
            val lat=.14f+(i%5)*.25f
            val lon=((i*.618034f+time*.035f)%1f)*pi
            val q=d.surface(lat,lon)
            val pulse=.25f+.75f*(.5f+.5f*sin(time*2.2f+i*1.73f))
            val r=d.radius*(.12f+(i%3)*.04f)
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.10f*a*pulse),tint.copy(alpha=.025f*a*pulse),Color.Transparent),q,r),r,q)
        }
        if(impact>0f){
            val q=impact.coerceIn(0f,1f)
            val point=d.surface(.52f,pi*.5f)
            val fade=(1f-q)*a
            val radius=d.radius*(.10f+q*.85f)
            val aspect=d.height/d.radius*.57f
            withTransform({translate(point.x,point.y);scale(1f,aspect,Offset.Zero)}){
                val wave=Brush.radialGradient(0f to Color.Transparent,.68f to Color.Transparent,
                    .84f to tint.copy(alpha=.10f*fade),.94f to tint.copy(alpha=.48f*fade),
                    1f to Color.Transparent,center=Offset.Zero,radius=radius)
                drawCircle(wave,radius,Offset.Zero)
            }
            val glow=d.radius*(.19f+q*.24f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=fade*.82f),tint.copy(alpha=fade*.45f),Color.Transparent),point,glow),glow,point)
            repeat(16){i->
                val theta=i*2*pi/16+sin(i*4.2f)*.17f
                val r=radius*(.8f+(i%4)*.08f)
                val pos=point+Offset(cos(theta)*r,sin(theta)*r*aspect)
                drawCircle(tint.copy(alpha=fade*.65f),unit*(.45f+i%3*.25f),pos)
            }
        }
    }
    // Multiple low-alpha strokes approximate a diffuse bloom, never a hard blue wireframe.
    val edge=rim(0f,1f)
    drawPath(edge,tint.copy(alpha=.045f*a),style=Stroke(unit*15,cap=StrokeCap.Round))
    drawPath(edge,tint.copy(alpha=.11f*a),style=Stroke(unit*7,cap=StrokeCap.Round))
    drawPath(edge,tint.copy(alpha=.20f*a),style=Stroke(unit*2.4f,cap=StrokeCap.Round))
    for(i in 0..6){
        val start=(i*.173f+time*.055f)%1f
        val end=min(1f,start+.06f+(i%3)*.025f)
        val p=.32f+.68f*(.5f+.5f*sin(time*3f+i*2f))
        val segment=rim(start,end)
        drawPath(segment,tint.copy(alpha=.24f*a*p),style=Stroke(unit*5,cap=StrokeCap.Round))
        drawPath(segment,Color.White.copy(alpha=.55f*a*p),style=Stroke(unit*.9f,cap=StrokeCap.Round))
    }
    val foot=ground(0f,pi)
    drawPath(foot,tint.copy(alpha=.10f*a),style=Stroke(unit*8,cap=StrokeCap.Round))
    drawPath(foot,tint.copy(alpha=.28f*a),style=Stroke(unit*1.8f,cap=StrokeCap.Round))
    // Rising edge sparks follow the curved surface, with individual fading lifetimes.
    repeat(26){i->
        val t=((i*.618034f+time*(.055f+i%3*.016f))%1f)
        val q=rimPoint(t)+Offset(sin(i*7f+time)*unit*2,cos(i*4f+time)*unit*2)
        val fade=sin(t*pi).coerceAtLeast(0f)*a*(.4f+.6f*(.5f+.5f*sin(time*4f+i)))
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=fade*.42f),Color.Transparent),q,unit*3),unit*3,q)
        drawCircle(Color.White.copy(alpha=fade*.65f),unit*.55f,q)
    }
}


internal fun defenseLift(phase:Float):Float {
    fun ease(t:Float):Float {val x=t.coerceIn(0f,1f);return x*x*(3f-2f*x)}
    return ease(phase/.22f)*ease((1f-phase)/.18f)
}
internal fun frontalOpacity(phase:Float):Float {
    fun ease(t:Float):Float {val x=t.coerceIn(0f,1f);return x*x*(3f-2f*x)}
    return ease((phase-.17f)/.16f)*ease((1f-phase)/.24f)
}

/** A vertical front half-cylinder rooted on the arena floor.
 * Both horizontal edges have the same projected arc: no taper, cap or rear wall.
 * u is the angular coordinate (-1..1); v is height above the ground (0..1).
 */
internal data class FrontWard(val base:Offset,val halfWidth:Float,val height:Float,val depth:Float,val topDepth:Float=depth){
    fun point(u:Float,v:Float):Offset {
        val angle=u.coerceIn(-1f,1f)*1.12f
        return base+Offset(halfWidth*sin(angle)/sin(1.12f),(depth+(topDepth-depth)*v)*(cos(angle)-cos(1.12f))/(1f-cos(1.12f))-height*v)
    }
    val contact get()=point(0f,.54f)
    fun arc(v:Float,start:Float=-1f,end:Float=1f):Path=Path().apply{
        val p=point(start,v);moveTo(p.x,p.y)
        for(i in 1..32){val q=point(start+(end-start)*i/32f,v);lineTo(q.x,q.y)}
    }
    fun outline(growth:Float=1f):Path=Path().apply{
        val p=point(-1f,0f);moveTo(p.x,p.y)
        for(i in 1..32){val q=point(-1f+2f*i/32f,0f);lineTo(q.x,q.y)}
        for(i in 0..32){val q=point(1f-2f*i/32f,growth);lineTo(q.x,q.y)}
        close()
    }
}
internal fun heroFrontWard(w:Float,h:Float,hand:Offset,neckY:Float=h*.40f):FrontWard {
    // Approved water wall: full width, floor anchored, middle of crest at neck level.
    val baseY=h*.89f
    val crest=neckY.coerceIn(h*.24f,h*.51f)
    val topCurve=h*.024f
    return FrontWard(Offset(w*.5f,baseY),w*.485f,baseY-crest+topCurve,-h*.012f,topCurve)
}
internal fun enemyFrontWard(feet:Offset,height:Float,hand:Offset,w:Float):FrontWard {
    val rx=min(w*.43f,height*.68f)
    return FrontWard(feet+Offset(0f,height*.035f),rx,height*1.18f,height*.075f)
}

/** Zero opacity at the sides and the top. The floor stays anchored. */
internal fun curtainSideFade(u:Float):Float {
    val t=((1f-abs(u))/.30f).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}
internal fun curtainTopFade(v:Float):Float {
    val t=((1f-v)/.42f).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}

internal fun DrawScope.drawFrontWard(ward:FrontWard,tint:Color,opacity:Float,time:Float,impact:Float=0f,growth:Float=1f){
    val a=opacity.coerceIn(0f,1f)
    val g=growth.coerceIn(0f,1f)
    if(a<=.001f||g<=.001f)return
    val r=ward.halfWidth
    val unit=(r*.014f).coerceAtLeast(.8f)
    val pi=PI.toFloat()

    // A single continuous water-like membrane, never separate vertical strips.
    val shape=ward.outline(g)
    val water=Color(0xFF20C5E5)
    val tone=lerp(tint,water,.42f)
    val bottom=ward.point(0f,0f).y
    val top=ward.point(0f,g).y
    val extent=(bottom-top).coerceAtLeast(1f)
    clipPath(shape){
        drawPath(shape,Brush.verticalGradient(
            0f to tone.copy(alpha=.045f*a),.11f to tone.copy(alpha=.17f*a),
            .34f to tone.copy(alpha=.23f*a),.72f to tone.copy(alpha=.25f*a),
            .94f to tone.copy(alpha=.32f*a),1f to tone.copy(alpha=.48f*a),
            startY=top,endY=bottom))
        drawPath(shape,Brush.horizontalGradient(
            0f to tint.copy(alpha=.27f*a),.08f to tint.copy(alpha=.08f*a),
            .26f to Color.Transparent,.74f to Color.Transparent,
            .92f to tint.copy(alpha=.08f*a),1f to tint.copy(alpha=.27f*a),
            startX=ward.base.x-r,endX=ward.base.x+r))
        // Broad, smoothly curved streams of refraction. Asymmetric, moving,
        // with diffuse falloff and no lattice or rigid parallel lines.
        repeat(9){i->
            val phase=time*.19f+i*1.73f
            val band=((i*.143f+time*.043f)%1f)*g
            val wave=Path().apply{
                for(j in 0..48){
                    val u=-1f+2f*j/48f
                    val v=band+g*(.095f*sin(u*3.4f+phase)+.043f*sin(u*6.8f-phase*.63f))
                    val q=ward.point(u,v)
                    if(j==0)moveTo(q.x,q.y) else lineTo(q.x,q.y)
                }
            }
            val flicker=.55f+.45f*sin(time*1.8f+i*2.2f)
            val glow=(.025f+.035f*flicker)*a
            drawPath(wave,tint.copy(alpha=glow),style=Stroke(unit*10,cap=StrokeCap.Round))
            drawPath(wave,tone.copy(alpha=glow*1.8f),style=Stroke(unit*3.6f,cap=StrokeCap.Round))
            drawPath(wave,Color.White.copy(alpha=glow*.95f),style=Stroke(unit*.7f,cap=StrokeCap.Round))
        }
        repeat(16){i->
            val u=sin(i*2.39f+time*.23f)*.96f
            val v=((i*.618034f+time*.035f)%1f)*g
            val q=ward.point(u,v)
            val radius=r*(.13f+i%3*.06f)
            val pulse=.4f+.6f*(.5f+.5f*sin(time*2.3f+i))
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.13f*a*pulse),Color.Transparent),q,radius),radius,q)
        }
        repeat(34){i->
            val u=sin(i*2.399f+time*.075f)*.97f
            val v=((i*.618034f+time*.052f)%1f)*g
            val q=ward.point(u,v)
            val pulse=.3f+.7f*(.5f+.5f*sin(time*4f+i*2f))
            drawCircle(Color.White.copy(alpha=.36f*a*pulse),unit*(.25f+i%3*.13f),q)
        }
    }
    // Full-width luminous floor contact, continuous side edges.
    val floor=ward.arc(0f)
    for(side in listOf(-1f,1f)){
        val low=ward.point(side,0f);val high=ward.point(side,g)
        val edge=Brush.verticalGradient(0f to tint.copy(alpha=.12f*a),
            .24f to tint.copy(alpha=.55f*a),1f to tint.copy(alpha=.96f*a),
            startY=high.y,endY=low.y)
        drawLine(tint.copy(alpha=.08f*a),low,high,unit*14,cap=StrokeCap.Round)
        drawLine(edge,low,high,unit*3.8f,cap=StrokeCap.Round)
        drawLine(edge,low,high,unit*.9f,cap=StrokeCap.Round)
    }
    drawPath(floor,tint.copy(alpha=.12f*a),style=Stroke(unit*17,cap=StrokeCap.Round))
    drawPath(floor,tint.copy(alpha=.36f*a),style=Stroke(unit*5,cap=StrokeCap.Round))
    drawPath(floor,Color.White.copy(alpha=.77f*a),style=Stroke(unit*1.15f,cap=StrokeCap.Round))

    // Short, tapered rays emerge only from the water crest, never from the floor.
    val crest=ward.arc(g)
    drawPath(crest,tint.copy(alpha=.10f*a),style=Stroke(unit*11,cap=StrokeCap.Round))
    drawPath(crest,tint.copy(alpha=.23f*a),style=Stroke(unit*2.2f,cap=StrokeCap.Round))
    repeat(25){i->
        val u=-1f+2f*i/24f
        val pulse=.45f+.55f*(.5f+.5f*sin(time*3.7f+i*2.39f))
        val low=ward.point(u,g)
        val length=extent*(.045f+.12f*pulse)
        val high=low+Offset(sin(time*1.7f+i*1.4f)*unit*3.5f,-length)
        val ray=Brush.verticalGradient(0f to Color.Transparent,
            .48f to tint.copy(alpha=.055f*a*pulse),1f to tint.copy(alpha=.62f*a*pulse),
            startY=high.y,endY=low.y)
        drawLine(ray,low,high,unit*4.5f,cap=StrokeCap.Round)
        drawLine(ray,low,high,unit*.7f,cap=StrokeCap.Round)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.65f*a*pulse),tint.copy(alpha=.18f*a*pulse),Color.Transparent),low,unit*5),unit*5,low)
    }

    // Keep the approved contact flash, expanding ripple and sparks intact.
    run {
        // The previous shield-impact treatment is preserved on the new contact surface.
        if(impact>0f){
            val q=impact.coerceIn(0f,1f)
            val point=ward.contact
            val fade=(1f-q)*a
            val radius=r*(.10f+q*.85f)
            val aspect=(ward.height/r*.40f).coerceIn(.65f,1.25f)
            withTransform({translate(point.x,point.y);scale(1f,aspect,Offset.Zero)}){
                val wave=Brush.radialGradient(0f to Color.Transparent,.68f to Color.Transparent,
                    .84f to tint.copy(alpha=.10f*fade),.94f to tint.copy(alpha=.48f*fade),
                    1f to Color.Transparent,center=Offset.Zero,radius=radius)
                drawCircle(wave,radius,Offset.Zero)
            }
            val glow=r*(.19f+q*.24f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=fade*.82f),tint.copy(alpha=fade*.45f),Color.Transparent),point,glow),glow,point)
            repeat(16){i->
                val theta=i*2*pi/16+sin(i*4.2f)*.17f
                val rr=radius*(.8f+(i%4)*.08f)
                val pos=point+Offset(cos(theta)*rr,sin(theta)*rr*aspect)
                drawCircle(tint.copy(alpha=fade*.65f),unit*(.45f+i%3*.25f),pos)
            }
        }
    }
}
internal fun frontalGrowth(phase:Float):Float {
    val t=((phase-.17f)/.23f).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}
