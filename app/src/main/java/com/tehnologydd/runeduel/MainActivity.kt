package com.tehnologydd.runeduel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RuneDuelApp() }
    }
}

private val Night = Color(0xFF100F19)
private val Gold = Color(0xFFE3C58D)
private val scheme = darkColorScheme(
    primary = Gold, onPrimary = Night, background = Night,
    surface = Color(0xFF211C2B), onSurface = Color(0xFFF1E8D8),
    onBackground = Color(0xFFF1E8D8)
)
enum class Destination(val title: String, val rune: String, val note: String) {
    DUEL("Дуэль", "ᚠ", "Здесь появится поле начертания и магический бой."),
    GRIMOIRE("Гримуар", "ᛉ", "Здесь появятся руны, рецепты и тренировка."),
    MAGE("Маг", "ᚢ", "Здесь появятся характеристики и экипировка."),
    WORLD("Мир", "ᛟ", "Здесь появятся карта, сюжет и арена.")
}

@Composable
fun RuneDuelApp() {
    var selected by rememberSaveable { mutableStateOf(Destination.DUEL.name) }
    val destination = Destination.valueOf(selected)
    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { selected = item.name },
                            icon = { Text(item.rune, fontSize = 24.sp) },
                            label = { Text(item.title) }
                        )
                    }
                }
            }
        ) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("МАГИЧЕСКАЯ ДУЭЛЬ РУН", color = Gold,
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text("Сказание о Короне Рун", color = Color(0xFFB8A8C9))
                Spacer(Modifier.weight(1f))
                Text(destination.rune, fontSize = 92.sp, color = Gold)
                Text(destination.title, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text(destination.note, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1f))
                Text("0.1.0 • Основа проекта", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
