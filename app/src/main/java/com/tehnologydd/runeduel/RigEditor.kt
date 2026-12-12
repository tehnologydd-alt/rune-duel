package com.tehnologydd.runeduel

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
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
private enum class PreviewMotion(val label:String){ IDLE("Стойка"), ATTACK("Атака"), GUARD("Защита"), HIT("Урон") }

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
    var showBones by remember{mutableStateOf(true)}
    val grip=if(selectedHand=="cast_hand_gold"||selectedHand=="cast_hand_royal")"grip_hand_gold" else "grip_hand_basic"
    val prefix=actor.name.lowercase()+"/"
    val parts=when(actor){
        EditorActor.MAGE->listOf(grip,selectedHand,selectedStaff+"_tip",selectedStaff+"_tail")
        EditorActor.GUARDIAN->listOf("head_idle","torso_front","arm_01","arm_03","leg_front_left","leg_front_right","hammer","shield","arm_01_fingers")
        EditorActor.WITCH->listOf("head_idle","hood_01","torso_02","robe_01","cloak_01","arm_01","arm_02","staff_ice","arm_01_fingers")
    }
    val keys=parts.flatMap{id->listOf(id)+JointCatalog.segments(actor.name.lowercase(),id)}.distinct().map{prefix+it}
    LaunchedEffect(keys){if(selected !in keys)selected=keys.first()}
    val a=draft[selected]?:RigAdjustment()
    fun set(value:RigAdjustment){draft=draft+(selected to value.bounded())}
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
                    while(true){val count=reader.read(buffer);if(count<0)break;require(out.length+count<=128_000){"Файл слишком большой"};out.append(buffer,0,count)}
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
    val virtualW=360f;val virtualH=600f
    val kind=if(actor==EditorActor.WITCH)EnemyKind.WITCH else EnemyKind.GUARDIAN
    val rigHeight=ArenaPerspective.enemyHeight(virtualW,virtualH,kind)
    val currentActor by rememberUpdatedState(actor)
    val currentSelected by rememberUpdatedState(selected)
    val currentPoseMode by rememberUpdatedState(poseMode)
    val updateDrag by rememberUpdatedState<(Offset)->Unit>({delta->
        val key=currentSelected
        val h=handles[key]
        if(h!=null){
            val factor=if(currentActor==EditorActor.MAGE)virtualW/300f else ArenaPerspective.enemyHeight(virtualW,virtualH,if(currentActor==EditorActor.WITCH)EnemyKind.WITCH else EnemyKind.GUARDIAN)/300f
            if(currentPoseMode){
                draft=RigPoseEditing.drag(draft,key,handles,delta,factor)
            }else{
                val d=rotatePoint(delta,Offset.Zero,-h.axes)/factor
                val old=draft[key]?:RigAdjustment()
                draft=draft+(key to old.copy(dx=old.dx+d.x,dy=old.dy+d.y).bounded())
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
    Scaffold(containerColor=Night,contentWindowInsets=WindowInsets.safeDrawing,topBar={
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal)).background(Night).padding(horizontal=8.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Конструктор",color=Gold,fontSize=17.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                    TextButton(onClick={fullPreview=!fullPreview}){Text(if(fullPreview)"Настройки" else "Увеличить",fontSize=11.sp)}
                    TextButton(onClick=onClose){Text("Закрыть",fontSize=11.sp)}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Button(onClick={if(onApply(draft))message="Вся карта сохранена и применена" else message="Не удалось сохранить"},modifier=Modifier.weight(1f),contentPadding=PaddingValues(6.dp)){Text("Сохранить всю карту",fontSize=12.sp)}
                    OutlinedButton(onClick={export.launch("rune-duel-rig.json")},modifier=Modifier.weight(1f),contentPadding=PaddingValues(6.dp)){Text("Экспорт JSON",fontSize=12.sp)}
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(message,fontSize=10.sp,color=Gold,maxLines=2,modifier=Modifier.weight(1f))
                    TextButton(onClick={importer.launch(arrayOf("application/json","text/plain","application/octet-stream"))},contentPadding=PaddingValues(3.dp)){Text("Импорт JSON",fontSize=11.sp)}
                }
                HorizontalDivider(color=Gold.copy(alpha=.4f))
        }
    }){insets->
        Column(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).verticalScroll(rememberScrollState()).padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    EditorActor.entries.forEach{item->FilterChip(selected=actor==item,onClick={actor=item;playing=false;motion=PreviewMotion.IDLE},label={Text(item.label,fontSize=12.sp)},modifier=Modifier.weight(1f))}
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=poseMode,onClick={poseMode=true},label={Text("Поза · IK",fontSize=11.sp)})
                    FilterChip(selected=!poseMode,onClick={poseMode=false},label={Text("Крепления",fontSize=11.sp)})
                    FilterChip(selected=showBones,onClick={showBones=!showBones},label={Text("Кости",fontSize=11.sp)})
                }
                if(fullPreview)EditorChoice("Деталь",selected,keys){selected=it}
                if(!ready)Text("Сначала установи игровой пакет спрайтов V2 в настройках.",color=Color(0xFFFFA778),fontSize=12.sp)
                Canvas(Modifier.fillMaxWidth().height(if(fullPreview)480.dp else 280.dp).clipToBounds().background(Color(0xFF151322),RoundedCornerShape(8.dp))
                    .border(1.dp,Gold.copy(alpha=.65f),RoundedCornerShape(8.dp))
                    .pointerInput(Unit){
                        detectDragGestures{change,amount->
                            change.consume()
                            val fit=min(size.width/virtualW,size.height/virtualH)
                            if(fit>0)updateDrag(amount/fit)
                        }
                    }){
                    val fit=min(size.width/virtualW,size.height/virtualH)
                    val origin=Offset((size.width-virtualW*fit)/2,(size.height-virtualH*fit)/2)
                    handles.clear()
                    withTransform({translate(origin.x,origin.y);scale(fit,fit,Offset.Zero)}){
                        drawRect(Night,size=androidx.compose.ui.geometry.Size(virtualW,virtualH))
                        backdrop?.let{
                            drawImage(it,dstSize=androidx.compose.ui.unit.IntSize(virtualW.toInt(),virtualH.toInt()),alpha=.62f)
                        }
                        for(i in 1..5)drawLine(Color.White.copy(alpha=.10f),Offset(virtualW*i/6,0f),Offset(virtualW*i/6,virtualH),1f)
                        for(i in 1..9)drawLine(Color.White.copy(alpha=.10f),Offset(0f,virtualH*i/10),Offset(virtualW,virtualH*i/10),1f)
                        val cal=RigCalibration(draft){handles[it.key]=it}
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
                        if(showBones)handles.values.forEach{h->
                            val parent=RigPoseEditing.parent(h.key,handles.keys)?.let{handles[it]}
                            if(parent!=null)drawLine(Color(0xFF63DFD4).copy(alpha=.62f),parent.center,h.center,1.6f)
                        }
                        handles.values.forEach{h->
                            val color=if(h.key==selected)Gold else Color.White.copy(alpha=.35f)
                            drawCircle(color,if(h.key==selected)7f else 3f,h.center,style=Stroke(1.5f))
                            if(h.key==selected){drawLine(color,h.center-Offset(11f,0f),h.center+Offset(11f,0f),1f);drawLine(color,h.center-Offset(0f,11f),h.center+Offset(0f,11f),1f)}
                        }
                        anchor?.let{
                            drawCircle(Color(0xFFFF8C51),5f,it.cast,style=Stroke(2f))
                            drawCircle(Color(0xFF65D9FF),5f,it.ward,style=Stroke(2f))
                        }
                    }
                }
                Text(if(poseMode)"Поза: потяни кисть или стопу — локоть или колено согнутся, длина костей сохранится." else "Крепления: настрой положение и размер спрайта. Дочерние детали следуют за родителем.",fontSize=11.sp,color=Gold)
                Text("Золото — выбранный шарнир · бирюзовый — связь костей",fontSize=10.sp,color=Gold)
                Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
                    PreviewMotion.entries.forEach{item->
                        FilterChip(selected=motion==item,onClick={motion=item;playing=false;phase=.5f},label={Text(item.label,fontSize=10.sp)},modifier=Modifier.weight(1f))
                    }
                }
                if(motion!=PreviewMotion.IDLE)Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={playing=!playing}){Text(if(playing)"Пауза" else "Пуск",fontSize=11.sp)}
                    Slider(value=phase,onValueChange={playing=false;phase=it},modifier=Modifier.weight(1f))
                    Text("${(phase*100).roundToInt()}%",fontSize=11.sp)
                }
                if(!fullPreview)Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    if(actor==EditorActor.MAGE){
                        EditorChoice("Посох",selectedStaff,RigCatalog.mage.filter{it.startsWith("staff_")}){selectedStaff=it;selected="mage/"+it+"_tip"}
                        EditorChoice("Левая кисть",selectedHand,RigCatalog.mage.filter{it.startsWith("cast_hand_")}){selectedHand=it;selected="mage/"+it}
                    }
                    EditorChoice("Деталь",selected,keys){selected=it}
                    Text("План отрисовки",fontSize=12.sp,color=Gold)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        listOf(-1 to "Задний",0 to "Обычный",1 to "Передний").forEach{(z,label)->
                            FilterChip(selected=(if(a.layer==0&&a.front)1 else a.layer)==z,onClick={set(a.copy(layer=z,front=z==1))},label={Text(label,fontSize=11.sp)},modifier=Modifier.weight(1f))
                        }
                    }
                    if(!poseMode){
                    Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
                        Text("Точная настройка",fontSize=11.sp,color=Gold,modifier=Modifier.weight(1f))
                        listOf("←" to Offset(-1f,0f),"↑" to Offset(0f,-1f),"↓" to Offset(0f,1f),"→" to Offset(1f,0f)).forEach{(label,d)->
                            OutlinedButton(onClick={set(a.copy(dx=a.dx+d.x,dy=a.dy+d.y))},modifier=Modifier.width(42.dp),contentPadding=PaddingValues(1.dp)){Text(label)}
                        }
                    }
                    EditSlider("X",a.dx,-150f..150f){set(a.copy(dx=it))}
                    EditSlider("Y",a.dy,-150f..150f){set(a.copy(dy=it))}
                    EditSlider("Размер",a.scale,.35f..2.5f){set(a.copy(scale=it))}
                    }
                    EditSlider("Угол",a.angle,-180f..180f){set(a.copy(angle=it))}
                    if(!poseMode){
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
                        TextButton(onClick={draft=draft-selected}){Text("Сброс детали",fontSize=11.sp)}
                        TextButton(onClick={confirmReset=true}){Text("Сброс всего",fontSize=11.sp)}
                    }
                }
                HorizontalDivider(color=Gold.copy(alpha=.4f))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Button(onClick={if(onApply(draft))message="Вся карта сохранена и применена" else message="Не удалось сохранить"},modifier=Modifier.weight(1f)){Text("Сохранить всю карту",fontSize=12.sp)}
                    OutlinedButton(onClick={export.launch("rune-duel-rig.json")},modifier=Modifier.weight(1f)){Text("Экспорт JSON",fontSize=12.sp)}
                }
                Spacer(Modifier.height(8.dp))
        }
    }
    if(confirmReset)AlertDialog(onDismissRequest={confirmReset=false},title={Text("Сбросить все настройки?")},text={Text("Все правки в редакторе будут удалены. Сохранённая карта изменится только после применения.")},confirmButton={TextButton(onClick={draft=emptyMap();confirmReset=false}){Text("Сбросить")}},dismissButton={TextButton(onClick={confirmReset=false}){Text("Отмена")}})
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
        Text(label,fontSize=12.sp,modifier=Modifier.weight(1f))
        Box{
            OutlinedButton(onClick={open=true},contentPadding=PaddingValues(5.dp)){Text(partLabel(selected)+" ▾",fontSize=12.sp)}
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
