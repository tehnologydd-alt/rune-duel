package com.tehnologydd.runeduel

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.clipToBounds
import com.tehnologydd.runeduel.domain.EnemyKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

private enum class EditorActor(val label:String){ MAGE("Маг"), GUARDIAN("Страж"), WITCH("Ведьма") }
private enum class PreviewMotion(val label:String,val action:RigAction){ IDLE("Стойка",RigAction.IDLE), ATTACK("Атака",RigAction.ATTACK), GUARD("Защита",RigAction.GUARD), HIT("Урон",RigAction.HIT) }
private enum class MarkerMode(val label:String){ SELECTED("Метки: одна"), ALL("Метки: все"), NONE("Метки: нет") }

@Composable
internal fun RigEditor(profile:RigProfile,appearance:MageAppearance,onApply:(RigProfile)->Boolean,onClose:()->Unit){
    val context=LocalContext.current
    val revision=LocalArtRevision.current
    val scope=rememberCoroutineScope()
    val draftPrefs=remember(context){context.getSharedPreferences("rig_editor_draft",0)}
    var draft by remember{mutableStateOf(runCatching{draftPrefs.getString("draft",null)?.let(RigProfiles::decode)?:profile}.getOrDefault(profile))}
    LaunchedEffect(draft){draftPrefs.edit().putString("draft",RigProfiles.encode(draft)).apply()}
    var actor by remember{mutableStateOf(EditorActor.MAGE)}
    var selectedStaff by remember{mutableStateOf(appearance.staff)}
    var selectedHand by remember{mutableStateOf(appearance.hand)}
    var selected by remember{mutableStateOf("mage/"+appearance.staff+"_tip")}
    var motion by remember{mutableStateOf(PreviewMotion.IDLE)}
    var phase by remember{mutableFloatStateOf(.5f)}
    var playing by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("Выбери деталь и перетащи её пальцем.")}
    var confirmReset by remember{mutableStateOf(false)}
    var fullPreview by remember{mutableStateOf(false)}
    var poseMode by remember{mutableStateOf(true)}
    var markers by remember{mutableStateOf(MarkerMode.SELECTED)}
    var camera by remember(actor){mutableStateOf(RigPreviewCamera())}
    var panMode by remember{mutableStateOf(false)}
    val grip=if(selectedHand=="cast_hand_gold"||selectedHand=="cast_hand_royal")"grip_hand_gold" else "grip_hand_basic"
    val prefix=actor.name.lowercase()+"/"
    val parts=when(actor){
        EditorActor.MAGE->listOf(grip,selectedHand,selectedStaff+"_tip",selectedStaff+"_tail")
        EditorActor.GUARDIAN->listOf("head_idle","torso_front","arm_01","arm_03","leg_front_left","leg_front_right","hammer","shield","arm_01_fingers")
        EditorActor.WITCH->listOf("head_idle","hood_01","torso_02","robe_01","cloak_01","arm_01","arm_02","staff_ice","arm_01_fingers")
    }
    val keys=parts.flatMap{id->listOf(id)+JointCatalog.segments(actor.name.lowercase(),id)}.distinct().map{prefix+it}
    LaunchedEffect(keys){if(selected !in keys)selected=keys.first()}
    val book=remember(draft){RigPoseBook(draft)}
    val actorKey=actor.name.lowercase()
    val effective=book.resolve(actorKey,motion.action,phase)
    val poseEditing=poseMode&&RigPoseBook.posePart(selected)
    val baseA=draft[selected]?:RigAdjustment()
    val a=if(poseEditing)effective[selected]?:baseA else baseA
    val manual=!poseEditing
    fun stopAtFrame():Float {
        playing=false
        val at=if(motion==PreviewMotion.IDLE)0f else (phase*100f).roundToInt()/100f
        phase=at
        return at
    }
    fun set(value:RigAdjustment){
        if(baseA.locked)return
        if(poseEditing){
            val at=stopAtFrame()
            val current=RigPoseBook(draft)
            val state=current.resolve(actorKey,motion.action,at)
            draft=current.saveFrame(actorKey,motion.action,at,keys,state+(selected to value.bounded()))
        }else draft=RigEditLocks.change(draft,selected,value)
    }
    fun phaseKey(who:EditorActor,what:PreviewMotion)="phase_"+who.name+"_"+what.name
    fun rememberPhase(){draftPrefs.edit().putFloat(phaseKey(actor,motion),phase).apply()}
    fun changeMotion(next:PreviewMotion){
        rememberPhase()
        playing=false
        motion=next
        phase=if(next==PreviewMotion.IDLE)0f else draftPrefs.getFloat(phaseKey(actor,next),.5f).coerceIn(0f,1f)
    }
    fun changeActor(next:EditorActor){
        rememberPhase()
        playing=false
        actor=next
        motion=PreviewMotion.IDLE
        phase=0f
    }
    fun savePose(){
        val at=stopAtFrame()
        val current=RigPoseBook(draft)
        val next=current.saveFrame(actorKey,motion.action,at,keys,current.resolve(actorKey,motion.action,at))
        draft=next
        rememberPhase()
        message=if(onApply(next))"Поза «${motion.label}» · ${(at*100).roundToInt()}% сохранена" else "Поза в черновике. Не удалось применить карту."
    }
    val weaponKeys=keys.filter{it.endsWith("_tip")||it.endsWith("_tail")}
    val currentDraft by rememberUpdatedState(draft)
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch{
            message=runCatching{withContext(Dispatchers.IO){
                val stream=context.contentResolver.openOutputStream(uri)?:error("Не удалось открыть файл")
                stream.bufferedWriter().use{it.write(RigProfiles.encode(currentDraft))}
            };"Карта JSON сохранена."}.getOrElse{it.message?:"Ошибка экспорта"}
        }
    }
    val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            runCatching{withContext(Dispatchers.IO){
                val input=context.contentResolver.openInputStream(uri)?:error("Не удалось открыть файл")
                input.bufferedReader().use{reader->
                    val out=StringBuilder();val buffer=CharArray(4096)
                    while(true){val count=reader.read(buffer);if(count<0)break;require(out.length+count<=RigProfiles.MAX_JSON){"Файл слишком большой"};out.append(buffer,0,count)}
                    RigProfiles.decode(out.toString())
                }
            }}.onSuccess{draft=it;message="Карта загружена. Нажми «Сохранить»."}.onFailure{message=it.message?:"Ошибка импорта"}
        }
    }
    val images=remember(context,revision,actor){
        val ids=when(actor){EditorActor.MAGE->RigCatalog.mage;EditorActor.GUARDIAN->RigCatalog.guardian;EditorActor.WITCH->RigCatalog.witch}
        prepareGripLayers(actor.name.lowercase(),ids.mapNotNull{id->loadArt(context,"art/sprites/"+actor.name.lowercase()+"/$id.png")?.let{id to it}}.toMap())
    }
    val backdrop=remember(context,revision){loadArt(context,"art/arena.webp")}
    val ready=when(actor){
        EditorActor.MAGE->images.keys.containsAll(listOf(selectedStaff,grip,selectedHand))
        EditorActor.GUARDIAN->images.keys.containsAll(RigCatalog.guardian)
        EditorActor.WITCH->images.keys.containsAll(RigCatalog.witch)
    }
    val handles=remember{mutableMapOf<String,RigHandle>()}
    val bounds=remember{mutableMapOf<String,Rect>()}
    val alphaBounds=remember(images){images.mapValues{spriteAlphaBounds(it.value)}}
    val virtualW=360f;val virtualH=600f
    val cameraCenter=Offset(virtualW/2,virtualH/2)
    fun fitCharacter(){
        val all=bounds.values.reduceOrNull{a,b->unionRigBounds(a,b)}
        if(all!=null)camera=RigPreviewCamera.fit(all,virtualW,virtualH)
    }
    fun focusPart(){
        val area=bounds[selected]
        if(area!=null)camera=RigPreviewCamera.fit(area,virtualW,virtualH,.72f)
        else handles[selected]?.let{camera=camera.copy(zoom=3f).centerOn(it.center,cameraCenter)}
    }
    fun centerCharacter(){
        val all=bounds.values.reduceOrNull{a,b->unionRigBounds(a,b)}
        if(all!=null)camera=camera.centerOn(all.center,cameraCenter)
    }
    fun zoomBy(multiplier:Float){camera=camera.transform(multiplier,Offset.Zero,cameraCenter,cameraCenter)}
    val currentCamera by rememberUpdatedState(camera)
    val currentPanMode by rememberUpdatedState(panMode)
    val changeCamera by rememberUpdatedState<(Float,Offset,Offset)->Unit>({z,d,at->
        camera=camera.transform(z,d,at,cameraCenter)
    })
    val resetCamera by rememberUpdatedState<()->Unit>({camera=RigPreviewCamera()})
    val kind=if(actor==EditorActor.WITCH)EnemyKind.WITCH else EnemyKind.GUARDIAN
    val rigHeight=ArenaPerspective.enemyHeight(virtualW,virtualH,kind)
    val currentActor by rememberUpdatedState(actor)
    val currentSelected by rememberUpdatedState(selected)
    val currentPoseMode by rememberUpdatedState(poseMode)
    val updateDrag by rememberUpdatedState<(Offset)->Unit>({delta->
        val key=currentSelected
        val h=handles[key]
        if(h!=null&&draft[key]?.locked!=true){
            val factor=if(currentActor==EditorActor.MAGE)virtualW/300f else ArenaPerspective.enemyHeight(virtualW,virtualH,if(currentActor==EditorActor.WITCH)EnemyKind.WITCH else EnemyKind.GUARDIAN)/300f
            if(currentPoseMode&&RigPoseBook.posePart(key)){
                val at=stopAtFrame()
                val current=RigPoseBook(draft)
                val state=current.resolve(actor.name.lowercase(),motion.action,at)
                val updated=RigPoseEditing.drag(state,key,handles,delta,factor)
                if(updated!=state)draft=current.saveFrame(actor.name.lowercase(),motion.action,at,keys,updated)
            }else{
                val d=rotatePoint(delta,Offset.Zero,-h.axes)/factor.coerceAtLeast(.001f)
                val old=draft[key]?:RigAdjustment()
                draft=RigEditLocks.change(draft,key,old.copy(dx=old.dx+d.x,dy=old.dy+d.y))
            }
        }
    })
    LaunchedEffect(playing,motion){
        if(playing&&motion!=PreviewMotion.IDLE){
            val start=withFrameNanos{it}
            while(true)withFrameNanos{phase=((it-start)%1_800_000_000L)/1_800_000_000f}
        }
    }
    val basePose=RigMotion.pose(0f,if(motion==PreviewMotion.IDLE)0f else phase,motion==PreviewMotion.ATTACK,motion==PreviewMotion.HIT,false,motion==PreviewMotion.GUARD)
    val pose=if(motion==PreviewMotion.GUARD)basePose.copy(guard=defenseLift(phase)) else basePose
    BackHandler(onBack=onClose)
    var fileMenu by remember{mutableStateOf(false)}
    var quickParameter by remember(selected,poseEditing){mutableStateOf("Угол")}
    Scaffold(containerColor=Night,contentWindowInsets=WindowInsets.safeDrawing,topBar={
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal)).background(Night).padding(horizontal=6.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Конструктор",color=Gold,fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),maxLines=1)
            TextButton(onClick={fullPreview=!fullPreview},contentPadding=PaddingValues(horizontal=5.dp)){Text(if(fullPreview)"Больше настроек" else "Больше кадра",fontSize=10.sp)}
            Box{
                TextButton(onClick={fileMenu=true},contentPadding=PaddingValues(horizontal=5.dp)){Text("Карта ▾",fontSize=11.sp)}
                DropdownMenu(expanded=fileMenu,onDismissRequest={fileMenu=false}){
                    DropdownMenuItem(text={Text("Сохранить всю карту")},onClick={fileMenu=false;playing=false;message=if(onApply(draft))"Вся карта сохранена и применена" else "Не удалось сохранить"})
                    DropdownMenuItem(text={Text("Экспорт JSON")},onClick={fileMenu=false;export.launch("rune-duel-rig.json")})
                    DropdownMenuItem(text={Text("Импорт JSON")},onClick={fileMenu=false;importer.launch(arrayOf("application/json","text/plain","application/octet-stream"))})
                }
            }
            TextButton(onClick=onClose,contentPadding=PaddingValues(horizontal=5.dp)){Text("Закрыть",fontSize=11.sp)}
        }
    }){insets->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).padding(4.dp)){
            val wide=maxWidth>maxHeight
            val previewPane:@Composable (Modifier)->Unit={paneModifier->
                Column(paneModifier,verticalArrangement=Arrangement.spacedBy(2.dp)){
                Canvas(Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color(0xFF151322),RoundedCornerShape(8.dp))
                    .border(1.dp,Gold.copy(alpha=.65f),RoundedCornerShape(8.dp))
                    .pointerInput(Unit){
                        var lastTap=-1000L
                        var lastPosition=Offset.Zero
                        awaitEachGesture{
                            val down=awaitFirstDown(requireUnconsumed=false)
                            var moved=false
                            var multi=false
                            var accumulated=Offset.Zero
                            var active=true
                            while(active){
                                val event=awaitPointerEvent()
                                if(event.changes.any{it.isConsumed})break
                                val count=event.changes.count{it.pressed&&it.previousPressed}
                                val fit=min(size.width/virtualW,size.height/virtualH)
                                if(fit<=0f)break
                                val origin=Offset((size.width-virtualW*fit)/2,(size.height-virtualH*fit)/2)
                                if(event.changes.count{it.pressed}>1){multi=true;moved=true}
                                val delta=event.calculatePan()
                                if(count>=2){
                                    val centroid=event.calculateCentroid(useCurrent=false)
                                    if(centroid.x.isFinite()&&centroid.y.isFinite()){
                                        changeCamera(event.calculateZoom(),delta/fit,(centroid-origin)/fit)
                                    }
                                    event.changes.forEach{it.consume()}
                                }else if(count==1&&!multi){
                                    accumulated+=delta
                                    if(moved||accumulated.getDistance()>viewConfiguration.touchSlop){
                                        val step=if(moved)delta else accumulated
                                        moved=true
                                        if(currentPanMode)changeCamera(1f,step/fit,cameraCenter)
                                        else updateDrag(step/(fit*currentCamera.zoom))
                                        event.changes.forEach{it.consume()}
                                    }
                                }else if(multi){
                                    event.changes.forEach{it.consume()}
                                }
                                active=event.changes.any{it.pressed}
                                if(!active&&!moved){
                                    val up=event.changes.firstOrNull{it.id==down.id}?:down
                                    if(up.uptimeMillis-down.uptimeMillis<300L){
                                        if(up.uptimeMillis-lastTap in 1L..350L && (down.position-lastPosition).getDistance()<viewConfiguration.touchSlop*3f){
                                            resetCamera();lastTap=-1000L;up.consume()
                                        }else{lastTap=up.uptimeMillis;lastPosition=down.position}
                                    }
                                }
                            }
                        }
                    }){
                    val fit=min(size.width/virtualW,size.height/virtualH)
                    val origin=Offset((size.width-virtualW*fit)/2,(size.height-virtualH*fit)/2)
                    handles.clear();bounds.clear()
                    withTransform({translate(origin.x,origin.y);scale(fit,fit,Offset.Zero)}){
                        drawRect(Night,size=androidx.compose.ui.geometry.Size(virtualW,virtualH))
                        backdrop?.let{
                            drawImage(it,dstSize=androidx.compose.ui.unit.IntSize(virtualW.toInt(),virtualH.toInt()),alpha=.62f)
                        }
                        for(i in 1..5)drawLine(Color.White.copy(alpha=.10f),Offset(virtualW*i/6,0f),Offset(virtualW*i/6,virtualH),1f)
                        for(i in 1..9)drawLine(Color.White.copy(alpha=.10f),Offset(0f,virtualH*i/10),Offset(virtualW,virtualH*i/10),1f)
                        // Background and grid are outside the character camera transform.
                        withTransform({
                            translate(cameraCenter.x+camera.pan.x,cameraCenter.y+camera.pan.y)
                            scale(camera.zoom,camera.zoom,Offset.Zero)
                            translate(-cameraCenter.x,-cameraCenter.y)
                        }){
                        val cal=RigCalibration(effective,observePart={key,part,world->
                            alphaBounds[part.id]?.let{alpha->
                                val area=renderedRigBounds(part,images,alpha,world)
                                bounds[key]=unionRigBounds(bounds[key],area)
                            }
                        }){handles[it.key]=it}
                        val anchor=when(actor){
                            EditorActor.MAGE->drawMageRig(images,virtualW,virtualH,pose,selectedStaff,selectedHand,cal){hand->
                                if(motion==PreviewMotion.GUARD)drawFrontWard(heroFrontWard(virtualW,virtualH,hand),Color(0xFF64E5FF),frontalOpacity(phase),phase*2f,growth=frontalGrowth(phase))
                            }
                            EditorActor.GUARDIAN->drawEnemyRig(EnemyKind.GUARDIAN,images,ArenaPerspective.enemyFeet(virtualW,virtualH,kind),rigHeight,pose,motion==PreviewMotion.ATTACK,motion==PreviewMotion.HIT,cal)
                            EditorActor.WITCH->drawEnemyRig(EnemyKind.WITCH,images,ArenaPerspective.enemyFeet(virtualW,virtualH,kind),rigHeight,pose,motion==PreviewMotion.ATTACK,motion==PreviewMotion.HIT,cal)
                        }
                        if(actor!=EditorActor.MAGE&&motion==PreviewMotion.GUARD&&anchor!=null){
                            val tint=if(actor==EditorActor.WITCH)Color(0xFFA7C4FF) else Color(0xFFB6E8DC)
                            drawFrontWard(enemyFrontWard(ArenaPerspective.enemyFeet(virtualW,virtualH,kind),rigHeight,anchor.ward,virtualW),tint,frontalOpacity(phase),phase*2f,growth=frontalGrowth(phase))
                        }
                        // Fixed screen-size fine ticks; no rings covering the artwork.
                        val screenScale=(fit*camera.zoom).coerceAtLeast(.001f)
                        val tick=2.5.dp.toPx()/screenScale
                        val stroke=.7.dp.toPx()/screenScale
                        if(markers==MarkerMode.ALL)handles.values.forEach{h->
                            val parent=RigPoseEditing.parent(h.key,handles.keys)?.let{handles[it]}
                            if(parent!=null)drawLine(Color(0xFF63DFD4).copy(alpha=.36f),parent.center,h.center,stroke)
                        }
                        if(markers!=MarkerMode.NONE)handles.values.filter{markers==MarkerMode.ALL||it.key==selected}.forEach{h->
                            val color=if(draft[h.key]?.locked==true)Color(0xFF80D6A4) else if(h.key==selected)Gold else Color.White.copy(alpha=.45f)
                            val length=if(h.key==selected)tick else tick*.55f
                            val gap=length*.28f
                            drawLine(color,h.center-Offset(length,0f),h.center-Offset(gap,0f),stroke)
                            drawLine(color,h.center+Offset(gap,0f),h.center+Offset(length,0f),stroke)
                            drawLine(color,h.center-Offset(0f,length),h.center-Offset(0f,gap),stroke)
                            drawLine(color,h.center+Offset(0f,gap),h.center+Offset(0f,length),stroke)
                        }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                    OutlinedButton(onClick={zoomBy(1f/1.25f)},contentPadding=PaddingValues(4.dp),modifier=Modifier.width(43.dp)){Text("−")}
                    TextButton(onClick={camera=RigPreviewCamera()},contentPadding=PaddingValues(3.dp)){Text("${(camera.zoom*100).roundToInt()}%",fontSize=12.sp)}
                    OutlinedButton(onClick={zoomBy(1.25f)},contentPadding=PaddingValues(4.dp),modifier=Modifier.width(43.dp)){Text("+")}
                    TextButton(onClick={fitCharacter()},contentPadding=PaddingValues(3.dp)){Text("Вписать",fontSize=11.sp)}
                    TextButton(onClick={centerCharacter()},contentPadding=PaddingValues(3.dp)){Text("Центр",fontSize=11.sp)}

                    FilterChip(selected=panMode,onClick={panMode=!panMode},label={Text(if(panMode)"Сдвиг" else "Деталь",fontSize=11.sp)})
                    OutlinedButton(onClick={focusPart()},contentPadding=PaddingValues(4.dp)){Text("Фокус",fontSize=11.sp)}
                }

                }
            }
            val controlPane:@Composable (Modifier)->Unit={paneModifier->
                Column(paneModifier,verticalArrangement=Arrangement.spacedBy(2.dp)){
                    // The selected part and angle remain visible while other settings scroll.
                    EditorChoice("Деталь",selected,keys){selected=it}
                    val parameter=if(manual)quickParameter else "Угол"
                    val quickValue=when(parameter){"X"->a.dx;"Y"->a.dy;"Размер"->a.scale;else->a.angle}
                    val quickRange=when(parameter){"X","Y"->-150f..150f;"Размер"->.35f..2.5f;else->-180f..180f}
                    val step=if(parameter=="Размер").01f else 1f
                    fun changeQuick(value:Float){
                        val v=value.coerceIn(quickRange.start,quickRange.endInclusive)
                        set(when(parameter){"X"->a.copy(dx=v);"Y"->a.copy(dy=v);"Размер"->a.copy(scale=v);else->a.copy(angle=v)})
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)){
                        var quickMenu by remember{mutableStateOf(false)}
                        Box{
                            TextButton(onClick={quickMenu=true},enabled=manual,modifier=Modifier.width(57.dp),contentPadding=PaddingValues(1.dp)){Text(if(manual)"$parameter ▾" else "Угол",fontSize=10.sp,maxLines=1)}
                            DropdownMenu(expanded=quickMenu,onDismissRequest={quickMenu=false}){
                                listOf("Угол","X","Y","Размер").forEach{item->DropdownMenuItem(text={Text(item)},onClick={quickParameter=item;quickMenu=false})}
                            }
                        }
                        TextButton(onClick={changeQuick(quickValue-step)},enabled=!a.locked,modifier=Modifier.width(38.dp),contentPadding=PaddingValues(1.dp)){Text("−",fontSize=15.sp)}
                        Slider(value=quickValue,onValueChange={changeQuick(it)},enabled=!a.locked,valueRange=quickRange,modifier=Modifier.weight(1f).height(36.dp))
                        TextButton(onClick={changeQuick(quickValue+step)},enabled=!a.locked,modifier=Modifier.width(38.dp),contentPadding=PaddingValues(1.dp)){Text("+",fontSize=15.sp)}
                        Text(if(parameter=="Размер")"${(quickValue*100).roundToInt()}%" else "%.1f".format(java.util.Locale.US,quickValue)+(if(parameter=="Угол")"°" else ""),fontSize=11.sp,color=Gold,modifier=Modifier.width(46.dp))
                    }
                    HorizontalDivider(color=Gold.copy(alpha=.35f))
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    EditorActor.entries.forEach{item->FilterChip(selected=actor==item,onClick={if(actor!=item)changeActor(item)},label={Text(item.label,fontSize=12.sp)},modifier=Modifier.weight(1f))}
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=poseMode,onClick={poseMode=true},label={Text("Поза · IK",fontSize=11.sp)})
                    FilterChip(selected=!poseMode,onClick={poseMode=false},label={Text("Крепления",fontSize=11.sp)})
                    FilterChip(selected=markers!=MarkerMode.NONE,onClick={markers=MarkerMode.entries[(markers.ordinal+1)%MarkerMode.entries.size]},label={Text(markers.label,fontSize=10.sp)})
                }

                Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
                    PreviewMotion.entries.forEach{item->
                        FilterChip(selected=motion==item,onClick={if(motion!=item)changeMotion(item)},label={Text(item.label,fontSize=10.sp)},modifier=Modifier.weight(1f))
                    }
                }
                if(motion!=PreviewMotion.IDLE)Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={playing=!playing}){Text(if(playing)"Пауза" else "Пуск",fontSize=11.sp)}
                    Slider(value=phase,onValueChange={playing=false;phase=(it*100f).roundToInt()/100f;rememberPhase()},modifier=Modifier.weight(1f))
                    Text("${(phase*100).roundToInt()}%",fontSize=11.sp)
                }
                val savedFrames=book.frames(actorKey,motion.action)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    Button(onClick={savePose()},modifier=Modifier.weight(1f),contentPadding=PaddingValues(6.dp)){Text("Сохранить позу · ${motion.label}",fontSize=12.sp)}
                    TextButton(onClick={
                        val at=stopAtFrame()
                        draft=RigPoseBook(draft).resetFrame(actorKey,motion.action,at)
                        message="Ключевой кадр сброшен (зафиксированные детали сохранены)"
                    },contentPadding=PaddingValues(4.dp)){Text("Сброс кадра",fontSize=10.sp)}
                }
                if(savedFrames.isNotEmpty()){
                    Text(if(motion==PreviewMotion.IDLE)"Стойка сохранена" else "Ключевые кадры · нажми для перехода",fontSize=10.sp,color=Gold)
                    if(motion!=PreviewMotion.IDLE)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                        savedFrames.forEach{frame->FilterChip(selected=(phase*100).roundToInt()==frame,onClick={playing=false;phase=frame/100f;rememberPhase()},label={Text("$frame%",fontSize=11.sp)})}
                    }
                }

                Button(onClick={draft=RigEditLocks.toggle(draft,selected);message=if(draft[selected]?.locked==true)"Деталь зафиксирована. Сохрани карту для применения." else "Деталь разблокирована."},modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(6.dp)){
                    Text(if(a.locked)"Разблокировать деталь" else "Зафиксировать деталь",fontSize=12.sp)
                }
                if(weaponKeys.isNotEmpty())Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    val allLocked=weaponKeys.all{draft[it]?.locked==true}
                    OutlinedButton(onClick={draft=RigEditLocks.setAll(draft,weaponKeys,!allLocked);message=if(allLocked)"Окончания разблокированы" else "Окончания оружия зафиксированы"},modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text(if(allLocked)"Разблокировать оружие" else "Зафиксировать оружие",fontSize=11.sp)}
                }

                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    if(actor==EditorActor.MAGE){
                        EditorChoice("Посох",selectedStaff,RigCatalog.mage.filter{it.startsWith("staff_")}){selectedStaff=it;selected="mage/"+it+"_tip"}
                        EditorChoice("Левая кисть",selectedHand,RigCatalog.mage.filter{it.startsWith("cast_hand_")}){selectedHand=it;selected="mage/"+it}
                    }
                    if(a.locked)Text("Деталь зафиксирована. Для изменения сначала разблокируй.",fontSize=12.sp,color=Gold)
                    if(!a.locked){
                    Text("План отрисовки",fontSize=12.sp,color=Gold)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        listOf(-1 to "Задний",0 to "Обычный",1 to "Передний").forEach{(z,label)->
                            FilterChip(selected=(if(a.layer==0&&a.front)1 else a.layer)==z,onClick={draft=RigEditLocks.change(draft,selected,baseA.copy(layer=z,front=z==1))},label={Text(label,fontSize=11.sp)},modifier=Modifier.weight(1f))
                        }
                    }
                    if(manual){
                    Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
                        Text("X/Y",fontSize=11.sp,color=Gold,modifier=Modifier.weight(1f))
                        listOf("←" to Offset(-1f,0f),"↑" to Offset(0f,-1f),"↓" to Offset(0f,1f),"→" to Offset(1f,0f)).forEach{(label,d)->
                            OutlinedButton(onClick={set(a.copy(dx=a.dx+d.x,dy=a.dy+d.y))},modifier=Modifier.width(42.dp),contentPadding=PaddingValues(1.dp)){Text(label)}
                        }
                    }
                    EditSlider("X",a.dx,-150f..150f){set(a.copy(dx=it))}
                    EditSlider("Y",a.dy,-150f..150f){set(a.copy(dy=it))}
                    EditSlider("Размер",a.scale,.35f..2.5f){set(a.copy(scale=it))}
                    }
                    if(manual){
                    EditSlider("Центр вращения X",a.pivotX,-1f..1f){set(a.copy(pivotX=it))}
                    EditSlider("Центр вращения Y",a.pivotY,-1f..1f){set(a.copy(pivotY=it))}
                    if(!selected.endsWith("_fingers")){
                        EditSlider("Точка хвата / эффекта X",a.socketX,-1f..1f){set(a.copy(socketX=it))}
                        EditSlider("Точка хвата / эффекта Y",a.socketY,-1f..1f){set(a.copy(socketY=it))}
                    }else Text("Пальцы всегда поверх рукояти. Кисть, держак и окончания оружия имеют отдельные крепления.",fontSize=11.sp,color=Gold)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=a.flip,onCheckedChange={set(a.copy(flip=it))});Text("Отразить",fontSize=12.sp,modifier=Modifier.weight(1f))
                        
                    }
                    }
                    Row{
                        TextButton(onClick={draft=if(poseEditing)RigPoseBook(draft).resetPart(selected,motion.action,stopAtFrame()) else draft-selected}){Text("Сброс детали",fontSize=11.sp)}
                        TextButton(onClick={confirmReset=true}){Text("Сброс незакреплённых",fontSize=11.sp)}
                    }
                    }
                }

                        Text(message,fontSize=11.sp,color=Gold)
                        if(!ready)Text("Сначала установи игровой пакет спрайтов V2 в настройках.",color=Color(0xFFFFA778),fontSize=12.sp)
                        Text("Два пальца — масштаб и сдвиг. Двойное касание — 100%. В режиме IK сохраняются отдельные позы; крепления и оружие общие.",fontSize=10.sp,color=Gold)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            val fraction=if(fullPreview).62f else .50f
            if(wide){
                Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    previewPane(Modifier.weight(fraction).fillMaxHeight())
                    controlPane(Modifier.weight(1f-fraction).fillMaxHeight())
                }
            }else{
                Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    previewPane(Modifier.weight(fraction).fillMaxWidth())
                    controlPane(Modifier.weight(1f-fraction).fillMaxWidth())
                }
            }
        }
    }
    if(confirmReset)AlertDialog(onDismissRequest={confirmReset=false},title={Text("Сбросить незакреплённые настройки?")},text={Text("Зафиксированные детали и сохранённые позы останутся. Сбросятся только незакреплённые общие крепления. Карта изменится после применения.")},confirmButton={TextButton(onClick={draft=draft.filterKeys{RigPoseBook.isPoseKey(it)}+RigEditLocks.resetUnlocked(draft.filterKeys{!RigPoseBook.isPoseKey(it)});confirmReset=false}){Text("Сбросить")}},dismissButton={TextButton(onClick={confirmReset=false}){Text("Отмена")}})
}

private fun partLabel(id:String):String {
    val key=id.substringAfterLast('/')
    val label=when{
        key.endsWith("_lower")->if(key.startsWith("leg_"))"Голень · " else "Предплечье · "
        key.endsWith("_hand")->if(key.startsWith("leg_"))"Стопа · " else "Кисть · "
        key.endsWith("_grip")->"Держак · "
        key.endsWith("_tip")->"Верхняя половина · "
        key.endsWith("_tail")->"Нижняя половина · "
        else->null
    }
    if(label!=null)return label+partLabel(key.substringBeforeLast('_'))
    return when(key){
    "grip_hand_basic_fingers","grip_hand_gold_fingers","arm_01_fingers"->"Пальцы поверх рукояти"
    "hood_front"->"Капюшон · передняя кромка";"head_idle"->"Голова";"torso_front","torso_02"->"Корпус";"arm_01"->"Рука с оружием";"arm_02","arm_03"->"Защитная рука"
    "leg_front_left"->"Левая нога";"leg_front_right"->"Правая нога";"shield"->"Щит";"hammer"->"Молот";"hood_01"->"Капюшон · основание";"robe_01"->"Юбка";"cloak_01"->"Плащ"
    "staff_ice"->"Ледяной посох";"staff_fire"->"Огненный посох";"staff_amethyst"->"Аметистовый посох";"staff_nature"->"Природный посох";"staff_skull"->"Посох черепа"
    "grip_hand_basic","grip_hand_gold"->"Правая рука";"cast_hand_basic"->"Базовая левая рука";"cast_hand_gold"->"Золотая левая рука";"cast_hand_royal"->"Королевская левая рука";else->id
    }
}
@Composable private fun EditorChoice(label:String,selected:String,choices:List<String>,onSelect:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(label,fontSize=11.sp,modifier=Modifier.width(58.dp))
        Box(Modifier.weight(1f)){
            OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(4.dp)){Text(partLabel(selected)+" ▾",fontSize=11.sp,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)}
            DropdownMenu(expanded=open,onDismissRequest={open=false}){choices.forEach{item->DropdownMenuItem(text={Text(partLabel(item))},onClick={open=false;onSelect(item)})}}
        }
    }
}
@Composable private fun EditSlider(label:String,value:Float,range:ClosedFloatingPointRange<Float>,onChange:(Float)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(label,fontSize=10.sp,modifier=Modifier.width(102.dp))
        Slider(value=value,onValueChange=onChange,valueRange=range,modifier=Modifier.weight(1f).height(32.dp))
        Text("%.2f".format(java.util.Locale.US,value),fontSize=10.sp,modifier=Modifier.width(48.dp))
    }
}
