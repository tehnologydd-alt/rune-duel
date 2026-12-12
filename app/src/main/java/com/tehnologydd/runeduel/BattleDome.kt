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
internal data class FrontWard(val base:Offset,val halfWidth:Float,val height:Float,val depth:Float){
    fun point(u:Float,v:Float):Offset {
        val angle=u.coerceIn(-1f,1f)*1.12f
        return base+Offset(halfWidth*sin(angle)/sin(1.12f),depth*(cos(angle)-cos(1.12f))/(1f-cos(1.12f))-height*v)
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
internal fun heroFrontWard(w:Float,h:Float,hand:Offset):FrontWard {
    // First person: the wall is on the visible floor ahead of the player,
    // and the top extends above the viewpoint, without following the hand in Y.
    return FrontWard(Offset(w*.5f,h*.91f),w*.43f,h*.64f,-h*.038f)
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

    // A translucent wall made from overlapping vertical light volumes.
    // There is deliberately no silhouette clipping, top arc or side stroke.
    for(i in 0..36){
        val u=-1f+2f*i/36f
        val fade=curtainSideFade(u)
        if(fade<=.001f)continue
        val low=ward.point(u,0f)
        val variation=.86f+.14f*sin(time*2.1f+i*.73f)
        val high=ward.point(u,g*variation)
        val width=r*(.075f+.026f*(.5f+.5f*sin(i*2.4f+time)))
        val glow=.035f*a*fade
        val brush=Brush.verticalGradient(
            0f to Color.Transparent,.22f to tint.copy(alpha=glow*.35f),
            .60f to tint.copy(alpha=glow),1f to tint.copy(alpha=glow*1.35f),
            startY=high.y,endY=low.y)
        drawLine(brush,low,high,width,cap=StrokeCap.Round)
    }

    // Uneven, upward shimmering rays, tapering into transparent air.
    repeat(24){i->
        val u=-.96f+1.92f*i/23f
        val side=curtainSideFade(u)
        val pulse=.35f+.65f*(.5f+.5f*sin(time*3.7f+i*2.39f))
        val length=g*(.65f+.35f*(.5f+.5f*sin(i*1.77f+time*1.4f)))
        val low=ward.point(u,0f)
        val high=ward.point(u,length)
        val strength=a*side*pulse
        if(strength>.001f){
            val ray=Brush.verticalGradient(
                0f to Color.Transparent,.20f to tint.copy(alpha=.035f*strength),
                .55f to tint.copy(alpha=.19f*strength),
                1f to tint.copy(alpha=.38f*strength),startY=high.y,endY=low.y)
            val wide=unit*(3f+i%3)
            drawLine(ray,low,high,wide,cap=StrokeCap.Round)
            drawLine(ray,low,high,unit*.65f,cap=StrokeCap.Round)
        }
    }

    // The only anchored edge is the open arc on the stone floor, fading at its ends.
    for(i in 0..23){
        val u=-1f+2f*i/24f
        val next=-1f+2f*(i+1)/24f
        val light=curtainSideFade((u+next)*.5f)*a
        val path=ward.arc(0f,u,next)
        drawPath(path,tint.copy(alpha=.065f*light),style=Stroke(unit*10,cap=StrokeCap.Round))
        drawPath(path,tint.copy(alpha=.26f*light),style=Stroke(unit*1.7f,cap=StrokeCap.Round))
    }
    repeat(30){i->
        val u=sin(i*2.399f)*.98f
        val t=(i*.618034f+time*(.12f+i%3*.035f))%1f
        val p=ward.point(u,t*g)
        val fade=curtainSideFade(u)*curtainTopFade(t)*sin(t*pi).coerceAtLeast(0f)*a
        val shimmer=.4f+.6f*(.5f+.5f*sin(time*4f+i*2f))
        val glow=unit*(3f+i%3*2f)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=fade*.42f*shimmer),Color.Transparent),p,glow),glow,p)
        drawCircle(Color.White.copy(alpha=fade*.65f*shimmer),unit*.55f,p)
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
