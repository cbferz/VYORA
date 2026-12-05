package com.vyora.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF09090E)
private val SurfaceDark = Color(0xFF15141D)
private val Violet = Color(0xFF9B7CFF)
private val TextPrimary = Color(0xFFF6F3FF)
private val TextMuted = Color(0xFF9994A8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { VYORAApp() } }
    }
}

@Composable
private fun VYORAApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize(), color = Background, contentColor = TextPrimary) {
        Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("VYORA", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("MUSIC WITHOUT LIMITS", color = Violet, fontSize = 9.sp, letterSpacing = 2.sp)
                }
                Box(Modifier.size(42.dp).background(SurfaceDark, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Search, contentDescription = "Поиск", tint = TextPrimary)
                }
            }
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color(0xFF30234F), Color(0xFF171522), Color(0xFF111119))), RoundedCornerShape(28.dp))
                    .padding(22.dp)
            ) {
                Text("ТВОЙ МУЗЫКАЛЬНЫЙ МИР", color = Color(0xFFC9B9FF), fontSize = 10.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                Text("Твоя музыка.\nТвои правила.", color = TextPrimary, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("Открывай новые треки и собирай свою коллекцию.", color = Color(0xFFC5BED4), fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(Violet, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = Color.White)
                    }
                    Text("  Исследовать музыку", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(28.dp))
            Text("ТВОЯ БИБЛИОТЕКА", color = TextMuted, fontSize = 11.sp, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(12.dp))
            listOf("Недавно прослушанное", "Любимые треки", "Мои плейлисты").forEachIndexed { index, label ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).background(SurfaceDark, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Icon(
                            when (index) {
                                1 -> Icons.Default.FavoriteBorder
                                2 -> Icons.Default.LibraryMusic
                                else -> Icons.Default.Home
                            },
                            contentDescription = null,
                            tint = Violet
                        )
                    }
                    Text(label, Modifier.padding(start = 13.dp), color = TextPrimary, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(22.dp)).padding(vertical = 13.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    "Главная" to Icons.Default.Home,
                    "Обзор" to Icons.Default.Explore,
                    "Поиск" to Icons.Default.Search,
                    "Медиатека" to Icons.Default.LibraryMusic
                )
                tabs.forEachIndexed { index, tab ->
                    Column(
                        Modifier.clickable { selectedTab = index }.padding(horizontal = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(tab.second, contentDescription = tab.first, tint = if (selectedTab == index) Violet else TextMuted)
                        Text(tab.first, color = if (selectedTab == index) Violet else TextMuted, fontSize = 9.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
