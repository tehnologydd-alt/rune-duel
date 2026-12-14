package com.tehnologydd.runeduel

import android.graphics.BitmapFactory
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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

/** A soft ground footprint plus individual planted-foot contacts. All
 * positions follow the same sampled spatial pose as the 3D character. */
private fun DrawScope.drawSpatialGroundShadow(frame:GuardianFrame3,kind:EnemyKind){
    fun patch(local:V3,rx:Float,ry:Float,opacity:Float){
        val center=frame.ground(local)
        val unit=frame.groundScale(local)
        val radius=(rx*unit).coerceAtLeast(.5f)
        val vertical=(ry/rx).coerceIn(.08f,1f)
        val brush=Brush.radialGradient(
            0f to Color.Black.copy(alpha=opacity),
            .52f to Color.Black.copy(alpha=opacity*.65f),
            1f to Color.Transparent,
            center=center,radius=radius
        )
        scale(1f,vertical,pivot=center){
            drawCircle(brush,radius,center)
        }
    }
    val origin=V3(0f,0f,0f)
    when(kind){
        EnemyKind.GUARDIAN->patch(origin,.66f,.20f,.27f)
        EnemyKind.DRAGON->patch(origin,1.20f,.37f,.28f)
        EnemyKind.WITCH->{
            val lift=frame.pose.travel.y.coerceAtLeast(0f)
            val spread=1f+lift*.8f
            patch(origin,.65f*spread,.20f*spread,.24f/(1f+lift*2f))
        }
    }
    val contacts=when(kind){
        EnemyKind.GUARDIAN->listOf("LFoot","RFoot")
        EnemyKind.DRAGON->listOf("FLPaw","FRPaw","HLPaw","HRPaw")
        EnemyKind.WITCH->emptyList()
    }
    for(name in contacts){
        val foot=frame.pose.bones[name]?.at?:continue
        // Gait bones are local; include vertical root travel before fading.
        val lift=(foot.y+frame.pose.travel.y-.12f).coerceAtLeast(0f)
        val strength=(1f-lift/.16f).coerceIn(0f,1f)
        val spread=1f+lift*2f
        if(strength>0f)patch(foot,.22f*spread,.10f*spread,.40f*strength)
    }
}

private fun EffectKind.tint()=when(this){
    EffectKind.FIRE->Color(0xFFFF853A);EffectKind.ICE->Color(0xFF8BE4FF)
    EffectKind.LIGHTNING->Color(0xFFFFEB88);EffectKind.SHIELD->Color(0xFF70AAFF)
    EffectKind.HEAL->Color(0xFF68E6A0);EffectKind.BOOST->Gold
    EffectKind.CONTROL->Color(0xFFC58CFF);EffectKind.STRIKE->Color(0xFFE3BB91)
}

@Composable
internal fun BattleScene(battle:BattleState,onPlaying:(Boolean)->Unit,modifier:Modifier=Modifier.fillMaxWidth().height(208.dp)) {
    var beat by remember { mutableStateOf<DuelBeat?>(null) }
    var lastBeat by remember { mutableStateOf(false) }
    val phase=remember { Animatable(0f) }
    val report by rememberUpdatedState(onPlaying)
    val context=LocalContext.current
    val artRevision=LocalArtRevision.current
    val equipment=LocalMageAppearance.current
    val rigProfile=LocalRigProfile.current
    val poseBook=remember(rigProfile){RigPoseBook(rigProfile)}
    val mageParts=remember(context,artRevision){prepareGripLayers("mage",RigCatalog.mage.mapNotNull{id->loadArt(context,"art/sprites/mage/$id.png")?.let{id to it}}.toMap())}
    val enemyParts=remember(context,artRevision,battle.enemyKind){prepareGripLayers(battle.enemyKind.name.lowercase(),RigCatalog.parts(battle.enemyKind).mapNotNull{id->loadArt(context,"art/sprites/${battle.enemyKind.name.lowercase()}/$id.png")?.let{id to it}}.toMap())}
    val dragonArt=remember(context,artRevision,battle.enemyKind){
        if(battle.enemyKind==EnemyKind.DRAGON)loadArt(context,"art/sprites/dragon/full_idle.png") else null
    }
    val magicArt=remember(context,artRevision,battle.enemyKind){
        val paths=listOf("mage/fx_circle_fire","mage/fx_circle_ice","mage/fx_circle_violet","mage/fx_healing",
            "mage/fx_impact_fire","mage/fx_impact_ice","mage/fx_impact_violet","mage/fx_lightning",
            "mage/fx_projectile_fire","mage/fx_projectile_ice","mage/fx_projectile_violet","mage/fx_shield_ice","mage/fx_shield_violet",
            "dragon/fx_fire_medium","dragon/fx_fire_large","dragon/fx_fire_small","dragon/fx_impact","guardian/fx_slash","guardian/fx_debris","guardian/fx_shield_dome",
            "witch/fx_projectile","witch/fx_impact","witch/fx_shield_dome","witch/fx_circle")
        paths.filter{it.startsWith("mage/")||it.startsWith(battle.enemyKind.name.lowercase()+"/")}
            .mapNotNull{id->loadArt(context,"art/sprites/$id.png")?.let{id to it}}.toMap()
    }
    val clock=remember{mutableFloatStateOf(0f)}
    LaunchedEffect(Unit){
        val start=withFrameNanos{it}
        while(true){withFrameNanos{clock.floatValue=(it-start)/1_000_000_000f}}
    }
    val backdrop=remember(context,artRevision){loadArt(context,"art/arena.webp")}
    val hands=remember(context,artRevision){loadArt(context,"art/mage_foreground.png")}
    val hand=remember(context,artRevision){loadArt(context,"art/mage_hand.png")}
    val staff=remember(context,artRevision){loadArt(context,"art/mage_staff.png")}
    val enemySprite=remember(context,battle.enemyKind,artRevision){loadArt(context,"art/"+battle.enemyKind.name.lowercase()+".png")}
    LaunchedEffect(battle) {
        report(battle.effects.isNotEmpty())
        try {
            val beats=DuelPlayback.beats(battle.effects,battle.mage.hp==0)
            for((index,next) in beats.withIndex()) {
                phase.snapTo(0f);lastBeat=index==beats.lastIndex;beat=next
                phase.animateTo(1f,tween(if(battle.enemyKind==EnemyKind.DRAGON)2200 else if(beats.size>6)1100 else 1650,easing=LinearEasing))
            }
        } finally { beat=null;lastBeat=false;report(false) }
    }
    val enableGuardian3D=LocalGuardian3D.current
    var guardianReady by remember(enableGuardian3D,battle.enemyKind){mutableStateOf(false)}
    val dragonFrame=remember(battle.enemyKind){mutableStateOf<DragonRenderSample?>(null)}
    fun guardianFrame(w:Float,h:Float):GuardianFrame3{
        val p=phase.value
        val current=beat
        val enemy=current?.enemy
        val incoming=current?.mage
        val attack=enemy!=null&&enemy.kind!=EffectKind.SHIELD
        val guard=enemy?.kind==EffectKind.SHIELD||(incoming?.absorbed?:0)>0
        val hit=incoming?.let{it.toEnemy&&it.shieldBefore!=null&&it.kind!=EffectKind.CONTROL&&it.amount>it.absorbed}==true
        val dead=battle.enemy.hp==0&&(current==null||lastBeat&&p>.9f)
        val pose=SpatialMotion.action(p,attack,guard,hit,SpellVisuals.CONTACT)
        val charge=if(attack&&!dead)SpellVisuals.sourceGlow(p) else 0f
        val frame=GuardianFrame3.create(w,h,clock.floatValue,pose.attack,pose.guard,pose.hit,dead,battle.enemyKind,pose.windup,charge)
        if(battle.enemyKind!=EnemyKind.DRAGON)return frame
        val action=when{
            hit&&p>=SpellVisuals.CONTACT->"hit"
            attack->"attack"
            guard->"guard"
            else->null
        }
        val actionPhase=if(action=="hit")((p-SpellVisuals.CONTACT)/(1f-SpellVisuals.CONTACT)).coerceIn(0f,1f) else p
        return frame.copy(dragonAction=action,dragonPhase=actionPhase)
    }
    val shape=RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).background(Night).border(1.dp,Gold.copy(alpha=.35f),shape)) {
        Canvas(Modifier.fillMaxSize()){
            if(backdrop!=null)drawBackdrop(backdrop) else perspectiveFloor(size.width,size.height)
        }
        // The arena is a 2D backdrop, so ground contact shadows must be drawn
        // below the transparent 3D layer, never over the enemy or spell effects.
        if(enableGuardian3D&&guardianReady)Canvas(Modifier.fillMaxSize()){
            val live=dragonFrame.value
            if(battle.enemyKind==EnemyKind.DRAGON&&live!=null)drawDragonGroundContacts(live)
            else drawSpatialGroundShadow(guardianFrame(size.width,size.height),battle.enemyKind)
        }
        if(enableGuardian3D)Guardian3DLayer(Modifier.fillMaxSize(),battle.enemyKind,::guardianFrame,onDragonFrame={dragonFrame.value=it}){guardianReady=it}
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width;val h=size.height
            val p=phase.value
            val active=beat
            val me=active?.mage
            val foe=active?.enemy
            val time=clock.floatValue
            val enemyAttack=foe!=null&&foe.kind!=EffectKind.SHIELD
            val mageAttack=me!=null&&me.kind!=EffectKind.SHIELD
            val enemyHit=me?.let{it.toEnemy&&it.kind!=EffectKind.CONTROL&&it.shieldBefore!=null&&it.absorbed<it.amount}==true
            val mageHit=foe?.let{!it.toEnemy&&it.absorbed<it.amount}==true
            val enemyBlocking=foe?.kind==EffectKind.SHIELD||me?.absorbed?.let{it>0}==true
            val mageBlocking=me?.kind==EffectKind.SHIELD||foe?.absorbed?.let{it>0}==true
            fun action(attack:Boolean,hit:Boolean,guard:Boolean)=when{
                // Partial absorption can still lead to a hit after the shield contact.
                hit&&p>=SpellVisuals.CONTACT->RigAction.HIT
                attack->RigAction.ATTACK
                guard->RigAction.GUARD
                else->RigAction.IDLE
            }
            val enemyActor=battle.enemyKind.name.lowercase()
            val enemyAction=action(enemyAttack,enemyHit,enemyBlocking)
            val mageAction=action(mageAttack,mageHit,mageBlocking)
            val enemyCustom=poseBook.hasAction(enemyActor,enemyAction)
            val mageCustom=poseBook.hasAction("mage",mageAction)
            val enemyPhase=poseBook.playbackPhase(enemyActor,enemyAction,p)
            val magePhase=poseBook.playbackPhase("mage",mageAction,p)
            val enemyCalibration=RigCalibration(poseBook.resolve(enemyActor,enemyAction,enemyPhase))
            val mageCalibration=RigCalibration(poseBook.resolve("mage",mageAction,magePhase))
            // Authored offsets were captured against the editor's procedural pose
            // at this exact phase and time=0. Replay the same baseline, rather
            // than sampling a different phase of the old procedural animation.
            fun motion(actorAction:RigAction,custom:Boolean,authoredPhase:Float,attack:Boolean,hit:Boolean,guard:Boolean,dead:Boolean):RigPose {
                if(!custom||actorAction==RigAction.IDLE){
                    val raw=RigMotion.pose(time,p,attack,hit,dead,guard)
                    return if(guard)raw.copy(guard=defenseLift(p)) else raw
                }
                val raw=RigMotion.pose(0f,authoredPhase,actorAction==RigAction.ATTACK,actorAction==RigAction.HIT,dead,actorAction==RigAction.GUARD)
                return if(actorAction==RigAction.GUARD)raw.copy(guard=defenseLift(authoredPhase)) else raw
            }
            val enemyBasePose=if(battle.enemyKind==EnemyKind.DRAGON)RigMotion.pose(time,p,enemyAttack,enemyHit,battle.enemy.hp==0&&(active==null||lastBeat&&p>.9f),enemyBlocking)
                else motion(enemyAction,enemyCustom,enemyPhase,enemyAttack,enemyHit,enemyBlocking,battle.enemy.hp==0&&(active==null||lastBeat&&p>.9f))
            val mageBasePose=motion(mageAction,mageCustom,magePhase,mageAttack,mageHit,mageBlocking,battle.mage.hp==0&&(active==null||lastBeat&&p>.9f))
            val impact=if(active!=null&&p>.62f)sin((p-.62f)/.38f*PI).toFloat().coerceAtLeast(0f) else 0f
            val activity=if(active==null)0f else sin(p*PI).toFloat().coerceAtLeast(0f)
            val movement=ArenaMotion.sample(battle.enemyKind,time,activity,if(enemyHit)impact else 0f,enemyBasePose.fall>.5f)
            val enemyPose=enemyBasePose.copy(
                breathe=if(enemyBasePose.fall>0f)0f else sin(time*1.8f),
                sway=if(enemyBasePose.fall>0f)0f else sin(time*1.05f),
                lean=movement.lean,stride=movement.stride*(1f-.55f*activity),secondary=movement.secondary*(1f-.65f*activity))
            val magePose=mageBasePose.copy(breathe=if(mageBasePose.fall>0f)0f else sin(time*1.8f),sway=if(mageBasePose.fall>0f)0f else sin(time*1.05f))
            val unit=min(w/340f,h/390f)
            val isDragonEnemy=battle.enemyKind==EnemyKind.DRAGON
            val mageScale=unit*2.1f;val enemyScale=unit*1.02f*(if(isDragonEnemy)1f else .82f)*ArenaPerspective.characterScale(battle.enemyKind)
            val mp=Offset(w*.29f,h*.99f+if(mageHit)impact*13*unit else 0f)
            val spatial=if(enableGuardian3D&&guardianReady)guardianFrame(w,h) else null
            val live=if(isDragonEnemy&&guardianReady)dragonFrame.value else null
            val ep=live?.groundCenter?:spatial?.feet?:ArenaPerspective.enemyFeet(w,h,battle.enemyKind)+Offset(w*movement.x,h*movement.y)
            val rigHeight=spatial?.rigHeight?:ArenaPerspective.enemyHeight(w,h,battle.enemyKind)*movement.depth
            val originalDragonBounds=ArenaPerspective.dragonBounds(w,h)
            val dragonBounds=Size(originalDragonBounds.width*movement.depth,originalDragonBounds.height*movement.depth)
            val dome=enemyDome(ep,rigHeight,w,h,isDragonEnemy).let{d->
                if(isDragonEnemy&&spatial!=null)d.copy(radius=max(d.radius,min(w*.47f,spatial.focal*DragonGait.WIDTH*.55f/(-spatial.origin.z)))) else d
            }
            val enemyBarrier=if(enemyBlocking){if(isDragonEnemy)barrierEnvelope(p) else frontalOpacity(p)} else 0f
            val enemyTint=when(battle.enemyKind){
                EnemyKind.DRAGON->Color(0xFFFFA553)
                EnemyKind.GUARDIAN->Color(0xFFB6E8DC)
                EnemyKind.WITCH->Color(0xFFA7C4FF)
            }
            val enemyRipple=if((me?.absorbed?:0)>0&&p>=.59f)((p-.59f)/.41f).coerceIn(0f,1f) else 0f
            val mageRipple=if((foe?.absorbed?:0)>0&&p>=.59f)((p-.59f)/.41f).coerceIn(0f,1f) else 0f
            if(isDragonEnemy)magicDome(dome,enemyTint,enemyBarrier,time,false)
            val anchors=if(live!=null)live.anchors else if(spatial!=null)spatial.anchors else if(dragonArt!=null)drawDragonMesh(dragonArt,ep,dragonBounds.width,dragonBounds.height,enemyPose)
                else drawEnemyRig(battle.enemyKind,enemyParts,ep,rigHeight,enemyPose,enemyAttack,enemyHit,enemyCalibration)
            val rigDrawn=anchors!=null
            if(!rigDrawn && enemySprite!=null){
                val sh=(ArenaPerspective.spriteHeight(w,h,enemySprite.height.toFloat()/enemySprite.width,isDragonEnemy)*ArenaPerspective.characterScale(battle.enemyKind)*movement.depth)
                val sw=sh*enemySprite.width/enemySprite.height
                drawArt(enemySprite,ep-Offset(sw/2,sh),Size(sw,sh),if(battle.enemy.hp==0).38f else 1f)
            }else if(!rigDrawn)withTransform({translate(ep.x,ep.y);scale(enemyScale,enemyScale,Offset.Zero)}){frontEnemy(battle.enemyKind,battle.enemy.hp==0)}
            if(spatial!=null&&spatial.alive){
                drawSocketMagic(anchors?.cast?:spatial.anchors.cast,battle.enemyKind,spatial.magicCharge,time,rigHeight)
            }
            val enemyFront=enemyFrontWard(ep,rigHeight,anchors?.ward?:ep-Offset(0f,rigHeight*.48f),w)
            val enemyWard=if(isDragonEnemy)dome.surface(.52f,(PI*.5).toFloat()) else enemyFront.contact
            if(live!=null)drawDragonDust(live)
            else if(isDragonEnemy&&spatial!=null)drawLegacyDragonDust(spatial,time)
            if(isDragonEnemy)magicDome(dome,enemyTint,enemyBarrier,time,true,enemyRipple)
            else drawFrontWard(enemyFront,enemyTint,enemyBarrier,time,enemyRipple,growth=frontalGrowth(p))
            val firstPerson=hand!=null&&staff!=null
            val handH=if(hand!=null)min(h*.37f,w*.32f*hand.height/hand.width)else 0f
            val handW=if(hand!=null)handH*hand.width/hand.height else 0f
            val handTop=Offset(0f,h-handH)
            val alpha=if(battle.mage.hp==0).4f else 1f
            val mageBarrier=if(mageBlocking)frontalOpacity(p) else 0f
            val heroTint=Color(0xFF64E5FF)
            val fallbackHand=if(firstPerson)handTop+Offset(handW*.62f,handH*.33f) else Offset(w*.35f,h*.73f)
            // Match the approved crest to the dragon's neck using its fitted sprite height.
            // The wall stays fixed in arena space; hands and staff remain in front of it.
            val neckY=if(live!=null)live.anchors.cast.y else if(isDragonEnemy&&spatial!=null){spatial.project(spatial.pose.bones.getValue("NeckTop").at).y}else if(isDragonEnemy&&dragonArt!=null){
                val fittedHeight=dragonArt.height*min(dragonBounds.width/dragonArt.width,dragonBounds.height/dragonArt.height)
                ep.y-fittedHeight*.60f
            }else h*.40f
            val heroFront=heroFrontWard(w,h,fallbackHand,neckY)
            drawFrontWard(heroFront,heroTint,mageBarrier,time,mageRipple,growth=frontalGrowth(p))
            val mageRig=drawMageRig(mageParts,w,h,magePose,equipment.staff,equipment.hand,mageCalibration)
            val mageWard=heroFront.contact
            if(mageRig==null&&firstPerson&&hand!=null&&staff!=null){
                val staffH=min(h*.66f,w*.32f*staff.height/staff.width)
                val staffW=staffH*staff.width/staff.height
                drawArt(hand,handTop,Size(handW,handH),alpha)
                drawArt(staff,Offset(w-staffW,h-staffH),Size(staffW,staffH),alpha)
            }else if(mageRig==null&&hands!=null){
                val hh=min(h*.60f,w*hands.height/hands.width)
                drawArt(hands,Offset(0f,h-hh),Size(w,hh),if(battle.mage.hp==0).4f else 1f)
            }else if(mageRig==null)withTransform({translate(mp.x,mp.y);scale(mageScale,mageScale,Offset.Zero)}){backMage(battle.mage.hp==0)}
            val mageHand=mageRig?.ward?:if(firstPerson)handTop+Offset(handW*.62f,handH*.33f) else if(hands!=null)Offset(w*.24f,h*.73f) else mp+Offset(45*mageScale,-84*mageScale)
            val enemyCore=if(anchors!=null)anchors.impact else if(enemySprite!=null)ep-Offset(0f,(ArenaPerspective.spriteHeight(w,h,enemySprite.height.toFloat()/enemySprite.width,isDragonEnemy)*ArenaPerspective.characterScale(battle.enemyKind))*.52f) else ep-Offset(0f,60*enemyScale)
            for(e in active?.effects.orEmpty()) {
                val mageWeapon=mageRig?.cast?:if(firstPerson&&staff!=null){
                    val sh=min(h*.66f,w*.32f*staff.height/staff.width)
                    Offset(w-sh*staff.width/staff.height*.5f,h-sh*.90f)
                }else mp+Offset(64*mageScale,-111*mageScale)
                val from=if(e.fromEnemy)anchors?.cast?:enemyCore else mageWeapon
                val target=if(e.toEnemy){if(e.absorbed>0)enemyWard else enemyCore}else if(e.absorbed>0)mageWard else Offset(w*.50f,h*.82f)
                val scale=(w/340f).coerceAtLeast(.1f)
                val hostile=e.fromEnemy!=e.toEnemy
                val palette=when(e.kind){EffectKind.FIRE->"fire";EffectKind.ICE->"ice";else->"violet"}
                val projectileId=when{
                    e.fromEnemy&&battle.enemyKind==EnemyKind.DRAGON->if(e.label.contains("пламя",true))"dragon/fx_fire_large" else "dragon/fx_fire_medium"
                    e.fromEnemy&&battle.enemyKind==EnemyKind.GUARDIAN->"guardian/fx_slash"
                    e.fromEnemy&&battle.enemyKind==EnemyKind.WITCH->"witch/fx_projectile"
                    e.kind==EffectKind.LIGHTNING->"mage/fx_lightning"
                    else->"mage/fx_projectile_$palette"
                }
                val impactId=when{
                    e.fromEnemy&&battle.enemyKind==EnemyKind.DRAGON->"dragon/fx_impact"
                    e.fromEnemy&&battle.enemyKind==EnemyKind.GUARDIAN->"guardian/fx_debris"
                    e.fromEnemy&&battle.enemyKind==EnemyKind.WITCH->"witch/fx_impact"
                    else->"mage/fx_impact_$palette"
                }
                if(hostile){
                    drawHostileMagic(e,battle.enemyKind,from,target,p,time,scale,
                        projectile={point,extent,opacity,angle->
                            val rotation=angle+if(projectileId.startsWith("mage/"))180f else 0f
                            magicArt[projectileId]?.let{drawMagicSprite(it,point,extent,opacity,rotation)}
                        },
                        impactArt={point,extent,opacity->
                            magicArt[impactId]?.let{drawMagicSprite(it,point,extent,opacity,0f)}
                        })
                }else if(e.kind!=EffectKind.SHIELD){
                    val center=if(e.toEnemy)enemyCore else Offset(w*.50f,h*.74f)
                    val id=if(e.kind==EffectKind.HEAL)"mage/fx_healing" else "mage/fx_circle_violet"
                    drawSupportMagic(e,center,p,time,scale){point,extent,opacity->
                        magicArt[id]?.let{drawMagicSprite(it,point,extent,opacity,p*35f)}
                    }
                }
            }
        }
        if(enableGuardian3D)Text(if(guardianReady)"3D · прототип" else "3D · загрузка / 2D резерв",color=Gold,fontSize=10.sp,modifier=Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Night.copy(alpha=.65f)).padding(3.dp))
        beat?.let{current->
            Column(Modifier.align(Alignment.TopCenter).padding(top=76.dp).background(Night.copy(alpha=.78f),RoundedCornerShape(6.dp)).padding(horizontal=8.dp,vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
                current.effects.forEach{e->
                    Text((if(e.fromEnemy)"Враг: " else "Маг: ")+e.label+(if(e.critical)" · КРИТ!" else ""),color=e.kind.tint(),fontSize=12.sp,fontWeight=FontWeight.Bold)
                }
            }
            current.effects.forEach{e->
                if(phase.value>.59f||e.fromEnemy==e.toEnemy){
                    val sign=when(e.kind){EffectKind.HEAL,EffectKind.SHIELD,EffectKind.BOOST->"+";EffectKind.CONTROL->"↓";else->"−"}
                    Text(if(e.absorbed>0)"Щит −${e.absorbed}"+(if(e.amount>e.absorbed)" · HP −${e.amount-e.absorbed}" else "") else sign+e.amount,color=e.kind.tint(),fontSize=22.sp,fontWeight=FontWeight.Bold,
                        modifier=Modifier.align(if(e.toEnemy)Alignment.CenterEnd else Alignment.BottomCenter).padding(24.dp).offset(y=(-55*phase.value).dp))
                }
            }
        }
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

private fun DrawScope.perspectiveFloor(w:Float,h:Float) {
    val horizon=h*.35f
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1023),Color(0xFF35405D),Color(0xFF776076),Color(0xFF1C202D)),endY=h))
    val moon=Offset(w*.62f,h*.19f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFE5D4FF).copy(alpha=.55f),Color.Transparent),moon,h*.26f),h*.26f,moon)
    drawCircle(Color(0xFFE0D8ED),h*.045f,moon)
    for(i in 0..28){val x=w*((i*73%101)/101f);val y=h*(.05f+(i*19%29)/130f);drawCircle(Color(0xFFDCD7E8).copy(alpha=.3f+(i%3)*.13f),1.1f,Offset(x,y))}
    for(layer in 0..2){
        val path=Path().apply{moveTo(0f,horizon);for(k in 0..12){lineTo(w*k/12,horizon-h*(.04f+((k*17+layer*23)%9)*.013f)-layer*h*.025f)};lineTo(w,horizon+h*.12f);lineTo(0f,horizon+h*.12f);close()}
        drawPath(path,listOf(Color(0xFF34374C),Color(0xFF252B40),Color(0xFF191F33))[layer])
    }
    drawRect(Brush.verticalGradient(listOf(Color(0xFF45404F),Color(0xFF181D29),Color(0xFF0D111B)),startY=horizon,endY=h),Offset(0f,horizon),Size(w,h-horizon))
    val vp=Offset(w*.57f,horizon)
    for(k in -7..7)drawLine(Color(0xFF858093).copy(alpha=.25f),vp,Offset(w*.57f+k*w*.18f,h),1f)
    for(k in 1..11){val f=k/11f;val y=horizon+(h-horizon)*f*f;drawLine(Color(0xFF93879A).copy(alpha=.24f),Offset(0f,y),Offset(w,y),1f+f*1.1f)}
    for(side in listOf(-1f,1f)) for(i in 4 downTo 0){
        val f=(5-i)/5f;val x=vp.x+side*w*(.12f+.43f*f);val base=horizon+h*(.035f+.48f*f*f);val width=w*(.025f+.09f*f);val height=h*(.12f+.38f*f)
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF121726),Color(0xFF515166),Color(0xFF1D2336)),startX=x-width/2,endX=x+width/2),Offset(x-width/2,base-height),Size(width,height))
        drawRect(Color(0xFF32364A),Offset(x-width*.67f,base-height),Size(width*1.34f,height*.09f))
        val torch=Offset(x,base-height*.72f);val r=width*.8f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9A50).copy(alpha=.42f),Color.Transparent),torch,r),r,torch)
        drawOval(Color(0xFFEAA45F),torch-Offset(width*.07f,width*.18f),Size(width*.14f,width*.30f))
    }
    repeat(3){k->drawOval(Gold.copy(alpha=.20f),Offset(w*(.28f+k*.035f),h*(.505f+k*.008f)),Size(w*(.58f-k*.07f),h*(.13f-k*.016f)),style=Stroke(1.4f))}
}
private fun DrawScope.paintShape(path:Path,colors:List<Color>,top:Float,bottom:Float,edge:Color?=null) {
    drawPath(path,Brush.verticalGradient(colors,startY=top,endY=bottom))
    if(edge!=null)drawPath(path,edge,style=Stroke(1.2f))
}
private fun DrawScope.backMage(dead:Boolean) {
    val edge=Color(0xFFB59B64)
    drawOval(Color.Black.copy(alpha=.55f),Offset(-57f,-5f),Size(114f,15f))
    val cloak=Path().apply{moveTo(-13f,-90f);cubicTo(-36f,-88f,-47f,-73f,-49f,-49f);lineTo(-61f,4f);quadraticBezierTo(-20f,-4f,0f,5f);quadraticBezierTo(27f,-3f,55f,3f);lineTo(41f,-51f);cubicTo(34f,-78f,24f,-89f,13f,-90f);close()}
    paintShape(cloak,listOf(Color(0xFF45577F),Color(0xFF1B284A),Color(0xFF101522)),-92f,5f,edge)
    val shoulder=Path().apply{moveTo(-42f,-72f);quadraticBezierTo(0f,-96f,39f,-72f);lineTo(26f,-56f);quadraticBezierTo(0f,-69f,-28f,-54f);close()}
    paintShape(shoulder,listOf(Color(0xFF5D6D96),Color(0xFF283959)),-92f,-54f,edge)
    for(k in -2..2){val x=k*12f;val fold=Path().apply{moveTo(x*.5f,-60f);cubicTo(x-4,-35f,x+6,-19f,x*1.9f,0f)};drawPath(fold,Color(0xFF8090B2).copy(alpha=.22f),style=Stroke(1.4f))}
    val hood=Path().apply{moveTo(-24f,-83f);cubicTo(-30f,-100f,-18f,-124f,0f,-132f);cubicTo(18f,-123f,29f,-101f,24f,-83f);quadraticBezierTo(0f,-72f,-24f,-83f);close()}
    paintShape(hood,listOf(Color(0xFF65769A),Color(0xFF2A3C63),Color(0xFF17233D)),-132f,-78f,edge)
    drawPath(Path().apply{moveTo(0f,-129f);quadraticBezierTo(-3f,-101f,0f,-82f)},Color(0xFFB2B4CB).copy(alpha=.38f),style=Stroke(1.5f))
    drawLine(edge,Offset(-33f,-42f),Offset(33f,-42f),2f)
    drawCircle(edge,5f,Offset(0f,-68f),style=Stroke(1.4f))
    val arm=Path().apply{moveTo(26f,-72f);quadraticBezierTo(43f,-73f,48f,-60f);lineTo(52f,-78f);lineTo(62f,-75f);quadraticBezierTo(57f,-40f,43f,-43f);lineTo(25f,-54f);close()}
    paintShape(arm,listOf(Color(0xFF53658E),Color(0xFF1C2949)),-85f,-40f,edge)
    drawCircle(Color(0xFFB79C85),5f,Offset(56f,-76f))
    drawLine(Color(0xFF74533D),Offset(53f,-5f),Offset(63f,-107f),5f,cap=StrokeCap.Round)
    val gem=Offset(64f,-111f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFDBF4FF),Color(0xFF597BFF).copy(alpha=.6f),Color.Transparent),gem,15f),15f,gem)
    poly(Color(0xFFB7E5FF),gem.x,gem.y-8,gem.x+5,gem.y,gem.x,gem.y+8,gem.x-5,gem.y,outline=edge)
    if(dead)drawPath(cloak,Color.Black.copy(alpha=.45f))
}
private fun DrawScope.frontEnemy(kind:EnemyKind,dead:Boolean) {
    if(kind!=EnemyKind.DRAGON){enemyArt(kind,dead);return}
    val edge=Color(0xFFB47555)
    drawOval(Color.Black.copy(alpha=.55f),Offset(-62f,-6f),Size(124f,15f))
    for(side in listOf(-1f,1f)){
        val wing=Path().apply{moveTo(side*12f,-48f);cubicTo(side*16f,-80f,side*38f,-114f,side*71f,-119f);quadraticBezierTo(side*54f,-87f,side*76f,-50f);quadraticBezierTo(side*51f,-68f,side*44f,-37f);quadraticBezierTo(side*28f,-52f,side*16f,-23f);close()}
        paintShape(wing,listOf(Color(0xFF9E493D),Color(0xFF4A2132),Color(0xFF261827)),-119f,-23f,edge)
        for(k in 0..2){val vein=Path().apply{moveTo(side*15f,-44f);quadraticBezierTo(side*(32+k*9f),-84f,side*(44+k*14f),(-37-k*21).toFloat())};drawPath(vein,edge.copy(alpha=.6f),style=Stroke(1.3f))}
        val leg=Path().apply{moveTo(side*18f,-35f);quadraticBezierTo(side*44f,-29f,side*33f,-9f);lineTo(side*45f,0f);lineTo(side*15f,0f);lineTo(side*10f,-22f);close()}
        paintShape(leg,listOf(Color(0xFFAA5442),Color(0xFF542534)),-35f,0f,edge)
    }
    val body=Path().apply{moveTo(-22f,-70f);cubicTo(-30f,-46f,-27f,-11f,0f,-7f);cubicTo(27f,-11f,30f,-46f,22f,-70f);close()}
    paintShape(body,listOf(Color(0xFFB35840),Color(0xFF75382E),Color(0xFF3A2031)),-70f,-7f,edge)
    for(k in 0..5){val y=-57f+k*8f;val w=15f-k*.7f;val plate=Path().apply{moveTo(-w,y);quadraticBezierTo(0f,y+6f,w,y)};drawPath(plate,Color(0xFFDE9C62).copy(alpha=.7f),style=Stroke(2.4f))}
    for(side in listOf(-1f,1f)){
        val horn=Path().apply{moveTo(side*13f,-92f);quadraticBezierTo(side*31f,-104f,side*24f,-128f);quadraticBezierTo(side*13f,-110f,side*6f,-100f);close()}
        paintShape(horn,listOf(Color(0xFFEAD3A4),Color(0xFF8C654E)),-128f,-92f,edge)
    }
    val head=Path().apply{moveTo(-25f,-98f);lineTo(-12f,-108f);lineTo(12f,-108f);lineTo(25f,-98f);quadraticBezierTo(28f,-80f,16f,-70f);lineTo(0f,-63f);lineTo(-16f,-70f);quadraticBezierTo(-28f,-80f,-25f,-98f);close()}
    paintShape(head,listOf(Color(0xFFC86C49),Color(0xFF81382F),Color(0xFF4A2330)),-108f,-63f,edge)
    for(side in listOf(-1f,1f)){val eye=Offset(side*12f,-88f);if(!dead){drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD77A),Color.Transparent),eye,9f),9f,eye);drawOval(Color(0xFFFFDE82),eye-Offset(4f,2f),Size(8f,4f));drawLine(Color(0xFF32151D),eye-Offset(0f,2f),eye+Offset(0f,2f),1.2f)}}
    poly(Color(0xFFBD6447),-14f,-79f,14f,-79f,18f,-69f,0f,-65f,-18f,-69f,outline=edge)
    drawLine(Color(0xFF381C25),Offset(-13f,-70f),Offset(13f,-70f),2f)
    if(dead)drawPath(body,Color.Black.copy(alpha=.5f))
}


/** Artwork layers are optional until final assets are imported; combat coordinates remain independent. */
internal fun loadArt(context:Context,path:String):ImageBitmap? =
    runCatching{ArtPack.open(context,path).use{BitmapFactory.decodeStream(it)?.asImageBitmap()}}.getOrNull()

private fun DrawScope.drawArt(bitmap:ImageBitmap,position:Offset,extent:Size,alpha:Float=1f){
    drawImage(bitmap,dstOffset=IntOffset(position.x.roundToInt(),position.y.roundToInt()),
        dstSize=IntSize(extent.width.roundToInt().coerceAtLeast(1),extent.height.roundToInt().coerceAtLeast(1)),
        alpha=alpha,filterQuality=FilterQuality.Medium)
}
private fun DrawScope.drawBackdrop(bitmap:ImageBitmap){
    val scale=max(size.width/bitmap.width,size.height/bitmap.height)
    val width=bitmap.width*scale;val height=bitmap.height*scale
    drawArt(bitmap,Offset((size.width-width)/2,(size.height-height)/2),Size(width,height))
}

private fun DrawScope.drawMagicSprite(image:ImageBitmap,center:Offset,extent:Float,alpha:Float,degrees:Float){
    val fit=extent.coerceAtLeast(1f)/max(image.width,image.height)
    val w=image.width*fit;val h=image.height*fit
    withTransform({rotate(degrees,center)}){
        drawArt(image,center-Offset(w/2,h/2),Size(w,h),alpha.coerceIn(0f,1f))
    }
}


internal fun barrierEnvelope(phase:Float):Float {
    fun smooth(t:Float):Float {val x=t.coerceIn(0f,1f);return x*x*(3f-2f*x)}
    return smooth(phase/.25f)*smooth((1f-phase)/.20f)
}
