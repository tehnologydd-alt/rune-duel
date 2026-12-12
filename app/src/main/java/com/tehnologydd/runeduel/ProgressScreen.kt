package com.tehnologydd.runeduel

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tehnologydd.runeduel.domain.*

private val Ink=Color(0xFFC0B1CB)
private val CardColor=Color(0xFF211630)
private val Mint=Color(0xFF83E99E)
@Composable
private fun ProgressCard(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(CardColor,RoundedCornerShape(12.dp))
        .border(1.dp,Gold.copy(alpha=.4f),RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp),content=content)
}
@Composable
internal fun ProgressScreen(p:MageProgress,message:String,onBuy:(String)->Unit,onEquip:(String)->Unit,modifier:Modifier){
    var shop by remember{mutableStateOf(false)}
    var slot by remember{mutableStateOf(GearSlot.STAFF)}
    var confirm by remember{mutableStateOf<GearItem?>(null)}
    val floor=Progression.threshold(p.level)
    val ceil=Progression.threshold(p.level+1)
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(5.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
        ProgressCard{
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("МАГ РУН",color=Gold,fontSize=20.sp,fontWeight=FontWeight.Bold)
                    Text("Уровень ${p.level} / 10",color=Ink,fontSize=13.sp)
                }
                Text("◈ ${p.gold}",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
            }
            LinearProgressIndicator(progress={if(p.level==10)1f else ((p.xp-floor).toFloat()/(ceil-floor)).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(7.dp),color=Gold,trackColor=Night)
            Text(if(p.level==10)"Максимальный уровень · ${p.xp} XP" else "${p.xp-floor} / ${ceil-floor} XP до уровня ${p.level+1}",color=Ink,fontSize=12.sp)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text("Побед ${p.wins}",color=Mint,fontSize=12.sp)
                Text("Поражений ${p.losses}",color=Ink,fontSize=12.sp)
                Text("Руны ${p.unlocked.size}/24",color=Gold,fontSize=12.sp)
            }
        }
        ProgressCard{
            Text("Характеристики следующей дуэли",color=Gold,fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Stat("HP",p.maxHp,Color(0xFF83E99E),Modifier.weight(1f))
                Stat("MP",p.maxMana,Color(0xFF59D9FF),Modifier.weight(1f))
                Stat("Мана / ход",p.regen,Color(0xFFC29AFF),Modifier.weight(1f))
            }
            Text("Атака +${p.bonuses.attack} · Щит +${p.bonuses.defense} · Лечение +${p.bonuses.heal}",color=Ink,fontSize=12.sp)
            Text("Посох: "+(GearCatalog.find(p.staff)?.name?:"—"),fontSize=12.sp)
            Text("Перчатки: "+(GearCatalog.find(p.gloves)?.name?:"—"),fontSize=12.sp)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            if(!shop)Button(onClick={shop=false},modifier=Modifier.weight(1f)){Text("Инвентарь")} else OutlinedButton(onClick={shop=false},modifier=Modifier.weight(1f)){Text("Инвентарь")}
            if(shop)Button(onClick={shop=true},modifier=Modifier.weight(1f)){Text("Магазин")} else OutlinedButton(onClick={shop=true},modifier=Modifier.weight(1f)){Text("Магазин")}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(selected=slot==GearSlot.STAFF,onClick={slot=GearSlot.STAFF},label={Text("Посохи")})
            FilterChip(selected=slot==GearSlot.GLOVES,onClick={slot=GearSlot.GLOVES},label={Text("Перчатки")})
        }
        if(message.isNotEmpty())Text(message,color=Gold,fontSize=12.sp)
        Text(if(shop)"Покупки за заработанное в игре золото" else "Экипировка действует с начала следующей дуэли",color=Ink,fontSize=12.sp)
        GearCatalog.all.filter{it.slot==slot&&(shop||it.id in p.owned)}.forEach{item->
            val owned=item.id in p.owned
            val equipped=item.id==p.staff||item.id==p.gloves
            ProgressCard{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    GearPreview(item)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(item.name,color=Gold,fontWeight=FontWeight.Bold)
                        Text("Уровень ${item.level} · "+if(owned)"В инвентаре" else "${item.price} золота",color=Ink,fontSize=12.sp)
                        Text(gearStats(item),color=Mint,fontSize=11.sp)
                    }
                }
                if(owned)Button(onClick={onEquip(item.id)},enabled=!equipped&&p.level>=item.level,modifier=Modifier.fillMaxWidth()){
                    Text(if(equipped)"Экипировано" else "Экипировать")
                }else Button(onClick={confirm=item},enabled=p.level>=item.level&&p.gold>=item.price,modifier=Modifier.fillMaxWidth()){
                    Text(if(p.level<item.level)"Откроется на уровне ${item.level}" else if(p.gold<item.price)"Недостаточно золота" else "Купить · ${item.price}")
                }
            }
        }
        ProgressCard{
            Text("Следующие руны",color=Gold,fontWeight=FontWeight.Bold)
            val next=RuneCatalog.all.filter{Progression.requiredLevel(it.glyph)==p.level+1}
            Text(if(next.isEmpty())"Все руны открыты" else next.joinToString("   "){it.glyph+" "+it.name},color=Ink,fontSize=13.sp)
        }
    }
    confirm?.let{item->AlertDialog(onDismissRequest={confirm=null},title={Text(item.name)},text={Text("Купить за ${item.price} золота? Остаток: ${p.gold-item.price}.")},
        confirmButton={TextButton(onClick={confirm=null;onBuy(item.id)}){Text("Купить")}},dismissButton={TextButton(onClick={confirm=null}){Text("Отмена")}})}
}
@Composable
private fun Stat(label:String,value:Int,color:Color,modifier:Modifier){
    Column(modifier.background(Night,RoundedCornerShape(8.dp)).padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Text(label,color=Ink,fontSize=10.sp)
        Text(value.toString(),color=color,fontSize=23.sp,fontWeight=FontWeight.Bold)
    }
}
private fun gearStats(i:GearItem):String=listOf("HP" to i.hp,"MP" to i.mana,"Мана/ход" to i.regen,"Атака" to i.attack,"Щит" to i.defense,"Лечение" to i.heal)
    .filter{it.second>0}.joinToString(" · "){(k,v)->"$k +$v"}.ifEmpty{"Базовая экипировка"}
@Composable
private fun GearPreview(item:GearItem){
    val context=LocalContext.current
    val rev=LocalArtRevision.current
    val art=remember(context,rev,item.id){loadArt(context,"art/sprites/mage/${item.id}.png")}
    Box(Modifier.size(75.dp).background(Night,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){
        if(art!=null)Image(bitmap=art,contentDescription=item.name,modifier=Modifier.fillMaxSize().padding(4.dp),contentScale=ContentScale.Fit)
        else Text(if(item.slot==GearSlot.STAFF)"ᛏ" else "ᛉ",fontSize=32.sp,color=Gold)
    }
}
