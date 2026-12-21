package com.amiral.monajat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import com.amiral.monajat.data.TodaySource
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.Planner
import com.amiral.monajat.domain.fmtMinutes
import com.amiral.monajat.domain.fmtSeconds
import com.amiral.monajat.domain.fa
import com.amiral.monajat.domain.faDigits
import com.amiral.monajat.scheduler.Scheduler
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun HomeScreen() {
    val p = palette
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
    // One source of truth for "do we have today's times": the cards below all derive from it.
    val source = remember(cacheIndex, manual, settings.activeCityId, j) { Repo.todaySource(settings.activeCityId, j) }
    val times = if (source == TodaySource.NONE) null else Repo.timesFor(settings.activeCityId, j)
    val next = upcoming.firstOrNull()

    // Hero
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroEnd))).padding(16.dp),
    ) {
        Text(Jalali.format(j), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text(Jalali.weekdayName(today.dayOfWeek), fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.16f)).padding(12.dp),
        ) {
            if (next != null) {
                val whenText = if (next.date.isAfter(today)) " (فردا)" else ""
                Text("پخش بعدی: مناجات ${next.prayer.shortTitle}$whenText", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                val remain = ((next.startMillis() - now) / 1000).coerceAtLeast(0)
                Text(
                    clock(remain),
                    fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier.padding(top = 2.dp),
                )
                val detail = if (next.adhanMinutes != null && sections[next.prayer]?.beforeAdhan == true) {
                    "شروع پخش ساعت ${fmtSeconds(next.startSecOfDay)} — پیش از اذان ${fmtMinutes(next.adhanMinutes)}"
                } else {
                    "شروع پخش ساعت ${fmtSeconds(next.startSecOfDay)}"
                }
                Text(detail, fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                Text("فایل: ${next.file.name}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text("پخش بعدی", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                Text("برنامه‌ای زمان‌بندی نشده", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "یک بخش را فعال کنید، فایل صوتی اضافه کنید و مطمئن شوید زمان اذان در دسترس است.",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), lineHeight = 19.sp,
                )
            }
        }
    }

    // Today's adhans
    AppCard {
        CardTitle("🕌 اذان‌های امروز") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (source == TodaySource.MANUAL) Badge("دستی", muted = true)
                Badge(city?.name ?: "—")
            }
        }
        if (times == null) {
            WarnBox(
                "زمان اذان امروز برای «${city?.name ?: ""}» ذخیره نشده است و هیچ زمان نمونه‌ای نمایش داده نمی‌شود. " +
                    "از «تنظیمات ← حافظه نهان» اطلاعات سال را دریافت کنید، فایل JSON درون‌ریزی کنید یا زمان‌های امروز را دستی وارد کنید.",
            )
        }
        Prayer.entries.forEachIndexed { i, pr ->
            val cfg = sections[pr]
            val plan = if (cfg != null) Planner.planFor(pr, cfg, settings.defaultGapSec, today, times) else null
            val enabled = cfg?.enabled == true
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp).alpha(if (enabled) 1f else 0.5f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(p.goldSoft),
                    contentAlignment = Alignment.Center,
                ) { Text(pr.emoji, fontSize = 20.sp) }
                Column(Modifier.weight(1f)) {
                    Text(pr.adhanTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.text)
                    val sub = when {
                        !enabled -> "غیرفعال"
                        cfg?.files.isNullOrEmpty() -> "فایلی انتخاب نشده"
                        else -> "🎧 " + (Planner.pickFile(pr, cfg!!, today)?.name ?: "")
                    }
                    Text(sub, fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        times?.let { fmtMinutes(it.forPrayer(pr)) } ?: "—:—",
                        fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = p.gold,
                    )
                    Text(
                        if (enabled && plan != null) "شروع ${fmtSeconds(plan.startSecOfDay)}" else "—",
                        fontSize = 11.sp, color = p.muted,
                    )
                }
            }
            if (i < Prayer.entries.lastIndex) Divider()
        }
    }

    // Status (derived from the same `source` as the times above)
    val hasYear = cacheIndex.any { it.cityId == settings.activeCityId && it.year == j.year }
    AppCard {
        CardTitle("ℹ️ وضعیت")
        SettingRow(
            title = "داده‌های اذان — ${city?.name ?: ""}",
            desc = when {
                refresh is com.amiral.monajat.data.RefreshState.Loading -> "در حال دریافت…"
                source == TodaySource.MANUAL ->
                    "زمان‌های امروز دستی وارد شده" + if (hasYear) " — سال ${j.year.fa()} هم ذخیره است" else " — تقویم سال ذخیره نشده"
                source == TodaySource.CACHE -> "ذخیره‌شده برای سال ${j.year.fa()} — آفلاین در دسترس"
                hasYear -> "سال ${j.year.fa()} ذخیره است اما امروز در آن پیدا نشد"
                else -> "داده‌ای برای سال ${j.year.fa()} نیست — دریافت، درون‌ریزی JSON یا ورود دستی را از تنظیمات انجام دهید"
            },
        ) {
            when (source) {
                TodaySource.MANUAL -> Badge("✓ دستی")
                TodaySource.CACHE -> Badge("✓ آماده")
                TodaySource.NONE -> Badge("! ناموجود", danger = true)
            }
        }
        SettingRow(
            title = "زمان‌بندی پس‌زمینه",
            desc = if (Scheduler.canScheduleExact(androidx.compose.ui.platform.LocalContext.current)) "آلارم دقیق فعال است" else "مجوز آلارم دقیق داده نشده (از تنظیمات بدهید)",
        ) {
            val ok = Scheduler.canScheduleExact(androidx.compose.ui.platform.LocalContext.current)
            Badge(if (ok) "✓ فعال" else "! محدود", danger = !ok)
        }
    }
}

private fun clock(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%02d:%02d:%02d".format(h, m, s).faDigits()
}
