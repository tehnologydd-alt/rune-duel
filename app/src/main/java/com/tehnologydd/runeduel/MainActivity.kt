package com.tehnologydd.runeduel

import android.os.Bundle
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

internal val Night = Color(0xFF100F19)
internal val Gold = Color(0xFFE3C58D)
private val Muted = Color(0xFFC0B1CB)
private val Panel = Color(0xFF211C2B)
private val Border = Color(0xFF66533C)
private val Green = Color(0xFF78CE9E)
private val Red = Color(0xFFF18E80)
private val Blue = Color(0xFF92B9FF)
private val scheme = darkColorScheme(primary = Gold, onPrimary = Night, background = Night,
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
    var guide by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("rune_settings", 0) }
    var music by remember { mutableStateOf(prefs.getBoolean("music", true)) }
    var effects by remember { mutableStateOf(prefs.getBoolean("effects", true)) }
    val destination = Destination.valueOf(selected)
    var combo by remember { mutableStateOf(RuneCombo()) }
    var battle by remember { mutableStateOf(BattleState()) }
    BackHandler(destination != Destination.DUEL) { selected = Destination.DUEL.name }
    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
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
            Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✦", color = Gold, fontSize = 26.sp)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("МАГИЧЕСКАЯ ДУЭЛЬ", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Сказание о Короне Рун", color = Muted, fontSize = 11.sp)
                    }
                    TextButton(onClick = { settings = true }, contentPadding = PaddingValues(4.dp)) { Text("⚙", fontSize = 23.sp) }
                }
                when (destination) {
                    Destination.DUEL -> DuelScreen(guide, { guide = !guide }, combo, {combo=it}, battle,
                        onCast={CombatEngine.cast(battle,combo)?.let{battle=it;combo=RuneCombo()}},
                        onPass={CombatEngine.pass(battle)?.let{battle=it;combo=RuneCombo()}},
                        onRestart={battle=BattleState.newDuel(battle.enemyKind);combo=RuneCombo()},
                        onEnemy={battle=BattleState.newDuel(it);combo=RuneCombo()},
                        modifier=Modifier.weight(1f))
                    Destination.GRIMOIRE -> GrimoireScreen(Modifier.weight(1f))
                    Destination.MAGE -> MageScreen(Modifier.weight(1f))
                    Destination.WORLD -> WorldScreen(Modifier.weight(1f)) { selected = Destination.DUEL.name }
                }
            }
        }
        if (settings) AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Настройки") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingRow("Музыка боя", music) { music = it; prefs.edit().putBoolean("music",it).apply() }
                    SettingRow("Звуковые эффекты", effects) { effects = it; prefs.edit().putBoolean("effects",it).apply() }
                    SettingRow("Подсказка руны", guide) { guide = it }
                    Text("Звук будет подключён на этапе полировки. Настройки звука сохраняются.", color = Muted, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { settings = false }) { Text("Готово") } }
        )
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

@Composable
private fun DuelScreen(guide: Boolean, toggleGuide: ()->Unit, combo:RuneCombo, onCombo:(RuneCombo)->Unit,
                       battle:BattleState,onCast:()->Unit,onPass:()->Unit,onRestart:()->Unit,onEnemy:(EnemyKind)->Unit,modifier: Modifier) {
    var drawing by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var chooseEnemy by remember { mutableStateOf(false) }
    var pendingEnemy by remember { mutableStateOf<EnemyKind?>(null) }
    var confirmPass by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showForecast by remember { mutableStateOf(false) }
    val active=battle.outcome==BattleOutcome.ACTIVE
    val enabled=active&&!playing
    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom=4.dp)) {
        val wide=maxWidth>maxHeight
        val scene: @Composable (Modifier)->Unit = { area ->
            Box(area) {
                BattleScene(battle,onPlaying={playing=it},modifier=Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.TopStart).padding(6.dp).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("ХОД ${battle.turn}",color=Gold,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(Night.copy(alpha=.8f),RoundedCornerShape(6.dp)).padding(6.dp))
                        Spacer(Modifier.weight(1f))
                        Box {
                            TextButton(onClick={chooseEnemy=true},enabled=!playing,contentPadding=PaddingValues(3.dp)){Text("Противник ▾",fontSize=11.sp)}
                            DropdownMenu(expanded=chooseEnemy,onDismissRequest={chooseEnemy=false}){
                                EnemyKind.entries.forEach{kind->DropdownMenuItem(text={Text(kind.title)},onClick={chooseEnemy=false;pendingEnemy=kind})}
                            }
                        }
                    }
                    ArenaHud(battle.enemy,true,Modifier.fillMaxWidth(.62f).align(Alignment.CenterHorizontally))
                    if(active&&!playing) {
                        val move=battle.forecast(1).first()
                        TextButton(onClick={showForecast=true},modifier=Modifier.align(Alignment.CenterHorizontally),contentPadding=PaddingValues(2.dp)){
                            Text("Следом: "+move.name+"  ▾",fontSize=11.sp,color=Gold)
                        }
                    }
                }
                ArenaHud(battle.mage,false,Modifier.align(Alignment.BottomStart).padding(6.dp).fillMaxWidth(.56f))
                if(!active&&!playing) Column(Modifier.align(Alignment.Center).background(Night.copy(alpha=.92f),RoundedCornerShape(14.dp)).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(battle.outcome==BattleOutcome.VICTORY)"ПОБЕДА" else "ПОРАЖЕНИЕ",color=if(battle.outcome==BattleOutcome.VICTORY)Gold else Red,fontSize=24.sp,fontWeight=FontWeight.Bold)
                    Button(onClick=onRestart){Text("Новая дуэль")}
                }
            }
        }
        val controls: @Composable (Modifier)->Unit = { area ->
            Column(area.padding(3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("КОМБО ${combo.runes.size}/9",color=Gold,fontSize=11.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.weight(1f));Text("${combo.mana} / ${battle.mage.mana} MP",color=Blue,fontSize=11.sp)
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                    repeat(9){i->
                        val r=combo.runes.getOrNull(i)
                        Box(Modifier.weight(1f).height(34.dp).background(Panel,RoundedCornerShape(5.dp)).border(1.dp,Border,RoundedCornerShape(5.dp)),contentAlignment=Alignment.Center){
                            Text(r?.glyph?:"·",color=r?.spell?.tint()?:Muted,fontSize=if(r==null)12.sp else 21.sp)
                        }
                    }
                }
                combo.recipe?.let{Text(it,color=Gold,fontSize=12.sp)}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    OutlinedButton(onClick={drawing=true},enabled=enabled&&combo.runes.size<9,modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("ᚠ  Начертить",fontSize=13.sp)}
                    Button(onClick={playing=true;onCast()},enabled=enabled&&combo.runes.isNotEmpty()&&combo.mana<=battle.mage.mana,modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text(if(playing)"Магия…" else "Сотворить",fontSize=13.sp)}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    TextButton(onClick={onCombo(combo.removeLast())},enabled=enabled&&combo.runes.isNotEmpty(),contentPadding=PaddingValues(4.dp)){Text("Убрать",fontSize=11.sp)}
                    TextButton(onClick={onCombo(RuneCombo())},enabled=enabled&&combo.runes.isNotEmpty(),contentPadding=PaddingValues(4.dp)){Text("Сбросить",fontSize=11.sp)}
                    TextButton(onClick={confirmPass=true},enabled=enabled,contentPadding=PaddingValues(4.dp)){Text("Пропуск",fontSize=11.sp)}
                    TextButton(onClick={showLog=true},contentPadding=PaddingValues(4.dp)){Text("Журнал",fontSize=11.sp)}
                }
            }
        }
        if(wide) Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            scene(Modifier.weight(1.8f).fillMaxHeight())
            controls(Modifier.weight(1f).verticalScroll(rememberScrollState()))
        } else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
            scene(Modifier.weight(1f).fillMaxWidth())
            controls(Modifier.fillMaxWidth())
        }
    }
    if(drawing) RuneDrawingDialog(guide,toggleGuide,combo,battle.mage.mana,onCombo,{drawing=false})
    pendingEnemy?.let{kind->AlertDialog(onDismissRequest={pendingEnemy=null},title={Text("Новая дуэль")},text={Text("Сразиться с противником «"+kind.title+"»? Текущий бой будет сброшен.")},
        confirmButton={TextButton(onClick={pendingEnemy=null;onEnemy(kind)}){Text("Начать")}},dismissButton={TextButton(onClick={pendingEnemy=null}){Text("Отмена")}})}
    if(confirmPass) AlertDialog(onDismissRequest={confirmPass=false},title={Text("Пропустить ход?")},text={Text("Противник выполнит ход, а комбо будет очищено.")},
        confirmButton={TextButton(onClick={confirmPass=false;playing=true;onPass()}){Text("Пропустить")}},dismissButton={TextButton(onClick={confirmPass=false}){Text("Отмена")}})
    if(showLog) AlertDialog(onDismissRequest={showLog=false},title={Text("Журнал боя")},text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){battle.log.asReversed().forEach{Text(it,fontSize=12.sp)}}},confirmButton={TextButton(onClick={showLog=false}){Text("Закрыть")}})
    if(showForecast) AlertDialog(onDismissRequest={showForecast=false},title={Text("Прогноз противника")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){battle.forecast().forEachIndexed{i,move->Text((i+1).toString()+". "+move.name+" · "+move.damage+" · "+move.mana+" MP")};Text("Первый ход зафиксирован. Остальные зависят от боя.",color=Muted,fontSize=12.sp)}},confirmButton={TextButton(onClick={showForecast=false}){Text("Закрыть")}})
}

@Composable
private fun ArenaHud(f:Combatant,enemy:Boolean,modifier:Modifier) {
    Column(modifier.background(Night.copy(alpha=.84f),RoundedCornerShape(9.dp)).border(1.dp,Border,RoundedCornerShape(9.dp)).padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(f.name,color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            Text("${f.hp}/${f.maxHp}",fontSize=10.sp,color=if(enemy)Red else Green)
        }
        LinearProgressIndicator(progress={f.hp.toFloat()/f.maxHp},modifier=Modifier.fillMaxWidth().height(5.dp),color=if(enemy)Red else Green,trackColor=Color(0xFF393141))
        LinearProgressIndicator(progress={f.mana.toFloat()/f.maxMana.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(3.dp),color=Blue,trackColor=Color(0xFF393141))
        Text("${f.mana}/${f.maxMana} MP · Щит ${f.shield}"+(if(f.boost>0)" · +${f.boost} сила" else ""),fontSize=10.sp,color=Blue)
    }
}

@Composable
private fun RuneDrawingDialog(guide:Boolean,toggleGuide:()->Unit,combo:RuneCombo,mana:Int,onCombo:(RuneCombo)->Unit,onClose:()->Unit) {
    val strokes=remember{mutableStateListOf<List<Offset>>()}
    var current by remember{mutableStateOf<List<Offset>>(emptyList())}
    var index by rememberSaveable{mutableStateOf(0)}
    var free by rememberSaveable{mutableStateOf(false)}
    var match by remember{mutableStateOf<RuneMatch?>(null)}
    var feedback by remember{mutableStateOf("")}
    val rune=runes[index]
    fun reset(){strokes.clear();current=emptyList();match=null;feedback=""}
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(color=Night,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth(.97f).fillMaxHeight(.93f)){
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Начертание",color=Gold,fontSize=20.sp,modifier=Modifier.weight(1f))
                    TextButton(onClick=onClose){Text("Готово")}
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(if(free)"Свободная магия" else rune.glyph+" "+rune.name+" · "+rune.mana+" MP",color=Gold,modifier=Modifier.weight(1f))
                    RunePicker(index){index=it;free=false;reset()}
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    FilterChip(selected=free,onClick={free=!free;reset()},label={Text("По памяти")})
                    Spacer(Modifier.weight(1f));TextButton(onClick=toggleGuide,enabled=!free){Text(if(guide)"Скрыть образец" else "Образец")}
                }
                RuneCanvas(strokes,current,if(guide&&!free)rune else null,{current=it;match=null;feedback=""},{if(it.size>1)strokes.add(it);current=emptyList()},Modifier.fillMaxWidth().weight(1f))
                Text(matchText(match),color=if(match?.accepted==true)Green else Muted,fontSize=12.sp)
                if(feedback.isNotEmpty())Text(feedback,color=Red,fontSize=12.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    OutlinedButton(onClick={if(strokes.isNotEmpty())strokes.removeAt(strokes.lastIndex);match=null;feedback=""},enabled=strokes.isNotEmpty(),modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Отменить",fontSize=11.sp)}
                    OutlinedButton(onClick={reset()},enabled=strokes.isNotEmpty(),modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Стереть",fontSize=11.sp)}
                    Button(onClick={match=RuneRecognizer.recognize(drawingOf(strokes),if(free)null else rune.glyph);if(match==null)feedback="Повтори рисунок"},enabled=strokes.isNotEmpty()&&current.isEmpty(),modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Проверить",fontSize=11.sp)}
                }
                Button(onClick={val next=match?.let{combo.add(it,mana)};if(next!=null){onCombo(next);reset();if(next.runes.size==9)onClose()}else feedback="Недостаточно маны или ячеек"},
                    enabled=match?.accepted==true&&combo.runes.size<9,modifier=Modifier.fillMaxWidth()){Text("Добавить в комбо · ${combo.runes.size}/9")}
            }
        }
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
                       update: (List<Offset>)->Unit, finish: (List<Offset>)->Unit, modifier: Modifier) {
    val onUpdate by rememberUpdatedState(update)
    val onFinish by rememberUpdatedState(finish)
    Canvas(modifier.background(Night,RoundedCornerShape(14.dp)).border(1.dp,Border,RoundedCornerShape(14.dp))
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
        val r = min(size.width,size.height)*.44f
        drawRect(Brush.radialGradient(listOf(Color(0xFF49342D),Night),center,r*1.4f))
        listOf(1f,.86f,.72f).forEach { drawCircle(Gold.copy(alpha=.24f),r*it,center,style=Stroke(1.dp.toPx())) }
        repeat(12) { i ->
            val angle=i*PI/6
            val a=Offset(center.x+(cos(angle)*r*.86).toFloat(),center.y+(sin(angle)*r*.86).toFloat())
            val b=Offset(center.x+(cos(angle)*r).toFloat(),center.y+(sin(angle)*r).toFloat())
            drawLine(Gold.copy(alpha=.4f),a,b,1.dp.toPx())
        }
        if(guide!=null) {
            val all=guide.drawing.flatten()
            val minX=all.minOf{it.x};val maxX=all.maxOf{it.x};val minY=all.minOf{it.y};val maxY=all.maxOf{it.y}
            val factor=(r*1.2f/max(maxX-minX,maxY-minY)).toFloat()
            fun position(p:RunePoint)=Offset(center.x+(p.x-(minX+maxX)/2).toFloat()*factor,center.y+(p.y-(minY+maxY)/2).toFloat()*factor)
            guide.drawing.forEach { line->line.zipWithNext().forEach{(a,b)->drawLine(Gold.copy(alpha=.34f),position(a),position(b),3.dp.toPx(),cap=StrokeCap.Round)} }
        }
        (strokes+listOf(current)).forEach { points ->
            points.zipWithNext().forEach { (a,b) ->
                val side=min(size.width,size.height);val start=center+a*side;val end=center+b*side
                drawLine(Gold.copy(alpha=.18f),start,end,13.dp.toPx(),cap=StrokeCap.Round)
                drawLine(Gold,start,end,4.dp.toPx(),cap=StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun GrimoireScreen(modifier: Modifier) {
    var selected by rememberSaveable { mutableStateOf(0) }
    val rune=runes[selected]
    val strokes=remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var result by remember { mutableStateOf<RuneMatch?>(null) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
    Column(modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionTitle("Гримуар","24 руны · выбери символ для тренировки")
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
private fun MageScreen(modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionTitle("Твой маг","Предварительный профиль персонажа")
        Fighter("Маг рун",false,Modifier.fillMaxWidth())
        Frame(Modifier.fillMaxWidth()) {
            Text("Характеристики",color=Gold,fontWeight=FontWeight.Bold)
            listOf("Здоровье" to "112","Мана" to "32","Восстановление маны" to "+13 / ход","Щит" to "0").forEach { (name,value) ->
                Row { Text(name,Modifier.weight(1f),color=Muted);Text(value,color=Gold) }
            }
        }
        Frame(Modifier.fillMaxWidth()) {
            Text("Экипировка",color=Gold,fontWeight=FontWeight.Bold)
            listOf("Посох","Мантия","Амулет","Кольцо").forEach { Text(it+" · не экипировано",color=Muted) }
            Text("Инвентарь и развитие — этап 6.",fontSize=12.sp,color=Muted)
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
