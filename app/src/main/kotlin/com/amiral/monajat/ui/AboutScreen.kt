package com.amiral.monajat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.amiral.monajat.domain.faDigits

@Composable
fun AboutScreen() {
    val p = palette
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0.0"
    }

    AppCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(p.heroStart, p.heroEnd))),
                contentAlignment = Alignment.Center,
            ) { Text("🕌", fontSize = 40.sp) }
            Text("مناجات", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.text, modifier = Modifier.padding(top = 10.dp))
            Text("پخش خودکار مناجات پیش از اذان", fontSize = 13.sp, color = p.muted)
            Text("نسخه ${version.faDigits().replace('.', '٫')}", fontSize = 13.sp, color = p.muted, modifier = Modifier.padding(top = 4.dp))
        }
    }

    AppCard {
        SettingRow("سازنده") { Text("AmirAl", fontWeight = FontWeight.Bold, color = p.text) }
        SettingRow("تلگرام") {
            Text(
                "Telegram · @AmirAlDev", color = p.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                style = TextStyle(textDirection = TextDirection.Ltr),
                modifier = Modifier.clickable { runCatching { uriHandler.openUri("https://t.me/AmirAlDev") } },
            )
        }
        SettingRow("منبع زمان اذان") {
            Text(
                "irangaah.ir", color = p.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                style = TextStyle(textDirection = TextDirection.Ltr),
                modifier = Modifier.clickable { runCatching { uriHandler.openUri("https://irangaah.ir") } },
            )
        }
        SettingRow("حریم خصوصی", "همه داده‌ها فقط روی گوشی شما می‌ماند؛ هیچ تحلیل یا ردیابی‌ای وجود ندارد.")
    }
}
