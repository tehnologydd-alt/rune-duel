package com.tehnologydd.runeduel

import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tehnologydd.runeduel.domain.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RuneDuelApp() }
    }
}

internal val LocalArtRevision=compositionLocalOf{0}
internal data class MageAppearance(val staff:String="staff_ice",val hand:String="cast_hand_basic")
internal val LocalMageAppearance=compositionLocalOf{MageAppearance()}
private val staffOptions=listOf("staff_ice" to "Ледяной", "staff_fire" to "Огненный", "staff_amethyst" to "Аметистовый", "staff_nature" to "Природный", "staff_skull" to "Некромантский")
private val handOptions=listOf("cast_hand_basic" to "Базовый", "cast_hand_gold" to "Золотой", "cast_hand_royal" to "Королевский")
internal val Night = Color(0xFF100B1D)
internal val Gold = Color(0xFFE3C58D)
private val Muted = Color(0xFFC0B1CB)
private val Panel = Color(0xFF1A102C)
private val Border = Color(0xFF7440A6)
private val Green = Color(0xFF78CE9E)
private val Red = Color(0xFFFF488B)
private val Blue = Color(0xFF59D9FF)
private val scheme = darkColorScheme(primary = Color(0xFFCA96FF), onPrimary = Night, background = Night,
    surface = Panel, onSurface = Color(0xFFF1E8D8), onBackground = Color(0xFFF1E8D8),
    secondaryContainer = Color(0xFF3C302B), onSecondaryContainer = Gold)
enum class Destination(val title: String, val rune: String) {
    DUEL("Дуэль", "ᚠ"), GRIMOIRE("Гримуар", "ᛉ"), MAGE("Маг", "ᚢ"), WORLD("Мир", "ᛟ")
}

private val runes = RuneCatalog.all
private fun RuneSpell.tint()=when(kind) {
    MagicKind.ATTACK->Red;MagicKind.DEFENSE->Blue;MagicKind.HEAL->Green
    MagicKind.CONTROL->Color(0xFFB795E8);MagicKind.BOOST->Gold
}
private fun drawingOf(strokes:List<List<Offset>>):RuneDrawing=strokes.map { line->line.map { RunePoint(it.x.toDouble(),it.y.toDouble()) } }
private fun matchText(match:RuneMatch?)=when {
    match==null->"Начерти руну и нажми «Проверить»"
    !match.accepted->"Руна не принята · точность "+match.accuracy+"%"
    else->match.rune.name+" · "+match.accuracy+"% · сила "+(RuneRecognizer.multiplier(match.accuracy)*100).roundToInt()+"%"
}
@Composable
private fun RunePicker(index:Int,onSelect:(Int)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={expanded=true},contentPadding=PaddingValues(horizontal=8.dp,vertical=4.dp)) { Text("Выбрать руну ▾",fontSize=11.sp) }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
            runes.forEachIndexed { i,r->DropdownMenuItem(text={Text(r.glyph+"  "+r.name+" · "+r.mana+" MP")},onClick={onSelect(i);expanded=false}) }
        }
    }
}

@Composable
fun RuneDuelApp() {
    var selected by rememberSaveable { mutableStateOf(Destination.DUEL.name) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    var rigEditor by rememberSaveable{mutableStateOf(false)}
    var rigProfile by remember(context){mutableStateOf(RigProfiles.load(context))}
    val artScope=rememberCoroutineScope()
    fun recoveryMap():RigProfile {
        val raw=context.getSharedPreferences("rig_editor_draft",0).getString("draft",null)
        return runCatching{raw?.let(RigProfiles::decode)?:rigProfile}.getOrDefault(rigProfile)
    }
    var recoveryMessage by remember{mutableStateOf("")}
    val recoveryExport=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null){
            val map=recoveryMap()
            artScope.launch{
                recoveryMessage=runCatching{withContext(Dispatchers.IO){
                    val output=context.contentResolver.openOutputStream(uri)?:error("Не удалось открыть файл")
                    output.bufferedWriter().use{it.write(RigProfiles.encode(map))}
                };"Вся карта экспортирована"}.getOrElse{it.message?:"Ошибка экспорта"}
            }
        }
    }
    var artRevision by remember{mutableIntStateOf(0)}
    var artMessage by remember{mutableStateOf(if(ArtPack.installed(context))"Графический набор установлен" else "Графический набор не установлен")}
    var importing by remember{mutableStateOf(false)}
    val artPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null&&!importing){importing=true;artScope.launch{
            try{val count=withContext(Dispatchers.IO){ArtPack.install(context.applicationContext,uri)};artRevision++;artMessage="Установлено изображений: $count"}
            catch(e:Exception){artMessage=e.message?:"Ошибка импорта"}finally{importing=false}
        }}
    }
    val prefs = remember(context) { context.getSharedPreferences("rune_settings", 0) }
    var progress by remember(context){mutableStateOf(ProgressStore.load(context))}
    val appearance=MageAppearance(progress.staff,progress.gloves)
    var progressMessage by remember{mutableStateOf("")}
    fun persist(next:MageProgress):Boolean {
        if(!ProgressStore.save(context,next)){progressMessage="Не удалось сохранить развитие";return false}
        progress=next;return true
    }
    var guardian3D by remember{mutableStateOf(prefs.getBoolean("guardian_3d",false))}
    var music by remember { mutableStateOf(prefs.getBoolean("music", true)) }
    var effects by remember { mutableStateOf(prefs.getBoolean("effects", true)) }
    val destination = Destination.valueOf(selected)
    var combo by remember { mutableStateOf(RuneCombo()) }
    var battle by remember { mutableStateOf(progress.newDuel(EnemyKind.DRAGON)) }
    var battleAppearance by remember{mutableStateOf(appearance)}
    fun startDuel(kind:EnemyKind){battleAppearance=appearance;battle=progress.newDuel(kind);combo=RuneCombo()}
    fun finishTurn(next:BattleState?):Boolean{
        if(next==null||battle.outcome!=BattleOutcome.ACTIVE)return false
        if(next.outcome!=BattleOutcome.ACTIVE){
            val updated=progress.settle(next.enemyKind,next.outcome)
            if(!persist(updated))return false
        }
        battle=next;combo=RuneCombo();return true
    }
    BackHandler(destination != Destination.DUEL) { selected = Destination.DUEL.name }
    MaterialTheme(colorScheme = scheme) {
      CompositionLocalProvider(LocalArtRevision provides artRevision,LocalMageAppearance provides appearance,LocalRigProfile provides rigProfile,LocalGuardian3D provides guardian3D){
        if(rigEditor)RigEditor(rigProfile,appearance,onApply={map->
            if(RigProfiles.save(context,map)){rigProfile=map;true}else false
        },onClose={rigEditor=false})
        else Scaffold(
            containerColor = Night,
            bottomBar = {
                if(destination!=Destination.DUEL) NavigationBar(containerColor = Panel) {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { selected = item.name },
                            icon = { Text(item.rune, fontSize = 23.sp) },
                            label = { Text(item.title, fontSize = 11.sp) }
                        )
                    }
                }
            }
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 5.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        TextButton(onClick={menu=true},modifier=Modifier.height(40.dp),contentPadding=PaddingValues(4.dp)){Text("☰",color=Gold,fontSize=22.sp)}
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                            Destination.entries.forEach{item->DropdownMenuItem(text={Text(item.rune+"  "+item.title)},onClick={selected=item.name;menu=false})}
                            HorizontalDivider()
                            DropdownMenuItem(text={Text("⚒ Конструктор персонажей")},onClick={menu=false;rigEditor=true})
                        }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("МАГИЧЕСКАЯ ДУЭЛЬ РУН", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if(destination!=Destination.DUEL) Text("Сказание о Короне Рун", color = Muted, fontSize = 11.sp)
                    }
                    TextButton(onClick = { settings = true }, modifier=Modifier.height(40.dp),contentPadding = PaddingValues(4.dp)) { Text("⚙", fontSize = 23.sp) }
                }
                when (destination) {
                    Destination.DUEL -> CompositionLocalProvider(LocalMageAppearance provides battleAppearance){
                        DuelScreen(guide, { guide = !guide }, combo, {combo=it}, battle,
                            onCast={finishTurn(CombatEngine.cast(battle,combo))},
                            onPass={finishTurn(CombatEngine.pass(battle))},
                            onRestart={startDuel(battle.enemyKind)},
                            onEnemy={startDuel(it)},
                            modifier=Modifier.weight(1f),progress=progress)
                    }
                    Destination.GRIMOIRE -> GrimoireScreen(Modifier.weight(1f),progress)
                    Destination.MAGE -> ProgressScreen(progress,progressMessage,onBuy={id->
                        progress.buy(id)?.let{if(persist(it))progressMessage="Предмет куплен"}
                    },onEquip={id->progress.equip(id)?.let{if(persist(it))progressMessage="Экипировано · со следующей дуэли"}},modifier=Modifier.weight(1f))
                    Destination.WORLD -> WorldScreen(Modifier.weight(1f)) { selected = Destination.DUEL.name }
                }
            }
        }
        if (settings&&!rigEditor) AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Настройки") },
            text = {
                Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingRow("Музыка боя", music) { music = it; prefs.edit().putBoolean("music",it).apply() }
                    SettingRow("Звуковые эффекты", effects) { effects = it; prefs.edit().putBoolean("effects",it).apply() }
                    SettingRow("Подсказка руны", guide) { guide = it }
                    HorizontalDivider()
                    Text("Графика арены",color=Gold,fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Text("3D-противники · эксперимент",fontSize=13.sp,color=Gold)
                            Text("Страж и ведьма — объёмные модели. Дракон пока 2D. Руки мага без изменений.",fontSize=11.sp,color=Muted)
                        }
                        Switch(checked=guardian3D,onCheckedChange={guardian3D=it;prefs.edit().putBoolean("guardian_3d",it).apply()})
                    }
                    Text(artMessage,fontSize=12.sp,color=Muted)
                    Button(onClick={artPicker.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))},enabled=!importing,modifier=Modifier.fillMaxWidth()){Text(if(importing)"Импорт…" else "Установить набор графики ZIP")}
                    Text("Набор хранится на телефоне. Интернет не нужен.",fontSize=11.sp,color=Muted)
                    HorizontalDivider()
                    Button(onClick={settings=false;rigEditor=true},modifier=Modifier.fillMaxWidth()){Text("Конструктор персонажей")}
                    OutlinedButton(onClick={val map=recoveryMap();if(RigProfiles.save(context,map)){rigProfile=map;recoveryMessage="Вся карта сохранена и применена"}else recoveryMessage="Ошибка сохранения"},modifier=Modifier.fillMaxWidth()){Text("Применить черновик конструктора")}
                    OutlinedButton(onClick={recoveryExport.launch("rune-duel-rig.json")},modifier=Modifier.fillMaxWidth()){Text("Экспорт всей карты JSON")}
                    if(recoveryMessage.isNotBlank())Text(recoveryMessage,color=Gold,fontSize=11.sp)
                    Text("Экипировка приобретается и меняется на странице «Маг». Конструктор по-прежнему позволяет калибровать все спрайты.",fontSize=11.sp,color=Muted)
                    Text("Звук будет подключён на этапе полировки. Настройки звука сохраняются.", color = Muted, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { settings = false }) { Text("Готово") } }
        )
      }
    }
}

@Composable
private fun AppearanceChoice(label:String,selected:String,items:List<Pair<String,String>>,onChoose:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,modifier=Modifier.weight(1f),fontSize=12.sp)
        Box{
            OutlinedButton(onClick={expanded=true}){Text(items.firstOrNull{it.first==selected}?.second?:selected,fontSize=12.sp)}
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                items.forEach{(id,name)->DropdownMenuItem(text={Text(name)},onClick={expanded=false;onChoose(id)})}
            }
        }
    }
}
@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Frame(modifier: Modifier = Modifier, content: @Composable ColumnScope.()->Unit) {
    Column(modifier.clipPanel(), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}
private fun Modifier.clipPanel() = background(Panel, RoundedCornerShape(14.dp))
    .border(1.dp, Border, RoundedCornerShape(14.dp)).padding(10.dp)

@Composable
private fun SectionTitle(title: String, subtitle: String = "") {
    Text(title, color = Gold, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    if (subtitle.isNotEmpty()) Text(subtitle, color = Muted, fontSize = 12.sp)
}

@Composable
private fun Meter(label: String, value: Float, color: Color) {
    LinearProgressIndicator(progress = { value.coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth().height(5.dp), color = color, trackColor = Color(0xFF393141))
    Text(label, color = color, fontSize = 11.sp)
}

@Composable
private fun Fighter(name: String, dragon: Boolean, modifier: Modifier, fighter:Combatant=if(dragon) BattleState().enemy else BattleState().mage) {
    Frame(modifier) {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val w = size.width; val h = size.height
            val tint = if (dragon) Red else Blue
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha=.32f), Night), center = Offset(w/2,h/2), radius = w*.65f))
            drawCircle(tint.copy(alpha=.28f), h*.38f, Offset(w/2,h/2), style = Stroke(1.dp.toPx()))
            val path = Path().apply {
                if (dragon) {
                    moveTo(w*.18f,h*.88f); lineTo(w*.31f,h*.37f); lineTo(w*.22f,h*.12f)
                    lineTo(w*.43f,h*.28f); lineTo(w*.65f,h*.12f); lineTo(w*.61f,h*.44f)
                    lineTo(w*.83f,h*.61f); lineTo(w*.62f,h*.72f); lineTo(w*.55f,h*.91f); close()
                } else {
                    moveTo(w*.18f,h*.92f); lineTo(w*.36f,h*.56f); lineTo(w*.35f,h*.38f)
                    lineTo(w*.5f,h*.08f); lineTo(w*.65f,h*.38f); lineTo(w*.64f,h*.56f)
                    lineTo(w*.82f,h*.92f); close()
                }
            }
            drawPath(path, Night); drawPath(path,tint.copy(alpha=.8f),style=Stroke(1.5.dp.toPx()))
            drawCircle(tint, 2.dp.toPx(), Offset(w*(if(dragon) .58f else .45f),h*.48f))
            if(!dragon) drawCircle(tint,2.dp.toPx(),Offset(w*.55f,h*.48f))
        }
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("Ур. 3 · Щит ${fighter.shield}"+(if(fighter.boost>0)" · Сила +${fighter.boost}" else ""), color = Muted, fontSize = 10.sp)
        Meter("${fighter.hp} / ${fighter.maxHp} HP",fighter.hp.toFloat()/fighter.maxHp,if(dragon) Red else Green)
        Meter("${fighter.mana} / ${fighter.maxMana} MP · +${fighter.regen}",fighter.mana.toFloat()/fighter.maxMana.coerceAtLeast(1),Blue)
    }
}

internal enum class RuneCategory(val title:String,val symbol:String,val tint:Color) {
    ATTACK("Атака","✦",Color(0xFFFF488B)),
    DEFENSE("Защита","⛨",Color(0xFF59D9FF)),
    SUPPORT("Поддержка","✚",Color(0xFF83E99E)),
    SPECIAL("Особые","✧",Color(0xFFC29AFF));
    fun accepts(r:RuneSpell)=when(this){
        ATTACK->r.kind==MagicKind.ATTACK
        DEFENSE->r.kind==MagicKind.DEFENSE
        SUPPORT->r.kind==MagicKind.HEAL||r.kind==MagicKind.BOOST
        SPECIAL->r.kind==MagicKind.CONTROL
    }
}

@Composable
private fun DuelScreen(guide:Boolean,toggleGuide:()->Unit,combo:RuneCombo,onCombo:(RuneCombo)->Unit,
                       battle:BattleState,onCast:()->Boolean,onPass:()->Boolean,onRestart:()->Unit,onEnemy:(EnemyKind)->Unit,modifier:Modifier,progress:MageProgress) {
    val strokes=remember{mutableStateListOf<List<Offset>>()}
    var current by remember{mutableStateOf<List<Offset>>(emptyList())}
    var categoryName by rememberSaveable{mutableStateOf(RuneCategory.ATTACK.name)}
    var index by rememberSaveable{mutableStateOf(0)}
    var free by rememberSaveable{mutableStateOf(false)}
    var feedback by remember{mutableStateOf("")}
    var sheetOpen by rememberSaveable{mutableStateOf(false)}
    var focus by rememberSaveable{mutableStateOf(false)}
    var playing by remember{mutableStateOf(false)}
    var pendingCast by remember{mutableStateOf(false)}
    var chooseEnemy by remember{mutableStateOf(false)}
    var pendingEnemy by remember{mutableStateOf<EnemyKind?>(null)}
    var confirmPass by remember{mutableStateOf(false)}
    var showLog by remember{mutableStateOf(false)}
    var showForecast by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val active=battle.outcome==BattleOutcome.ACTIVE
    val busy=playing||pendingCast
    val enabled=active&&!busy
    val category=RuneCategory.valueOf(categoryName)
    val rune=runes[index]
    val visibleRunes=runes.withIndex().filter{category.accepts(it.value)}
    fun unlocked(r:RuneSpell)=battle.allowedRunes?.contains(r.glyph)!=false
    fun reset(){strokes.clear();current=emptyList();feedback=""}
    fun selectRune(i:Int){if(index!=i||free){index=i;free=false;reset()}}
    fun selectCategory(c:RuneCategory){
        if(c!=category){categoryName=c.name;index=runes.indexOfFirst{c.accepts(it)&&unlocked(it)}.coerceAtLeast(0);free=false;reset()}
    }
    fun charge(){
        val match=RuneRecognizer.recognize(drawingOf(strokes),if(free)null else rune.glyph)
        if(match==null||!match.accepted){feedback=if(match==null)"Повтори начертание" else "Точность ${match.accuracy}% · повтори";return}
        if(!unlocked(match.rune)){feedback="Руна откроется на уровне ${Progression.requiredLevel(match.rune.glyph)}";return}
        val next=combo.add(match,battle.mage.mana)
        if(next==null){feedback="Недостаточно маны или мест";return}
        onCombo(next);reset();feedback="${match.rune.name} · точность ${match.accuracy}%"
        focus=false
    }
    fun cast(pass:Boolean){
        if(!enabled||(!pass&&(combo.runes.isEmpty()||combo.mana>battle.mage.mana)))return
        val wasOpen=sheetOpen
        pendingCast=true;sheetOpen=false;focus=false
        scope.launch{
            if(wasOpen)delay(310)
            reset()
            playing=true
            val accepted=if(pass)onPass() else onCast()
            if(!accepted){playing=false;feedback="Не удалось выполнить ход";sheetOpen=wasOpen}
            pendingCast=false
        }
    }
    BackHandler(sheetOpen&&!busy){if(focus)focus=false else sheetOpen=false}
    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom=3.dp)){
        val wide=maxWidth>maxHeight
        val panelHeight=if(wide)maxHeight*.94f else maxHeight*(if(focus).96f else .84f)
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Box(Modifier.weight(1f).fillMaxWidth()){
                BattleScene(battle,onPlaying={playing=it},modifier=Modifier.fillMaxSize())
                if(!sheetOpen||(!focus&&!wide)) Row(Modifier.align(Alignment.TopCenter).padding(4.dp).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    ArenaHud(battle.mage,false,Modifier.weight(1f));ArenaHud(battle.enemy,true,Modifier.weight(1f))
                }
                if(!busy&&!sheetOpen) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Night.copy(alpha=.76f)).padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically){
                    val move=battle.forecast(1).firstOrNull()
                    TextButton(onClick={showForecast=true},enabled=active,modifier=Modifier.weight(1f),contentPadding=PaddingValues(3.dp)){
                        Text(if(active)"Ход ${battle.turn} · ${move?.name.orEmpty()}" else "Дуэль окончена",color=Gold,fontSize=11.sp,maxLines=1)
                    }
                    Box{
                        TextButton(onClick={chooseEnemy=true},contentPadding=PaddingValues(3.dp)){Text("Враг ▾",fontSize=11.sp)}
                        DropdownMenu(expanded=chooseEnemy,onDismissRequest={chooseEnemy=false}){EnemyKind.entries.forEach{kind->DropdownMenuItem(text={Text(kind.title)},onClick={chooseEnemy=false;pendingEnemy=kind})}}
                    }
                    TextButton(onClick={showLog=true},contentPadding=PaddingValues(3.dp)){Text("Журнал",fontSize=11.sp)}
                }
                if(busy) Text("СОТВОРЕНИЕ МАГИИ",color=Gold,fontSize=12.sp,modifier=Modifier.align(Alignment.BottomCenter).background(Night.copy(alpha=.8f),RoundedCornerShape(8.dp)).padding(8.dp))
                if(!active&&!busy) Column(Modifier.align(Alignment.Center).background(Night.copy(alpha=.94f),RoundedCornerShape(14.dp)).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(battle.outcome==BattleOutcome.VICTORY)"ПОБЕДА" else "ПОРАЖЕНИЕ",color=if(battle.outcome==BattleOutcome.VICTORY)Gold else Red,fontSize=25.sp,fontWeight=FontWeight.Bold)
                    val reward=Progression.reward(battle.enemyKind,battle.outcome)
                    if(battle.outcome==BattleOutcome.VICTORY)Text("+${reward.xp} опыта · +${reward.gold} золота",color=Gold,fontSize=14.sp)
                    Text("Уровень ${progress.level} · ${progress.unlocked.size}/24 рун",color=Blue,fontSize=11.sp)
                    Button(onClick={reset();onRestart()}){Text("Новая дуэль")}
                }
            }
            AnimatedVisibility(visible=active&&!busy&&!sheetOpen,enter=fadeIn(tween(150)),exit=fadeOut(tween(100))){
                Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(12.dp)).border(1.dp,Gold.copy(alpha=.65f),RoundedCornerShape(12.dp)).padding(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("✦ КОМБО ${combo.runes.size}/9",color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        Text("${combo.mana}/${battle.mage.mana} MP",color=Blue,fontSize=12.sp)
                    }
                    ComboSlots(combo,Modifier.fillMaxWidth(),28)
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        OutlinedButton(onClick={sheetOpen=true;focus=false},modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("ᚠ  Магия ↑",fontSize=13.sp)}
                        GoldAction("Сыграть комбо",combo.runes.isNotEmpty()&&combo.mana<=battle.mage.mana,{cast(false)},Modifier.weight(1.35f))
                        OutlinedButton(onClick={confirmPass=true},contentPadding=PaddingValues(6.dp)){Text("Пропуск",fontSize=11.sp)}
                    }
                }
            }
            AnimatedVisibility(visible=active&&!busy&&sheetOpen,
                enter=expandVertically(tween(280),expandFrom=Alignment.Bottom)+slideInVertically(tween(280),initialOffsetY={it/2})+fadeIn(tween(220)),
                exit=shrinkVertically(tween(280),shrinkTowards=Alignment.Bottom)+slideOutVertically(tween(280),targetOffsetY={it/2})+fadeOut(tween(180))){
                val shape=RoundedCornerShape(topStart=22.dp,topEnd=22.dp,bottomStart=12.dp,bottomEnd=12.dp)
                Column(Modifier.fillMaxWidth().height(panelHeight).background(Brush.verticalGradient(listOf(Color(0xFF28183D),Night,Panel)),shape)
                    .border(1.dp,Gold.copy(alpha=.8f),shape).padding(7.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("✦ МАГИЯ",color=Gold,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        Box(Modifier.width(48.dp).height(5.dp).background(Color(0xFFB89AE6),RoundedCornerShape(8.dp)).clickable{sheetOpen=false;focus=false})
                        Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd){
                            Text("Свернуть ↓",color=Muted,fontSize=11.sp,modifier=Modifier.clickable{sheetOpen=false;focus=false}.padding(6.dp))
                        }
                    }
                    val palette:@Composable ()->Unit={
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            RuneCategory.entries.forEach{c->
                                val chosen=c==category
                                val tabShape=RoundedCornerShape(8.dp)
                                Box(Modifier.weight(1f).height(34.dp)
                                    .background(Brush.verticalGradient(listOf(c.tint.copy(alpha=if(chosen).32f else .10f),Night)),tabShape)
                                    .border(if(chosen)2.dp else 1.dp,c.tint.copy(alpha=if(chosen)1f else .5f),tabShape)
                                    .clickable{selectCategory(c)},contentAlignment=Alignment.Center){
                                    Text(c.title,color=if(chosen)Color.White else c.tint,fontSize=11.sp,fontWeight=if(chosen)FontWeight.Bold else FontWeight.Normal,maxLines=1)
                                }
                            }
                        }
                        val columns=if(visibleRunes.size>6)6 else visibleRunes.size.coerceAtLeast(1)
                        visibleRunes.chunked(columns).forEach{row->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                row.forEach{item->
                                    val r=item.value
                                    RuneTile(r,!free&&index==item.index,combo.mana+r.mana<=battle.mage.mana,{if(unlocked(r))selectRune(item.index) else feedback="${r.name} · откроется на ур. ${Progression.requiredLevel(r.glyph)}"},Modifier.weight(1f),unlocked(r))
                                }
                                repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                            }
                        }
                    }
                    val drawing:@Composable (Modifier)->Unit={area->
                        Column(area,verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(9.dp)).border(1.dp,Gold.copy(alpha=.45f),RoundedCornerShape(9.dp)).padding(5.dp),verticalAlignment=Alignment.CenterVertically){
                                Text(if(free)"✦" else rune.glyph,color=if(free)Gold else rune.tint(),fontSize=26.sp)
                                Column(Modifier.weight(1f).padding(start=5.dp)){
                                    Text(if(free)"Свободная магия" else rune.name+" · "+rune.description,color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
                                    Text(if(free)"Распознавание всех рун" else "${rune.power} силы · ${rune.mana} MP"+(if(rune.kind==MagicKind.ATTACK)" · крит 8%" else ""),color=Muted,fontSize=10.sp,maxLines=1)
                                }
                                Text(if(free)"Выбор" else "По памяти",color=Blue,fontSize=11.sp,modifier=Modifier.clickable{free=!free;reset()}.padding(6.dp))
                            }
                            RuneCanvas(strokes,current,if(guide&&!free)rune else null,{current=it;feedback=""},{if(it.size>1)strokes.add(it);current=emptyList()},Modifier.weight(1f).fillMaxWidth(),ink=if(free)Blue else rune.tint(),arcane=true)
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Text(feedback.ifBlank{"Начерти руну"},color=if(feedback.contains("точность"))Green else Muted,fontSize=11.sp,modifier=Modifier.weight(1f),maxLines=1)
                                Text(if(guide)"Скрыть образец" else "Образец",color=if(free)Muted else Blue,fontSize=10.sp,modifier=Modifier.clickable(enabled=!free){toggleGuide()}.padding(5.dp))
                                Text(if(focus)"Руны" else "⛶ Круг",color=Gold,fontSize=11.sp,modifier=Modifier.clickable{focus=!focus}.padding(5.dp))
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                OutlinedButton(onClick={if(strokes.isNotEmpty())strokes.removeAt(strokes.lastIndex);feedback=""},enabled=strokes.isNotEmpty(),modifier=Modifier.weight(.6f).height(40.dp),contentPadding=PaddingValues(3.dp)){Text("↶",fontSize=18.sp)}
                                OutlinedButton(onClick={reset()},enabled=strokes.isNotEmpty(),modifier=Modifier.weight(1f).height(40.dp),contentPadding=PaddingValues(3.dp)){Text("Очистить",fontSize=11.sp)}
                                GoldAction("Добавить в комбо",strokes.isNotEmpty()&&current.isEmpty()&&combo.runes.size<9,{charge()},Modifier.weight(1.8f))
                            }
                        }
                    }
                    if(wide&&!focus){
                        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){palette()}
                            drawing(Modifier.weight(1.35f).fillMaxHeight())
                        }
                    }else{
                        if(!focus)palette()
                        drawing(Modifier.weight(1f).fillMaxWidth())
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(combo.recipe?:"✦ КОМБО — ДО 9 РУН",color=Gold,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f),maxLines=1)
                        Text("${combo.runes.size}/9 · ${combo.mana}/${battle.mage.mana} MP",color=Blue,fontSize=11.sp)
                    }
                    ComboSlots(combo,Modifier.fillMaxWidth(),32)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        OutlinedButton(onClick={onCombo(combo.removeLast())},enabled=combo.runes.isNotEmpty(),modifier=Modifier.height(40.dp),contentPadding=PaddingValues(9.dp)){Text("↶",fontSize=18.sp)}
                        GoldAction("⚡ Сыграть комбо",enabled&&combo.runes.isNotEmpty()&&combo.mana<=battle.mage.mana,{cast(false)},Modifier.weight(1f))
                        OutlinedButton(onClick={confirmPass=true},modifier=Modifier.height(40.dp),contentPadding=PaddingValues(6.dp)){Text("Пропуск",fontSize=11.sp)}
                    }
                }
            }
        }
    }
    pendingEnemy?.let{kind->AlertDialog(onDismissRequest={pendingEnemy=null},title={Text("Новая дуэль")},text={Text("Текущий бой будет сброшен.")},confirmButton={TextButton(onClick={pendingEnemy=null;sheetOpen=false;reset();onEnemy(kind)}){Text("Начать")}},dismissButton={TextButton(onClick={pendingEnemy=null}){Text("Отмена")}})}
    if(confirmPass)AlertDialog(onDismissRequest={confirmPass=false},title={Text("Пропустить ход?")},text={Text("Противник выполнит ход, комбо очистится.")},confirmButton={TextButton(onClick={confirmPass=false;cast(true)}){Text("Пропустить")}},dismissButton={TextButton(onClick={confirmPass=false}){Text("Отмена")}})
    if(showLog)AlertDialog(onDismissRequest={showLog=false},title={Text("Журнал боя")},text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())){battle.log.asReversed().forEach{Text(it,fontSize=12.sp)}}},confirmButton={TextButton(onClick={showLog=false}){Text("Закрыть")}})
    if(showForecast)AlertDialog(onDismissRequest={showForecast=false},title={Text("Прогноз")},text={Column{battle.forecast().forEachIndexed{i,move->Text("${i+1}. ${move.name} · ${move.damage} · ${move.mana} MP")}}},confirmButton={TextButton(onClick={showForecast=false}){Text("Закрыть")}})
}

@Composable
private fun RuneTile(r:RuneSpell,selected:Boolean,affordable:Boolean,onClick:()->Unit,modifier:Modifier,unlocked:Boolean=true){
    val tint=r.tint().copy(alpha=if(affordable&&unlocked)1f else .38f)
    val shape=RoundedCornerShape(9.dp)
    Column(modifier.height(61.dp).background(Brush.verticalGradient(listOf(tint.copy(alpha=if(selected).30f else .10f),Night)),shape)
        .border(if(selected)2.dp else 1.dp,tint,shape).clickable(onClick=onClick).padding(2.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Text(r.glyph,color=tint,fontSize=24.sp,lineHeight=26.sp,style=MaterialTheme.typography.bodyLarge.copy(shadow=if(selected)Shadow(tint,Offset.Zero,10f) else null))
        Text(r.name,color=if(affordable)Color.White else Muted,fontSize=9.sp,lineHeight=11.sp,maxLines=1)
        Text(if(unlocked)"${r.mana} MP" else "🔒 Ур.${Progression.requiredLevel(r.glyph)}",color=if(affordable&&unlocked)Blue else Muted,fontSize=10.sp,lineHeight=11.sp)
    }
}

@Composable
private fun ComboSlots(combo:RuneCombo,modifier:Modifier,height:Int){
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(3.dp)){
        repeat(9){i->
            val r=combo.runes.getOrNull(i);val tint=r?.spell?.tint()?:Border
            Box(Modifier.weight(1f).height(height.dp).background(Brush.verticalGradient(listOf(tint.copy(alpha=if(r==null).07f else .25f),Night)),RoundedCornerShape(6.dp))
                .border(1.dp,tint,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center){
                Text(r?.glyph?:(i+1).toString(),color=if(r==null)Muted else tint,fontSize=if(r==null)11.sp else 21.sp)
            }
        }
    }
}

@Composable
private fun GoldAction(label:String,enabled:Boolean,onClick:()->Unit,modifier:Modifier){
    val shape=RoundedCornerShape(20.dp)
    Box(modifier.height(40.dp)
        .background(Brush.verticalGradient(if(enabled)listOf(Color(0xFF8B571B),Color(0xFF382012),Color(0xFFB57926)) else listOf(Color(0xFF302639),Panel)),shape)
        .border(if(enabled)2.dp else 1.dp,Gold.copy(alpha=if(enabled)1f else .30f),shape)
        .clickable(enabled=enabled,onClick=onClick).padding(horizontal=5.dp),contentAlignment=Alignment.Center){
        Text(label,color=if(enabled)Color(0xFFFFF3D1) else Muted,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
    }
}

@Composable
private fun ArenaHud(f:Combatant,enemy:Boolean,modifier:Modifier){
    Column(modifier.background(Night.copy(alpha=.86f),RoundedCornerShape(8.dp)).border(1.dp,Gold.copy(alpha=.7f),RoundedCornerShape(8.dp)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(f.name,color=Gold,fontSize=11.sp,lineHeight=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
        Row(verticalAlignment=Alignment.CenterVertically){
            LinearProgressIndicator(progress={f.hp.toFloat()/f.maxHp},modifier=Modifier.weight(1f).height(5.dp),color=if(enemy)Red else Green,trackColor=Panel)
            Text(" ${f.hp}/${f.maxHp}",fontSize=9.sp,lineHeight=10.sp,color=Color.White)
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            LinearProgressIndicator(progress={f.mana.toFloat()/f.maxMana.coerceAtLeast(1)},modifier=Modifier.weight(1f).height(4.dp),color=Blue,trackColor=Panel)
            Text(" ${f.mana}/${f.maxMana} MP",fontSize=9.sp,lineHeight=10.sp,color=Blue)
        }
        Text("Щит ${f.shield} · +${f.regen}/ход",color=Muted,fontSize=9.sp,lineHeight=10.sp,maxLines=1)
    }
}

@Composable
private fun BattleVitals(fighter:Combatant,enemy:Boolean,modifier:Modifier) {
    Frame(modifier) {
        Text(fighter.name,fontSize=13.sp,fontWeight=FontWeight.Bold)
        Meter("${fighter.hp} / ${fighter.maxHp} HP",fighter.hp.toFloat()/fighter.maxHp,if(enemy)Red else Green)
        Meter("${fighter.mana} / ${fighter.maxMana} MP",fighter.mana.toFloat()/fighter.maxMana.coerceAtLeast(1),Blue)
        Text("Щит ${fighter.shield} · +${fighter.regen} MP"+(if(fighter.boost>0)" · Сила +${fighter.boost}" else ""),color=Muted,fontSize=10.sp)
    }
}

@Composable
private fun BattleLog(battle:BattleState) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Frame(Modifier.fillMaxWidth()) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Журнал боя",color=Gold,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Свернуть" else "Подробнее")}
        }
        battle.log.takeLast(if(expanded)80 else 5).asReversed().forEach {
            Text(it,color=if(it.contains("КРИТ")||it.contains("Победа"))Gold else Muted,fontSize=12.sp)
        }
    }
}

@Composable
private fun RuneCanvas(strokes: List<List<Offset>>, current: List<Offset>, guide: RuneSpell?,
                       update: (List<Offset>)->Unit, finish: (List<Offset>)->Unit, modifier: Modifier, ink:Color=Gold,arcane:Boolean=false) {
    val onUpdate by rememberUpdatedState(update)
    val onFinish by rememberUpdatedState(finish)
    Canvas(modifier.background(Night,RoundedCornerShape(14.dp)).then(if(arcane)Modifier else Modifier.border(1.dp,Border,RoundedCornerShape(14.dp)))
        .pointerInput(Unit) {
            var points = emptyList<Offset>()
            fun normalized(p:Offset):Offset {
                val side=min(size.width,size.height).toFloat().coerceAtLeast(1f)
                return Offset((p.x-size.width/2f)/side,(p.y-size.height/2f)/side)
            }
            detectDragGestures(
                onDragStart = { points=listOf(normalized(it));onUpdate(points) },
                onDragEnd = { onFinish(points);points=emptyList() },
                onDragCancel = { points=emptyList();onUpdate(points) }
            ) { change,_ ->
                change.consume()
                points=points+normalized(change.position)
                onUpdate(points)
            }
        }) {
        val center = Offset(size.width/2,size.height/2)
        val r = min(size.width,size.height)*(if(arcane).47f else .44f)
        drawRect(Brush.radialGradient(listOf(if(arcane)Color(0xFF24204F) else Color(0xFF49342D),Night),center,(r*1.4f).coerceAtLeast(1f)))
        val ring=if(arcane)Blue else Gold
        if(arcane){
            drawCircle(Color(0xFF9F38FA).copy(alpha=.12f),r*.99f,center,style=Stroke(16.dp.toPx()))
            drawCircle(ring.copy(alpha=.17f),r,center,style=Stroke(9.dp.toPx()))
            drawCircle(ring.copy(alpha=.35f),r*.98f,center,style=Stroke(4.dp.toPx()))
            drawCircle(ring.copy(alpha=.8f),r,center,style=Stroke(2.dp.toPx()))
            drawCircle(Color(0xFFAC69FF).copy(alpha=.65f),r*.94f,center,style=Stroke(1.dp.toPx()))
            for(k in 0..5){
                val a=k*PI/3;val b=(k+2)*PI/3
                drawLine(ring.copy(alpha=.19f),center+Offset((cos(a)*r*.79).toFloat(),(sin(a)*r*.79).toFloat()),center+Offset((cos(b)*r*.79).toFloat(),(sin(b)*r*.79).toFloat()),1.dp.toPx())
            }
            repeat(24){k->
                val a=k*PI/12;val p=center+Offset((cos(a)*r*.9).toFloat(),(sin(a)*r*.9).toFloat())
                val d=Offset((cos(a)*r*.035).toFloat(),(sin(a)*r*.035).toFloat())
                drawLine(ring.copy(alpha=.72f),p-d,p+d,1.5.dp.toPx())
            }
        }
        listOf(1f,.86f,.72f).forEach { drawCircle(ring.copy(alpha=.24f),r*it,center,style=Stroke(1.dp.toPx())) }
        repeat(12) { i ->
            val angle=i*PI/6
            val a=Offset(center.x+(cos(angle)*r*.86).toFloat(),center.y+(sin(angle)*r*.86).toFloat())
            val b=Offset(center.x+(cos(angle)*r).toFloat(),center.y+(sin(angle)*r).toFloat())
            drawLine(ring.copy(alpha=.4f),a,b,1.dp.toPx())
        }
        if(guide!=null) {
            val all=guide.drawing.flatten()
            val minX=all.minOf{it.x};val maxX=all.maxOf{it.x};val minY=all.minOf{it.y};val maxY=all.maxOf{it.y}
            val factor=(r*1.2f/max(maxX-minX,maxY-minY)).toFloat()
            fun position(p:RunePoint)=Offset(center.x+(p.x-(minX+maxX)/2).toFloat()*factor,center.y+(p.y-(minY+maxY)/2).toFloat()*factor)
            guide.drawing.forEach { line->line.zipWithNext().forEach{(a,b)->drawLine(ink.copy(alpha=.34f),position(a),position(b),3.dp.toPx(),cap=StrokeCap.Round)} }
        }
        (strokes+listOf(current)).forEach { points ->
            points.zipWithNext().forEach { (a,b) ->
                val side=min(size.width,size.height);val start=center+a*side;val end=center+b*side
                drawLine(ink.copy(alpha=.14f),start,end,19.dp.toPx(),cap=StrokeCap.Round)
                drawLine(ink.copy(alpha=.28f),start,end,10.dp.toPx(),cap=StrokeCap.Round)
                drawLine(ink,start,end,4.dp.toPx(),cap=StrokeCap.Round)
                if(arcane)drawLine(Color.White.copy(alpha=.7f),start,end,1.4.dp.toPx(),cap=StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun GrimoireScreen(modifier: Modifier,progress:MageProgress) {
    var selected by rememberSaveable { mutableStateOf(0) }
    val rune=runes[selected]
    val strokes=remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var result by remember { mutableStateOf<RuneMatch?>(null) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
    Column(modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionTitle("Гримуар","${progress.unlocked.size}/24 открыто · тренировка всех рун")
        RunePicker(selected){selected=it;strokes.clear();current=emptyList();result=null}
        Frame(Modifier.fillMaxWidth()) {
            Text("Тренировка: "+rune.glyph+" "+rune.name,color=Gold,fontSize=18.sp)
            FilterChip(selected=showGuide,onClick={showGuide=!showGuide},label={Text("Образец")})
            RuneCanvas(strokes,current,if(showGuide)rune else null,{current=it;result=null},{if(it.size>1)strokes.add(it);current=emptyList()},Modifier.fillMaxWidth().height(220.dp))
            Text(matchText(result),color=if(result?.accepted==true)Green else Muted,fontSize=12.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick={strokes.clear();current=emptyList();result=null},enabled=strokes.isNotEmpty()){Text("Очистить")}
                Button(onClick={result=RuneRecognizer.recognize(drawingOf(strokes),rune.glyph)},enabled=strokes.isNotEmpty()&&current.isEmpty()){Text("Проверить")}
            }
        }
        runes.chunked(2).forEachIndexed { row, items ->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { col,item ->
                    val index=row*2+col
                    Frame(Modifier.weight(1f).clickable { selected=index;strokes.clear();current=emptyList();result=null }) {
                        Text(item.glyph,color=item.tint(),fontSize=36.sp)
                        Text(item.name,color=if(selected==index) Gold else Color.White,fontWeight=FontWeight.Bold)
                        Text(item.description+" · "+item.mana+" MP",color=Muted,fontSize=11.sp)
                        Text(if(item.glyph in progress.unlocked)"Открыта" else "Откроется на уровне ${Progression.requiredLevel(item.glyph)}",color=if(item.glyph in progress.unlocked)Green else Gold,fontSize=11.sp)
                    }
                }
            }
        }
        SectionTitle("Рецепты","Предварительный каталог")
        listOf("ᚠ + ᚢ" to "Огненный взрыв","ᛉ + ᛁ" to "Ледяной барьер","ᚠ + ᚢ + ᚺ" to "Пламя хаоса","ᛒ + ᛉ + ᚹ" to "Благословение").forEach { (glyph,name) ->
            Frame(Modifier.fillMaxWidth()) { Text(glyph,color=Gold,fontSize=25.sp);Text(name) }
        }
    }
}

@Composable
private fun WorldScreen(modifier: Modifier, openDuel: ()->Unit) {
    Column(modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionTitle("Мир","Сказание о Короне Рун")
        Frame(Modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF2B303D),Night)))
                val w=size.width;val h=size.height
                val points=listOf(Offset(w*.16f,h*.82f),Offset(w*.38f,h*.55f),Offset(w*.66f,h*.65f),Offset(w*.83f,h*.20f))
                points.zipWithNext().forEach { (a,b)->drawLine(Gold.copy(alpha=.6f),a,b,2.dp.toPx()) }
                points.forEachIndexed { i,p->drawCircle(if(i==0) Gold else Border,12.dp.toPx(),p);drawCircle(Night,7.dp.toPx(),p) }
            }
            Text("Путь к Короне",color=Gold,fontWeight=FontWeight.Bold)
            Text("Карта-концепт · сюжет и продвижение будут подключены на этапе 7.",color=Muted,fontSize=12.sp)
        }
        listOf("01 · Долина рун","02 · Забытый лес","03 · Огненная крепость","04 · Корона рун").forEach { name ->
            Frame(Modifier.fillMaxWidth()) { Text(name,color=Gold);Text("Регион в разработке",color=Muted,fontSize=11.sp) }
        }
        Button(onClick=openDuel,modifier=Modifier.fillMaxWidth()) { Text("Открыть тренировочную арену") }
    }
}
