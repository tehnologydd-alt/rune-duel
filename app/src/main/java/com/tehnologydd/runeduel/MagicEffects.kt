package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.tehnologydd.runeduel.domain.*
import kotlin.math.*

internal enum class SpellVisual { FIREBALL, EMBERS, BREATH, HEAT, BITE, HAMMER, QUAKE, ICE, BLIZZARD, DRAIN, LIGHTNING, ARCANE, STRIKE, CHAOS }
internal object SpellVisuals {
    const val RELEASE=.26f
    const val CONTACT=.59f
    fun progress(p:Float)=((p-RELEASE)/(CONTACT-RELEASE)).coerceIn(0f,1f)
    // Shared by the 2D aura and real 3D light. No change to impact timing.
    fun sourceGlow(p:Float):Float{
        if(p<=0f||p>=CONTACT)return 0f
        val q=if(p<RELEASE)p/RELEASE else 1f-(p-RELEASE)/(CONTACT-RELEASE)
        val t=q.coerceIn(0f,1f)
        return t*t*(3f-2f*t)
    }
    fun choose(e:BattleEffect,enemy:EnemyKind):SpellVisual {
        val label=e.label.lowercase()
        if(e.fromEnemy)return when(enemy){
            EnemyKind.DRAGON->when{
                "углей" in label->SpellVisual.EMBERS
                "пламя" in label->SpellVisual.BREATH
                "жара" in label->SpellVisual.HEAT
                "укус" in label->SpellVisual.BITE
                else->SpellVisual.FIREBALL
            }
            EnemyKind.GUARDIAN->if("обвал" in label)SpellVisual.QUAKE else SpellVisual.HAMMER
            EnemyKind.WITCH->when{
                "похищение" in label->SpellVisual.DRAIN
                "буря" in label->SpellVisual.BLIZZARD
                else->SpellVisual.ICE
            }
        }
        return when{
            "хаоса" in label->SpellVisual.CHAOS
            e.kind==EffectKind.LIGHTNING->SpellVisual.LIGHTNING
            e.kind==EffectKind.ICE->SpellVisual.ICE
            e.kind==EffectKind.STRIKE->SpellVisual.STRIKE
            e.kind==EffectKind.CONTROL->SpellVisual.ARCANE
            else->SpellVisual.FIREBALL
        }
    }
}
private data class VfxPalette(val dark:Color,val light:Color,val core:Color)
private fun SpellVisual.palette():VfxPalette=when(this){
    SpellVisual.FIREBALL,SpellVisual.EMBERS,SpellVisual.BREATH,SpellVisual.HEAT,SpellVisual.BITE->
        VfxPalette(Color(0xFFDA3010),Color(0xFFFF972C),Color(0xFFFFEBC4))
    SpellVisual.ICE,SpellVisual.BLIZZARD->VfxPalette(Color(0xFF2876D8),Color(0xFF64DFFF),Color(0xFFE9FCFF))
    SpellVisual.DRAIN,SpellVisual.ARCANE,SpellVisual.CHAOS->VfxPalette(Color(0xFF7C26C4),Color(0xFFCB76FF),Color(0xFFF6D9FF))
    SpellVisual.LIGHTNING->VfxPalette(Color(0xFF7A62F0),Color(0xFFFFDA65),Color(0xFFFFFFF0))
    else->VfxPalette(Color(0xFF96623D),Color(0xFFFFBE72),Color(0xFFFFF0C7))
}
private fun rand(i:Int):Float {val x=sin(i*12.9898+78.233)*43758.5453;return (x-floor(x)).toFloat()}
private fun direction(a:Offset,b:Offset):Offset {
    val d=b-a;val l=sqrt(d.x*d.x+d.y*d.y).coerceAtLeast(.01f)
    return d/l
}
private fun radial(a:Float)=Offset(cos(a),sin(a))
private fun smoothVfx(x:Float):Float{val t=x.coerceIn(0f,1f);return t*t*(3f-2f*t)}
private fun DrawScope.glow(p:Offset,r:Float,c:Color,a:Float){
    if(r<=.01f||a<=.001f)return
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha=a.coerceIn(0f,1f)),c.copy(alpha=(a*.27f).coerceIn(0f,1f)),Color.Transparent),p,r),r,p)
}
/** Compact additive halo on the real 3D cast socket, not a second projectile. */
internal fun DrawScope.drawSocketMagic(at:Offset,kind:EnemyKind,charge:Float,time:Float,rigHeight:Float){
    val idle=if(kind==EnemyKind.DRAGON)0f else .15f
    val power=(idle+charge*.85f).coerceIn(0f,1f)
    if(power<=.001f)return
    val tint=when(kind){
        EnemyKind.DRAGON->Color(0xFFFF7929)
        EnemyKind.GUARDIAN->Color(0xFF58FFD3)
        EnemyKind.WITCH->Color(0xFF82DAFF)
    }
    val radius=(rigHeight*(.065f+charge*.065f)).coerceIn(2f,size.width*.055f)
    val brush=Brush.radialGradient(0f to tint.copy(alpha=.64f*power),
        .25f to tint.copy(alpha=.32f*power),1f to Color.Transparent,center=at,radius=radius)
    drawCircle(brush,radius,at,blendMode=BlendMode.Plus)
    if(charge<.05f)return
    // Bounded, deterministic sparks remain anchored during movement and rotation.
    repeat(12){i->
        val age=(time*(.55f+rand(i)*.25f)+i*.618f)%1f
        val a=i*2.399f+time*.7f
        val direction=radial(a)
        val position=at+direction*(radius*(.35f+age*1.2f))+Offset(0f,-age*radius*.60f)
        val fade=sin(age*PI.toFloat()).coerceAtLeast(0f)*charge
        val tail=position-direction*(radius*.20f)
        drawLine(tint.copy(alpha=.6f*fade),tail,position,(radius*.045f).coerceAtLeast(.8f),cap=StrokeCap.Round,blendMode=BlendMode.Plus)
        drawCircle(Color.White.copy(alpha=.75f*fade),(radius*.055f).coerceAtLeast(.6f),position,blendMode=BlendMode.Plus)
    }
}
private fun DrawScope.crystal(p:Offset,dir:Offset,r:Float,pal:VfxPalette,a:Float){
    val n=Offset(-dir.y,dir.x)
    val tip=p+dir*r;val heel=p-dir*r*.73f
    val left=p+n*r*.28f;val right=p-n*r*.28f
    val body=Path().apply{moveTo(tip.x,tip.y);lineTo(left.x,left.y);lineTo(heel.x,heel.y);lineTo(right.x,right.y);close()}
    drawPath(body,Brush.linearGradient(listOf(pal.core.copy(alpha=a),pal.light.copy(alpha=a*.9f),pal.dark.copy(alpha=a*.8f)),tip,heel))
    drawLine(pal.core.copy(alpha=a*.8f),tip,heel,r*.045f)
}
private fun DrawScope.rock(p:Offset,r:Float,angle:Float,pal:VfxPalette,a:Float){
    val poly=Path().apply{
        for(j in 0..5){
            val q=p+radial(angle+j*PI.toFloat()/3f)*r*(.67f+rand(j+17)*.33f)
            if(j==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)
        };close()
    }
    drawPath(poly,Brush.linearGradient(listOf(pal.light.copy(alpha=a),pal.dark.copy(alpha=a),Color(0xFF30231F).copy(alpha=a)),p-Offset(r,r),p+Offset(r,r)))
}
private fun DrawScope.energyLine(path:Path,pal:VfxPalette,width:Float,a:Float){
    drawPath(path,pal.dark.copy(alpha=.22f*a),style=Stroke(width*4.8f,cap=StrokeCap.Round,join=StrokeJoin.Round))
    drawPath(path,pal.light.copy(alpha=.32f*a),style=Stroke(width*2.1f,cap=StrokeCap.Round,join=StrokeJoin.Round))
    drawPath(path,pal.core.copy(alpha=.91f*a),style=Stroke(width*.58f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
private fun DrawScope.chargeVisual(origin:Offset,style:SpellVisual,pal:VfxPalette,p:Float,s:Float,time:Float){
    val q=smoothVfx(p/SpellVisuals.RELEASE)
    if(q<=0f)return
    val r=(12f+28f*q)*s
    glow(origin,r*3.2f,pal.dark,.28f*q)
    glow(origin,r*1.5f,pal.light,.76f*q)
    glow(origin,r*.55f,pal.core,.94f*q)
    val pi=PI.toFloat()
    repeat(20){i->
        val t=(i*.618f+q*.75f)%1f
        val a=i*2.399f+time*2.6f
        val rr=r*(.3f+2.1f*(1f-t))
        val at=origin+radial(a)*rr
        val prev=origin+radial(a-.19f)*(rr+r*.22f)
        val fade=sin(t*pi).coerceAtLeast(0f)*q
        drawLine(pal.light.copy(alpha=.68f*fade),prev,at,(.7f+i%3*.5f)*s,cap=StrokeCap.Round)
        glow(at,3.5f*s,pal.core,.55f*fade)
    }
    if(style in listOf(SpellVisual.HAMMER,SpellVisual.QUAKE,SpellVisual.STRIKE)){
        repeat(6){i->
            val a=i*pi/3+time
            rock(origin+radial(a)*r*1.25f,4.2f*s,a,pal,q*.8f)
        }
    }
}
private fun DrawScope.fireCore(at:Offset,d:Offset,r:Float,pal:VfxPalette,time:Float,a:Float,art:(Offset,Float,Float)->Unit){
    val n=Offset(-d.y,d.x)
    glow(at,r*2.8f,pal.dark,.34f*a)
    // Interlocking turbulent flame tongues behind a white-hot core.
    for(i in 0..8){
        val f=i/8f
        val q=at-d*r*f*2.6f+n*(sin(time*13f+i*2.1f)*r*.42f*f)
        glow(q,r*(.96f-f*.48f),if(i%2==0)pal.light else pal.dark,.55f*a*(1f-f*.65f))
    }
    art(at,r*3.4f,a*.84f)
    glow(at,r*.94f,pal.light,.85f*a)
    glow(at,r*.44f,pal.core,.94f*a)
}
private fun DrawScope.bolt(from:Offset,to:Offset,pal:VfxPalette,s:Float,time:Float,alpha:Float){
    val d=direction(from,to);val n=Offset(-d.y,d.x)
    val points=(0..16).map{i->
        val t=i/16f
        from+(to-from)*t+n*(sin(t*PI.toFloat())*sin(i*6.23f+time*25f)*16f*s)
    }
    val main=Path().apply{moveTo(from.x,from.y);points.drop(1).forEach{lineTo(it.x,it.y)}}
    energyLine(main,pal,5.4f*s,alpha)
    for(i in 3..13 step 2){
        val start=points[i]
        val sign=if(i%4==1)1f else -1f
        val end=start+d*(18f+rand(i)*32f)*s+n*sign*(12f+rand(i+1)*38f)*s
        val mid=start+(end-start)*.5f+n*sign*5f*s
        val branch=Path().apply{moveTo(start.x,start.y);lineTo(mid.x,mid.y);lineTo(end.x,end.y)}
        energyLine(branch,pal,1.6f*s,alpha*.72f)
        glow(end,6f*s,pal.light,alpha*.3f)
    }
    glow(to,25f*s,pal.core,.65f*alpha)
}

/** The effect contacts the target at the same normalized phase used by the shield playback. */
internal fun DrawScope.drawHostileMagic(e:BattleEffect,enemy:EnemyKind,from:Offset,target:Offset,p:Float,time:Float,s:Float,
    projectile:(Offset,Float,Float,Float)->Unit,impactArt:(Offset,Float,Float)->Unit){
    val style=SpellVisuals.choose(e,enemy)
    val pal=style.palette()
    val strength=if(e.critical)1.35f else if(e.label.startsWith("Комбо"))1.20f else 1f
    val u=s*strength
    val d=direction(from,target)
    val n=Offset(-d.y,d.x)
    val distance=(target-from).getDistance()
    val angle=(atan2(d.y,d.x)*180f/PI.toFloat())
    val pi=PI.toFloat()
    val f=SpellVisuals.progress(p)
    val depth=if(e.fromEnemy).70f+f*.85f else 1.42f-f*.62f
    val pos=from+(target-from)*f
    if(p<SpellVisuals.RELEASE)chargeVisual(from,style,pal,p,u,time)
    if(p in SpellVisuals.RELEASE..SpellVisuals.CONTACT){
        when(style){
            SpellVisual.LIGHTNING->{
                bolt(from,from+(target-from)*(f*1.65f).coerceAtMost(1f),pal,u,time,.75f+.25f*sin(time*41f))
            }
            SpellVisual.BREATH,SpellVisual.HEAT->{
                // A continuous expanding flame torrent, connected to the mouth.
                val count=22
                for(i in 0..count){
                    val t=f*i/count
                    val q=from+(target-from)*t
                    val radius=u*(8f+t*40f)*(if(style==SpellVisual.HEAT)1.12f else 1f)
                    val wobble=sin(time*10f+i*1.27f)*radius*.45f
                    glow(q+n*wobble,radius*2f,pal.dark,.24f)
                    glow(q+n*wobble,radius,pal.light,.49f)
                    if(i%3==0)projectile(q+n*wobble,radius*2.8f,.62f,angle)
                    glow(q,radius*.40f,pal.core,.55f)
                }
                repeat(38){i->
                    val t=f*rand(i+11)
                    val q=from+(target-from)*t+n*(rand(i+40)-.5f)*u*(22f+t*85f)
                    val a=.4f+.5f*rand(i+9)
                    drawLine(pal.light.copy(alpha=a),q-d*(4f+rand(i+7)*15f)*u,q,1.5f*u,cap=StrokeCap.Round)
                }
            }
            SpellVisual.EMBERS->{
                repeat(7){i->
                    val t=(f-i*.035f*sin(f*pi)).coerceIn(0f,1f)
                    val q=from+(target-from)*t+n*(sin(t*pi)*(i-3)*12f*u)
                    fireCore(q,d,(8f+i%3*2f)*u*depth,pal,time+i,.85f){pt,r,a->projectile(pt,r,a,angle)}
                }
            }
            SpellVisual.ICE,SpellVisual.BLIZZARD->{
                val count=if(style==SpellVisual.BLIZZARD)9 else 4
                repeat(count){i->
                    val t=(f-i*.025f*sin(f*pi)).coerceIn(0f,1f)
                    val spread=(i-(count-1)/2f)*u*13f*sin(t*pi)
                    val q=from+(target-from)*t+n*spread
                    val r=(if(i==0)25f else 13f+rand(i)*9f)*u*depth
                    glow(q,r*1.7f,pal.light,.32f)
                    crystal(q,d,r,pal,.94f)
                    for(j in 1..5){
                        val tail=q-d*(r*j*.47f)+n*sin(j+i+time*5f)*r*.21f
                        glow(tail,r*.50f,pal.light,.15f*(6-j)/5f)
                    }
                }
                repeat(18){i->
                    val t=f*rand(i+5)
                    val q=from+(target-from)*t+n*(rand(i+30)-.5f)*u*70f*sin(t*pi)
                    drawCircle(pal.core.copy(alpha=.65f),u*(.8f+rand(i)*1.9f),q)
                }
            }
            SpellVisual.QUAKE,SpellVisual.HAMMER,SpellVisual.STRIKE,SpellVisual.BITE->{
                val ground=style==SpellVisual.QUAKE
                // Heavy crescent of force, with independent pieces of stone and dust.
                val r=(35f+35f*f)*u*depth
                val arc=Path().apply{
                    for(i in 0..24){
                        val a=-1.15f+2.3f*i/24f
                        val q=pos+d*cos(a)*r*.38f+n*sin(a)*r
                        if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)
                    }
                }
                energyLine(arc,pal,(if(ground)8f else 5f)*u,.88f)
                repeat(if(ground)19 else 10){i->
                    val t=(f-rand(i+30)*.19f).coerceAtLeast(0f)
                    val q=from+(target-from)*t+n*(rand(i)-.5f)*r*1.8f*sin(t*pi)
                    val rr=(3f+rand(i+6)*8f)*u*depth
                    glow(q,rr*3.4f,pal.dark,.21f)
                    rock(q,rr,time*3f+i,pal,.85f)
                }
                projectile(pos,r*2.3f,.61f,angle)
            }
            SpellVisual.ARCANE,SpellVisual.CHAOS,SpellVisual.DRAIN->{
                val trail=(distance*.29f).coerceAtMost(115f*u)
                for(lane in 0..2){
                    val path=Path().apply{
                        for(i in 0..32){
                            val t=i/32f
                            val q=pos-d*trail*(1f-t)+n*sin(t*7f+time*11f+lane*2.094f)*u*19f*sin(t*pi)
                            if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)
                        }
                    }
                    energyLine(path,pal,3.2f*u,.76f)
                }
                glow(pos,45f*u*depth,pal.dark,.36f)
                projectile(pos,85f*u*depth,.86f,angle)
                glow(pos,16f*u*depth,pal.core,.91f)
            }
            SpellVisual.FIREBALL->{
                for(i in 1..15){
                    val t=(f-i*.018f).coerceAtLeast(0f)
                    val q=from+(target-from)*t+n*(sin(time*10f+i*2f)*u*i*.85f)
                    glow(q,(18f-i*.7f)*u*depth,pal.dark,.18f*(1f-i/18f))
                    glow(q,5f*u*depth,pal.light,.3f*(1f-i/18f))
                }
                fireCore(pos,d,19f*u*depth,pal,time,1f){pt,r,a->projectile(pt,r,a,angle)}
            }
        }
    }
    if(p>=SpellVisuals.CONTACT){
        // Do not paint another impact over the approved shield response.
        // Controls can have zero actual HP damage but still need their visible spell.
        if(e.absorbed>0)return
        val q=((p-SpellVisuals.CONTACT)/(1f-SpellVisuals.CONTACT)).coerceIn(0f,1f)
        val fade=1f-q
        if(style==SpellVisual.DRAIN){
            // Visible mana returning to the witch along three curved strands.
            for(lane in 0..2){
                val start=(q*1.4f-.35f).coerceIn(0f,1f)
                val end=(q*1.4f).coerceIn(0f,1f)
                val path=Path().apply{
                    for(i in 0..24){
                        val t=start+(end-start)*i/24f
                        val at=target+(from-target)*t+n*sin(t*pi*2+lane*2.094f)*u*17f*sin(t*pi)
                        if(i==0)moveTo(at.x,at.y)else lineTo(at.x,at.y)
                    }
                }
                energyLine(path,pal,2.6f*u,fade*.85f)
            }
            glow(from,24f*u,pal.light,fade*.46f)
        }
        val r=(22f+q*92f)*u
        glow(target,r*1.6f,pal.dark,.32f*fade)
        glow(target,r*.75f,pal.light,.58f*fade)
        glow(target,(18f+q*14f)*u,pal.core,.92f*fade*fade)
        impactArt(target,(85f+q*100f)*u,fade*.90f)
        val shock=Brush.radialGradient(0f to Color.Transparent,.70f to Color.Transparent,
            .88f to pal.light.copy(alpha=.45f*fade),.96f to pal.core.copy(alpha=.7f*fade),1f to Color.Transparent,center=target,radius=r)
        drawCircle(shock,r,target)
        repeat(32){i->
            val a=i*2.399f
            val dir=radial(a)
            val velocity=(45f+rand(i+40)*75f)*u
            val at=target+dir*(q*velocity)+Offset(0f,q*q*35f*u)
            val alpha=fade*(.55f+.45f*rand(i+90))
            when(style){
                SpellVisual.ICE,SpellVisual.BLIZZARD->crystal(at,dir,(3f+rand(i)*9f)*u,pal,alpha)
                SpellVisual.QUAKE,SpellVisual.HAMMER,SpellVisual.STRIKE,SpellVisual.BITE->{
                    if(i%2==0)rock(at,(3f+rand(i)*6f)*u,time*4f+i,pal,alpha)
                    else glow(at,(10f+q*16f)*u,pal.dark,alpha*.20f)
                }
                else->{
                    drawLine(pal.light.copy(alpha=alpha),at-dir*(8f+rand(i)*11f)*u,at,(1f+rand(i+2)*1.9f)*u,cap=StrokeCap.Round)
                    glow(at,4.5f*u,pal.core,alpha*.68f)
                }
            }
        }
        if(e.fromEnemy&&e.amount>0)drawRect(pal.light.copy(alpha=.065f*fade*fade))
    }
}

internal fun DrawScope.drawSupportMagic(e:BattleEffect,center:Offset,p:Float,time:Float,s:Float,art:(Offset,Float,Float)->Unit){
    if(e.kind==EffectKind.SHIELD)return
    val healing=e.kind==EffectKind.HEAL
    val pal=if(healing)VfxPalette(Color(0xFF1B9D59),Color(0xFF77F6AA),Color(0xFFE7FFDF))
        else VfxPalette(Color(0xFFC57927),Color(0xFFFFD479),Color(0xFFFFF5CF))
    val a=sin(p.coerceIn(0f,1f)*PI.toFloat()).coerceAtLeast(0f)
    if(a<=.001f)return
    val r=48f*s
    glow(center,r*2.1f,pal.dark,a*.24f)
    art(center,115f*s,a*.85f)
    repeat(3){lane->
        val path=Path().apply{
            for(i in 0..48){
                val t=i/48f
                val angle=t*PI.toFloat()*3+time*1.5f+lane*2.094f
                val q=center+Offset(cos(angle)*r*(1f-t*.30f),r*.60f-t*r*1.8f+sin(angle)*r*.19f)
                if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)
            }
        }
        energyLine(path,pal,2.2f*s,a*.56f)
    }
    repeat(26){i->
        val t=(rand(i)+p*.9f)%1f
        val angle=i*2.399f+time*.9f
        val at=center+Offset(cos(angle)*r*(.35f+rand(i+19)*.75f),r*.6f-t*r*1.9f)
        val alpha=a*sin(t*PI.toFloat()).coerceAtLeast(0f)
        glow(at,(3f+rand(i)*6f)*s,pal.light,alpha*.55f)
        drawCircle(pal.core.copy(alpha=alpha),1.3f*s,at)
    }
}
