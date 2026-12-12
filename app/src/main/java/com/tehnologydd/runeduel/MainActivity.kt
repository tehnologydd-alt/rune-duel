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

private data class Rune(val glyph: String, val name: String, val description: String, val color: Color)
private val runes = listOf(
    Rune("ᚠ","Феху","Огненный импульс",Red),
    Rune("ᚢ","Уруз","Усиление атаки",Gold),
    Rune("ᛉ","Альгиз","Магический щит",Blue),
    Rune("ᛁ","Иса","Ледяная магия",Color(0xFF70C8DF)),
    Rune("ᛒ","Беркана","Восстановление",Green),
    Rune("ᚺ","Хагалаз","Ослабление врага",Color(0xFFB795E8))
)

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
                    Destination.DUEL -> DuelScreen(guide, { guide = !guide }, Modifier.weight(1f))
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
private fun Fighter(name: String, dragon: Boolean, modifier: Modifier) {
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
        Text("Ур. 3 · Щит 0", color = Muted, fontSize = 10.sp)
        Meter(if(dragon) "145 / 145 HP" else "112 / 112 HP",1f,if(dragon) Red else Green)
        Meter(if(dragon) "26 / 26 MP · +11" else "32 / 32 MP · +13",1f,Blue)
    }
}

@Composable
private fun DuelScreen(guide: Boolean, toggleGuide: ()->Unit, modifier: Modifier) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fighter("Твой маг",false,Modifier.weight(1f))
            Fighter("Дракон",true,Modifier.weight(1f))
        }
        Frame(Modifier.fillMaxWidth()) {
            Text("Следующие действия противника", color = Muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Угли" to 14,"Шар" to 16,"Пламя" to 27,"Жар" to 13).forEach { (name,damage) ->
                    Column(Modifier.weight(1f).background(Color(0xFF39262D),RoundedCornerShape(8.dp)).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("✦ $damage", color = Red, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(name, fontSize = 10.sp, color = Muted)
                    }
                }
            }
            Text("Ещё 1 действие · прогноз из макета",color=Muted,fontSize=10.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ᚠ",color=Gold,fontSize=38.sp,modifier=Modifier.padding(end=12.dp))
            Column(Modifier.weight(1f)) {
                Text("Феху · Огненный импульс",fontWeight=FontWeight.Bold,color=Gold,fontSize=14.sp)
                Text("20 урона · крит 8% · 4 маны",color=Muted,fontSize=11.sp)
            }
            TextButton(onClick=toggleGuide,contentPadding=PaddingValues(3.dp)) { Text(if(guide) "Скрыть образец" else "Образец",fontSize=10.sp) }
        }
        RuneCanvas(strokes,current,guide,{current=it},{ if(it.size>1) strokes.add(it); current=emptyList() },Modifier.fillMaxWidth().height(240.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(if(strokes.isEmpty()) "Начерти ᚠ на поле" else "Штрихов: "+strokes.size,Modifier.weight(1f),color=Muted,fontSize=12.sp)
            Text("Точность: —",color=Muted,fontSize=11.sp)
        }
        Frame(Modifier.fillMaxWidth()) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("КОМБО РУН",Modifier.weight(1f),color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                Text("0 / 9 · 0 MP",color=Muted,fontSize=11.sp)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                repeat(9) { i ->
                    Box(Modifier.weight(1f).aspectRatio(1f).border(1.dp,Border,RoundedCornerShape(5.dp)),contentAlignment=Alignment.Center) {
                        Text((i+1).toString(),color=Muted,fontSize=11.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick={if(strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)},enabled=strokes.isNotEmpty(),modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)) { Text("Отменить",fontSize=12.sp) }
            OutlinedButton(onClick={strokes.clear();current=emptyList()},enabled=strokes.isNotEmpty()||current.isNotEmpty(),modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)) { Text("Стереть",fontSize=12.sp) }
            Button(onClick={},enabled=false,modifier=Modifier.weight(1.4f),contentPadding=PaddingValues(4.dp)) { Text("Применить",fontSize=12.sp) }
        }
        Text("Режим интерфейса: рисунок работает; распознавание и бой подключаются на этапах 3–4.",color=Muted,fontSize=11.sp)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RuneCanvas(strokes: List<List<Offset>>, current: List<Offset>, guide: Boolean,
                       update: (List<Offset>)->Unit, finish: (List<Offset>)->Unit, modifier: Modifier) {
    val onUpdate by rememberUpdatedState(update)
    val onFinish by rememberUpdatedState(finish)
    Canvas(modifier.background(Night,RoundedCornerShape(14.dp)).border(1.dp,Border,RoundedCornerShape(14.dp))
        .pointerInput(Unit) {
            var points = emptyList<Offset>()
            fun normalized(p: Offset) = Offset((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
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
        if(guide) {
            val x=center.x-r*.23f; val top=center.y-r*.55f; val bottom=center.y+r*.59f
            val hint=Gold.copy(alpha=.34f)
            drawLine(hint,Offset(x,top),Offset(x,bottom),3.dp.toPx(),cap=StrokeCap.Round)
            drawLine(hint,Offset(x,top+r*.38f),Offset(x+r*.55f,top),3.dp.toPx(),cap=StrokeCap.Round)
            drawLine(hint,Offset(x,top+r*.77f),Offset(x+r*.55f,top+r*.39f),3.dp.toPx(),cap=StrokeCap.Round)
        }
        (strokes+listOf(current)).forEach { points ->
            points.zipWithNext().forEach { (a,b) ->
                val start=Offset(a.x*size.width,a.y*size.height);val end=Offset(b.x*size.width,b.y*size.height)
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
    Column(modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionTitle("Гримуар","Знакомство с рунами · 6 из будущих 24")
        runes.chunked(2).forEachIndexed { row, items ->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { col,item ->
                    val index=row*2+col
                    Frame(Modifier.weight(1f).clickable { selected=index;strokes.clear();current=emptyList() }) {
                        Text(item.glyph,color=item.color,fontSize=36.sp)
                        Text(item.name,color=if(selected==index) Gold else Color.White,fontWeight=FontWeight.Bold)
                        Text(item.description,color=Muted,fontSize=11.sp)
                    }
                }
            }
        }
        Frame(Modifier.fillMaxWidth()) {
            Text("Тренировка: "+rune.glyph+" "+rune.name,color=Gold,fontSize=18.sp)
            RuneCanvas(strokes,current,selected==0,{current=it},{if(it.size>1)strokes.add(it);current=emptyList()},Modifier.fillMaxWidth().height(220.dp))
            OutlinedButton(onClick={strokes.clear();current=emptyList()},enabled=strokes.isNotEmpty()) { Text("Очистить") }
            Text("Распознавание будет подключено на следующем этапе.",color=Muted,fontSize=11.sp)
        }
        SectionTitle("Рецепты","Предварительный каталог")
        listOf("ᚠ + ᚢ" to "Огненный взрыв","ᛉ + ᛁ" to "Ледяной барьер","ᚠ + ᚢ + ᚺ" to "Пламя хаоса").forEach { (glyph,name) ->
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
