package com.amiral.monajat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import com.amiral.monajat.data.TodaySource
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.Planner
import com.amiral.monajat.domain.fa
import com.amiral.monajat.domain.faDigits
import com.amiral.monajat.domain.fmtMinutes
import com.amiral.monajat.domain.fmtSeconds
import com.amiral.monajat.scheduler.Scheduler
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun HomeScreen() {
    val p = palette
    val context = LocalContext.current
    val sections by Repo.sections.collectAsState()
    val settings by Repo.settings.collectAsState()
    val cities by Repo.cities.collectAsState()
    val upcoming by Repo.upcoming.collectAsState()
    val cacheIndex by Repo.cacheIndex.collectAsState()
    val manual by Repo.manual.collectAsState()
    val refresh by Repo.refresh.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val today = LocalDate.now()
    val j = Jalali.fromGregorian(today)
    val city = cities.firstOrNull { it.id == settings.activeCityId }
    // One source of truth for "do we have today's times": every card below derives from it.
    val source = remember(cacheIndex, manual, settings.activeCityId, j) { Repo.todaySource(settings.activeCityId, j) }
    val times = if (source == TodaySource.NONE) null else Repo.timesFor(settings.activeCityId, j)
    val hasYear = cacheIndex.any { it.cityId == settings.activeCityId && it.year == j.year }
    val next = upcoming.firstOrNull()

    // ---- Hero: date + next playback ----
    Column(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroEnd))).padding(20.dp),
    ) {
        Text(Jalali.weekdayName(today.dayOfWeek), fontSize = 15.sp, color = Color.White.copy(alpha = 0.9f))
        Text(Jalali.format(j), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.16f)).padding(16.dp),
        ) {
            if (next != null) {
                val whenText = if (next.date.isAfter(today)) " (فردا)" else ""
                Text("پخش بعدی: مناجات ${next.prayer.shortTitle}$whenText", fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
                val remain = ((next.startMillis() - now) / 1000).coerceAtLeast(0)
                Text(
                    clock(remain),
                    fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                val detail = if (next.adhanMinutes != null && sections[next.prayer]?.beforeAdhan == true) {
                    "شروع پخش ساعت ${fmtSeconds(next.startSecOfDay)} — پیش از اذان ${fmtMinutes(next.adhanMinutes)}"
                } else {
                    "شروع پخش ساعت ${fmtSeconds(next.startSecOfDay)}"
                }
                Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
                Text(
                    "🎧 ${next.file.name}", fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f), lineHeight = 21.sp,
                    style = TextStyle(textDirection = TextDirection.Content),
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Text("پخش بعدی", fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
                Text(
                    "برنامه‌ای زمان‌بندی نشده", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                Text(
                    "یک بخش را فعال کنید، فایل صوتی اضافه کنید و مطمئن شوید زمان اذان در دسترس است.",
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f), lineHeight = 22.sp,
                )
            }
        }
    }

    // ---- Today's adhans ----
    AppCard {
        CardTitle("🕌 اذان‌های امروز") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (source == TodaySource.MANUAL) Badge("دستی", muted = true)
                Badge(city?.name ?: "—")
            }
        }
        if (times == null) {
            // Never show placeholder numbers: no data means dashes.
            Text(
                "زمان اذان امروز موجود نیست؛ هیچ زمان نمونه‌ای نمایش داده نمی‌شود. وضعیت و راه‌حل در کارت «وضعیت داده» پایین‌تر است.",
                fontSize = 13.sp, color = p.muted, lineHeight = 22.sp, modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Prayer.entries.forEachIndexed { i, pr ->
            val cfg = sections[pr]
            val plan = if (cfg != null) Planner.planFor(pr, cfg, settings.defaultGapSec, today, times) else null
            val enabled = cfg?.enabled == true
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp).alpha(if (enabled) 1f else 0.55f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(p.goldSoft),
                    contentAlignment = Alignment.Center,
                ) { Text(pr.emoji, fontSize = 24.sp) }
                Column(Modifier.weight(1f)) {
                    Text(pr.adhanTitle, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.text)
                    val sub = when {
                        !enabled -> "غیرفعال"
                        cfg?.files.isNullOrEmpty() -> "فایلی انتخاب نشده"
                        else -> "🎧 " + (Planner.pickFile(pr, cfg!!, today)?.name ?: "")
                    }
                    Text(
                        sub, fontSize = 12.5.sp, color = p.muted, lineHeight = 20.sp,
                        style = TextStyle(textDirection = TextDirection.Content),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        times?.let { fmtMinutes(it.forPrayer(pr)) } ?: "—:—",
                        fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = if (times != null) p.gold else p.muted,
                    )
                    Text(
                        if (enabled && plan != null) "شروع ${fmtSeconds(plan.startSecOfDay)}" else "—",
                        fontSize = 12.sp, color = p.muted,
                    )
                }
            }
            if (i < Prayer.entries.lastIndex) Divider()
        }
    }

    // ---- Volume quick control ----
    AppCard {
        CardTitle("🔊 صدای پخش")
        VolumeControl(settings.volumePercent) { Repo.setVolume(it) }
        Hint(
            if (settings.useAlarmStream) {
                "مستقل از صدای رسانه و حالت بی‌صدا؛ پخش روی کانال آلارم انجام می‌شود."
            } else {
                "پخش روی کانال رسانه است و از صدای رسانه و حالت بی‌صدا تأثیر می‌گیرد."
            },
        )
    }

    // ---- Status (same component as in Settings) ----
    AppCard {
        CardTitle("ℹ️ وضعیت داده — ${city?.name ?: ""}")
        DataStatusBanner(
            cityName = city?.name ?: "",
            cityId = settings.activeCityId,
            year = j.year,
            source = source,
            hasYear = hasYear,
            refresh = refresh,
            onRetry = { Repo.refreshActive(force = true) },
        )
        val exact = Scheduler.canScheduleExact(context)
        SettingRow(
            title = "زمان‌بندی پس‌زمینه",
            desc = if (exact) "آلارم دقیق فعال است" else "مجوز آلارم دقیق داده نشده (از تنظیمات بدهید)",
        ) { Badge(if (exact) "✓ فعال" else "! محدود", danger = !exact) }
    }
}

private fun clock(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%02d:%02d:%02d".format(h, m, s).faDigits()
}
