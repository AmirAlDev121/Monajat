package com.amiral.monajat.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiral.monajat.data.Repo

private enum class Tab(val id: String, val title: String, val subtitle: String, val icon: String) {
    HOME("home", "امروز", "مناجات پیش از اذان", "🏠"),
    SECTIONS("sections", "بخش‌ها", "تنظیم هر نوبت نماز", "🕋"),
    LIBRARY("library", "کتابخانه", "فایل‌های مناجات", "🎧"),
    SETTINGS("settings", "تنظیمات", "شهرها، ظاهر و مجوزها", "⚙️"),
}

@Composable
fun RootScreen() {
    val p = palette
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf("home") }

    LaunchedEffect(Unit) {
        Repo.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    BackHandler(enabled = screen == "about") { screen = "settings" }
    BackHandler(enabled = screen != "home" && screen != "about") { screen = "home" }

    val (title, subtitle) = when (screen) {
        "about" -> "درباره" to "مناجات"
        else -> Tab.entries.firstOrNull { it.id == screen }?.let { it.title to it.subtitle } ?: ("" to "")
    }

    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.text)
                Text(subtitle, fontSize = 12.sp, color = p.muted)
            }
            if (screen == "about") {
                // In RTL the "forward" arrow points to the right edge, i.e. back to the previous screen.
                SmallIconButton("→") { screen = "settings" }
            }
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), enabled = true)
                .padding(horizontal = 16.dp).padding(bottom = 16.dp),
        ) {
            when (screen) {
                "home" -> HomeScreen()
                "sections" -> SectionsScreen()
                "library" -> LibraryScreen()
                "settings" -> SettingsScreen(onAbout = { screen = "about" })
                "about" -> AboutScreen()
            }
        }

        BottomBar(selected = if (screen == "about") "settings" else screen, onSelect = { screen = it })
    }
}

@Composable
private fun BottomBar(selected: String, onSelect: (String) -> Unit) {
    val p = palette
    Column(Modifier.fillMaxWidth().background(p.surface)) {
        Divider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp)) {
            Tab.entries.forEach { t ->
                val sel = t.id == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onSelect(t.id) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (sel) p.goldSoft else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                    ) { Text(t.icon, fontSize = 20.sp) }
                    Text(
                        t.title, fontSize = 11.sp,
                        color = if (sel) p.gold else p.muted,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
