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

/** A finite curved screen in front of the defender; no ground ring or enclosing dome. */
internal data class FrontWard(val center:Offset,val halfWidth:Float,val halfHeight:Float){
    val contact get()=center
    fun point(u:Float,v:Float)=center+Offset(u*halfWidth,v*halfHeight)
    fun outline():Path=Path().apply{
        fun at(u:Float,v:Float)=point(u,v)
        val p=at(-.84f,-.78f);moveTo(p.x,p.y)
        fun curve(a:Offset,b:Offset,c:Offset)=cubicTo(a.x,a.y,b.x,b.y,c.x,c.y)
        curve(at(-.46f,-1.05f),at(.46f,-1.05f),at(.84f,-.78f))
        curve(at(1.06f,-.42f),at(1.06f,.42f),at(.84f,.78f))
        curve(at(.46f,1.05f),at(-.46f,1.05f),at(-.84f,.78f))
        curve(at(-1.06f,.42f),at(-1.06f,-.42f),p)
        close()
    }
}
internal fun heroFrontWard(w:Float,h:Float,hand:Offset):FrontWard {
    val rx=min(w*.39f,h*.22f)
    val ry=rx*.84f
    return FrontWard(Offset((hand.x*.38f+w*.5f*.62f).coerceIn(rx,w-rx),
        (hand.y-ry*.48f).coerceIn(h*.28f+ry*.15f,h-ry)),rx,ry)
}
internal fun enemyFrontWard(feet:Offset,height:Float,hand:Offset,w:Float):FrontWard {
    val rx=min(w*.40f,height*.62f)
    val ry=height*.57f
    return FrontWard(Offset(feet.x*.83f+hand.x*.17f,feet.y-height*.53f),rx,ry)
}

internal fun DrawScope.drawFrontWard(ward:FrontWard,tint:Color,opacity:Float,time:Float,impact:Float=0f){
    val a=opacity.coerceIn(0f,1f)
    if(a<=.001f)return
    val shape=ward.outline()
    val r=ward.halfWidth
    val unit=(r*.014f).coerceAtLeast(.8f)
    val pi=PI.toFloat()
    clipPath(shape){
        // Curved translucent surface: cool edge refraction and irregular soft light.
        withTransform({translate(ward.center.x,ward.center.y);scale(r,ward.halfHeight,Offset.Zero)}){
            drawCircle(Brush.radialGradient(0f to tint.copy(alpha=.012f*a),.54f to tint.copy(alpha=.035f*a),
                .83f to tint.copy(alpha=.11f*a),1f to tint.copy(alpha=.30f*a),center=Offset.Zero,radius=1f),1.5f,Offset.Zero)
        }
        repeat(10){i->
            val x=sin(time*.8f+i*2.39f)*.84f
            val y=cos(time*.6f+i*1.77f)*.80f
            val p=ward.point(x,y)
            val radius=r*(.12f+i%3*.055f)
            val pulse=.3f+.7f*(.5f+.5f*sin(time*2f+i))
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.16f*a*pulse),Color.Transparent),p,radius),radius,p)
        }
        // The previous shield-impact treatment is preserved on the new contact surface.
        if(impact>0f){
            val q=impact.coerceIn(0f,1f)
            val point=ward.contact
            val fade=(1f-q)*a
            val radius=r*(.10f+q*.85f)
            val aspect=ward.halfHeight*2f/r*.57f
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
    // Diffuse edge with moving, broken glints. No continuous hard outline.
    drawPath(shape,tint.copy(alpha=.035f*a),style=Stroke(unit*12))
    drawPath(shape,tint.copy(alpha=.085f*a),style=Stroke(unit*5))
    repeat(14){i->
        val side=i%2
        val t=((i*.618034f+time*.09f)%1f)*2f-1f
        val p=if(side==0)ward.point(t,if(i%4==0)-.90f else .90f)
            else ward.point(if(i%4==1)-.93f else .93f,t*.78f)
        val pulse=.25f+.75f*(.5f+.5f*sin(time*4f+i*2f))
        val glow=unit*(5f+i%3*2f)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.48f*a*pulse),Color.Transparent),p,glow),glow,p)
        drawCircle(Color.White.copy(alpha=.68f*a*pulse),unit*.6f,p)
    }
}
