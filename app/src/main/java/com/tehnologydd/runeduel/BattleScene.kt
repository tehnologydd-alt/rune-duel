package com.tehnologydd.runeduel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tehnologydd.runeduel.domain.*
import kotlin.math.*

private fun EffectKind.tint()=when(this){
    EffectKind.FIRE->Color(0xFFFF853A);EffectKind.ICE->Color(0xFF8BE4FF)
    EffectKind.LIGHTNING->Color(0xFFFFEB88);EffectKind.SHIELD->Color(0xFF70AAFF)
    EffectKind.HEAL->Color(0xFF68E6A0);EffectKind.BOOST->Gold
    EffectKind.CONTROL->Color(0xFFC58CFF);EffectKind.STRIKE->Color(0xFFE3BB91)
}

@Composable
internal fun BattleScene(battle:BattleState,onPlaying:(Boolean)->Unit) {
    var effect by remember { mutableStateOf<BattleEffect?>(null) }
    val phase=remember { Animatable(0f) }
    val report by rememberUpdatedState(onPlaying)
    LaunchedEffect(battle) {
        report(battle.effects.isNotEmpty())
        try {
            for(event in battle.effects) {
                phase.snapTo(0f);effect=event
                phase.animateTo(1f,tween(if(battle.effects.size>6)300 else 480,easing=LinearEasing))
            }
        } finally { effect=null;report(false) }
    }
    val shape=RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().height(208.dp).clip(shape).background(Night).border(1.dp,Gold.copy(alpha=.35f),shape)) {
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width;val h=size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF121424),Color(0xFF33304B),Color(0xFF18161E))))
            val moon=Offset(w*.53f,h*.21f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFDDD3FF).copy(alpha=.42f),Color.Transparent),moon,h*.32f),h*.32f,moon)
            drawCircle(Color(0xFFC9BEEA),h*.075f,moon)
            for(i in 0..6) {
                val x=w*i/6
                val height=h*(.27f+(i%3)*.065f)
                drawRect(Color(0xFF171723),Offset(x-w*.03f,h*.68f-height),Size(w*.06f,height))
                drawRect(Color(0xFF292638),Offset(x-w*.045f,h*.68f-height),Size(w*.09f,h*.025f))
            }
            drawOval(Color(0xFF10111B),Offset(w*.04f,h*.66f),Size(w*.92f,h*.28f))
            repeat(3){i->drawOval(Gold.copy(alpha=.13f),Offset(w*(.08f+i*.04f),h*(.69f+i*.025f)),Size(w*(.84f-i*.08f),h*(.21f-i*.05f)),style=Stroke(1.dp.toPx()))}
            val p=phase.value
            val e=effect
            val impact=if(e!=null && p>.56f)sin((p-.56f)/.44f*PI).toFloat().coerceAtLeast(0f) else 0f
            val mageAt=Offset(w*.25f,h*.73f)
            val enemyAt=Offset(w*.75f,h*.73f)
            val scale=min(w/340f,h/205f)
            fun fighterPos(base:Offset,isEnemy:Boolean):Offset {
                val knock=if(e?.toEnemy==isEnemy && e.fromEnemy!=e.toEnemy)impact*8*scale*(if(isEnemy)1 else -1) else 0f
                val lunge=if(e?.fromEnemy==isEnemy && e.fromEnemy!=e.toEnemy)sin(p*PI).toFloat()*7*scale*(if(isEnemy)-1 else 1) else 0f
                return base+Offset(knock+lunge,0f)
            }
            val mp=fighterPos(mageAt,false);val ep=fighterPos(enemyAt,true)
            withTransform({translate(mp.x,mp.y);scale(scale,scale,Offset.Zero)}){mageArt(battle.mage.hp==0)}
            withTransform({translate(ep.x,ep.y);scale(scale,scale,Offset.Zero)}){enemyArt(battle.enemyKind,battle.enemy.hp==0)}
            if(battle.mage.shield>0)ward(mp-Offset(0f,49*scale),43*scale,Color(0xFF72AFFF),.32f)
            if(battle.enemy.shield>0)ward(ep-Offset(0f,49*scale),46*scale,Color(0xFF72AFFF),.32f)
            if(e!=null) {
                val from=(if(e.fromEnemy)ep else mp)-Offset(0f,53*scale)
                val target=(if(e.toEnemy)ep else mp)-Offset(0f,53*scale)
                val color=e.kind.tint()
                if(e.fromEnemy!=e.toEnemy) {
                    val travel=(p/.62f).coerceIn(0f,1f)
                    val pos=from+(target-from)*travel+Offset(0f,-sin(travel*PI).toFloat()*24*scale)
                    if(p<.72f) {
                        drawLine(color.copy(alpha=.26f),from,pos,10*scale,cap=StrokeCap.Round)
                        drawCircle(Brush.radialGradient(listOf(Color.White,color,Color.Transparent),pos,18*scale),18*scale,pos)
                        if(e.kind==EffectKind.LIGHTNING) {
                            val bolt=Path().apply{moveTo(from.x,from.y);for(i in 1..7){val f=i/7f;lineTo(from.x+(pos.x-from.x)*f,from.y+(pos.y-from.y)*f+if(i%2==0)7*scale else -7*scale)}}
                            drawPath(bolt,color,style=Stroke(2.5f*scale))
                        }
                    }
                    if(p>.52f) {
                        val q=((p-.52f)/.48f).coerceIn(0f,1f)
                        drawCircle(color.copy(alpha=(1-q)*.5f), (12+q*40)*scale,target,style=Stroke(3*scale))
                        repeat(16){i->val a=i*PI/8;val r=(8+q*39)*scale;val point=target+Offset((cos(a)*r).toFloat(),(sin(a)*r).toFloat());drawCircle(color.copy(alpha=1-q),2.5f*scale,point)}
                        drawCircle(Color.White.copy(alpha=impact*.52f),19*scale,target)
                    }
                } else {
                    ward(target,(28+20*sin(p*PI).toFloat())*scale,color,.85f*(1-p)+.1f)
                    repeat(12){i->val a=i*PI/6+p*3;val r=35*scale;val point=target+Offset((cos(a)*r).toFloat(),(sin(a)*r).toFloat()-p*22*scale);drawCircle(color.copy(alpha=1-p),3*scale,point)}
                }
            }
        }
        if(effect!=null) {
            val e=effect!!
            Text(e.label+(if(e.critical)" · КРИТ!" else ""),color=e.kind.tint(),fontSize=14.sp,fontWeight=FontWeight.Bold,
                modifier=Modifier.align(Alignment.TopCenter).padding(8.dp).background(Night.copy(alpha=.8f),RoundedCornerShape(6.dp)).padding(horizontal=8.dp,vertical=4.dp))
            if(phase.value>.48f || e.fromEnemy==e.toEnemy) {
                val sign=when(e.kind){EffectKind.HEAL,EffectKind.SHIELD,EffectKind.BOOST->"+";EffectKind.CONTROL->"↓";else->"−"}
                Text(sign+e.amount,color=e.kind.tint(),fontSize=25.sp,fontWeight=FontWeight.Bold,
                    modifier=Modifier.align(if(e.toEnemy)Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal=24.dp).offset(y=(-20*phase.value).dp))
            }
        } else Text("✦  АРЕНА РУН  ✦",color=Gold.copy(alpha=.8f),fontSize=11.sp,modifier=Modifier.align(Alignment.TopCenter).padding(9.dp))
    }
}

private fun DrawScope.ward(c:Offset,r:Float,color:Color,alpha:Float) {
    drawCircle(color.copy(alpha=alpha*.16f),r,c)
    drawCircle(color.copy(alpha=alpha),r,c,style=Stroke(1.8f))
    drawCircle(color.copy(alpha=alpha*.5f),r*.84f,c,style=Stroke(1f))
}
private fun DrawScope.poly(color:Color,vararg xy:Float,outline:Color?=null) {
    val p=Path().apply {moveTo(xy[0],xy[1]);for(i in 2 until xy.size step 2)lineTo(xy[i],xy[i+1]);close()}
    drawPath(p,color);if(outline!=null)drawPath(p,outline,style=Stroke(1.2f))
}
private fun DrawScope.mageArt(dead:Boolean) {
    val cloth=if(dead)Color(0xFF38333C) else Color(0xFF293D76)
    val edge=if(dead)Color(0xFF665C68) else Gold
    drawOval(Color.Black.copy(alpha=.45f),Offset(-41f,-6f),Size(82f,14f))
    poly(Color(0xFF131A39),-12f,-72f,-37f,-40f,-43f,-3f,32f,-3f,24f,-49f,outline=edge)
    poly(cloth,-16f,-68f,16f,-68f,27f,-2f,-26f,-2f,outline=edge)
    poly(Color(0xFF4964A1),-12f,-55f,-4f,-13f,-21f,-6f,-19f,-44f)
    poly(Color(0xFF19264E),-25f,-75f,0f,-108f,25f,-75f,13f,-57f,-13f,-57f,outline=edge)
    poly(Color(0xFF0C1229),-13f,-77f,0f,-93f,13f,-77f,8f,-64f,-8f,-64f)
    if(!dead){drawLine(Color(0xFFA9E5FF),Offset(-8f,-77f),Offset(-2f,-77f),2.5f);drawLine(Color(0xFFA9E5FF),Offset(3f,-77f),Offset(9f,-77f),2.5f)}
    drawLine(edge,Offset(-18f,-35f),Offset(18f,-35f),3f)
    drawLine(Color(0xFF8D6540),Offset(33f,-2f),Offset(38f,-92f),5f,cap=StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFB9E9FF),Color(0xFF477DFF),Color.Transparent),Offset(38f,-96f),15f),15f,Offset(38f,-96f))
    drawCircle(Color(0xFFB9E9FF),5f,Offset(38f,-96f))
}
private fun DrawScope.enemyArt(kind:EnemyKind,dead:Boolean) {
    val dim=if(dead).45f else 1f
    when(kind) {
        EnemyKind.DRAGON->{
            val red=Color(0xFF8F342E).copy(alpha=dim);val orange=Color(0xFFE18D4C).copy(alpha=dim)
            drawOval(Color.Black.copy(alpha=.5f),Offset(-58f,-6f),Size(116f,15f))
            poly(Color(0xFF4B202B).copy(alpha=dim),-9f,-48f,9f,-112f,47f,-88f,62f,-34f,32f,-58f,18f,-29f,outline=orange)
            poly(red,-19f,-44f,12f,-62f,34f,-32f,31f,-12f,9f,-5f,-19f,-11f,outline=orange)
            poly(red,19f,-19f,55f,-9f,68f,-33f,70f,-8f,44f,1f,outline=orange)
            poly(red,-4f,-40f,-13f,-77f,-31f,-91f,-52f,-75f,-48f,-59f,-26f,-52f,-18f,-23f,outline=orange)
            poly(Color(0xFFD9B584).copy(alpha=dim),-30f,-89f,-43f,-106f,-37f,-85f)
            poly(Color(0xFFD9B584).copy(alpha=dim),-13f,-81f,-8f,-100f,-5f,-74f)
            poly(Color(0xFF4C1C26),-52f,-65f,-28f,-65f,-43f,-58f)
            if(!dead)drawCircle(Color(0xFFFFD46B),3.2f,Offset(-32f,-78f))
            for(i in 0..4)poly(orange,(-3+i*7).toFloat(),(-52+i*5).toFloat(),(2+i*7).toFloat(),(-63+i*5).toFloat(),(7+i*7).toFloat(),(-48+i*5).toFloat())
            poly(red,-17f,-16f,-22f,0f,-40f,0f,-33f,-10f,outline=orange)
            poly(red,13f,-16f,15f,0f,-3f,0f,1f,-13f,outline=orange)
        }
        EnemyKind.GUARDIAN->{
            val rock=Color(0xFF777D88).copy(alpha=dim);val edge=Color(0xFFB4A79A).copy(alpha=dim)
            poly(rock,-30f,-65f,-38f,-33f,-25f,-19f,-15f,-38f,outline=edge)
            poly(rock,30f,-65f,43f,-30f,29f,-15f,15f,-38f,outline=edge)
            poly(rock,-23f,-71f,24f,-71f,29f,-31f,16f,-18f,-17f,-18f,-29f,-31f,outline=edge)
            poly(rock,-18f,-103f,17f,-103f,23f,-78f,0f,-67f,-23f,-78f,outline=edge)
            poly(rock,-21f,-24f,-4f,-24f,-5f,0f,-31f,0f,outline=edge)
            poly(rock,4f,-24f,21f,-24f,31f,0f,5f,0f,outline=edge)
            if(!dead){drawLine(Color(0xFF91E3CE),Offset(-12f,-88f),Offset(12f,-88f),4f);drawCircle(Color(0xFF91E3CE),6f,Offset(0f,-48f))}
        }
        EnemyKind.WITCH->{
            val purple=Color(0xFF594779).copy(alpha=dim);val ice=Color(0xFF9ADDF2).copy(alpha=dim)
            poly(purple,-13f,-67f,-30f,-45f,-42f,-2f,40f,-2f,21f,-43f,13f,-67f,outline=ice)
            poly(Color(0xFF222237),-18f,-70f,0f,-100f,22f,-70f,13f,-60f,-14f,-60f,outline=ice)
            poly(purple,-29f,-77f,28f,-77f,5f,-115f,-10f,-91f,outline=ice)
            if(!dead){drawCircle(ice,2f,Offset(-7f,-70f));drawCircle(ice,2f,Offset(7f,-70f))}
            drawLine(ice,Offset(-38f,-3f),Offset(-38f,-90f),3f)
            poly(ice,-38f,-108f,-48f,-92f,-38f,-79f,-28f,-92f)
            poly(Color(0xFFBDEFFF).copy(alpha=dim),-13f,-54f,0f,-39f,13f,-54f,0f,-65f)
        }
    }
}
