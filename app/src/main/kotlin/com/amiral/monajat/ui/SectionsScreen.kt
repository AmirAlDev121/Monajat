package com.amiral.monajat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiral.monajat.data.AudioItem
import com.amiral.monajat.data.PlayMode
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.Planner
import com.amiral.monajat.domain.fa
import com.amiral.monajat.domain.fmtDuration
import com.amiral.monajat.domain.fmtGap
import com.amiral.monajat.domain.fmtMinutes
import com.amiral.monajat.domain.fmtSeconds
import java.time.LocalDate

@Composable
private fun rememberAudioPicker(prayer: Prayer): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) Repo.addFiles(prayer, uris)
    }
    return { launcher.launch(arrayOf("audio/*")) }
}

@Composable
fun PrayerTabs(selected: Prayer, onSelect: (Prayer) -> Unit) {
    val p = palette
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Prayer.entries.forEach { pr ->
            val sel = pr == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) p.gold else p.surface)
                    .clickable { onSelect(pr) }.padding(vertical = 10.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(pr.emoji, fontSize = 16.sp)
                Text(
                    pr.title, fontSize = 11.5.sp, textAlign = TextAlign.Center,
                    color = if (sel) Color.White else p.muted,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
fun SectionsScreen() {
    val p = palette
    var selected by rememberSaveable { androidx.compose.runtime.mutableStateOf(Prayer.FAJR.key) }
    val prayer = Prayer.fromKey(selected) ?: Prayer.FAJR
    val sections by Repo.sections.collectAsState()
    val settings by Repo.settings.collectAsState()
    val cacheIndex by Repo.cacheIndex.collectAsState()
    val manual by Repo.manual.collectAsState()
    val cfg = sections[prayer] ?: return
    val pickAudio = rememberAudioPicker(prayer)

    val today = LocalDate.now()
    val j = Jalali.fromGregorian(today)
    val times = remember(cacheIndex, manual, settings.activeCityId, j) { Repo.timesFor(settings.activeCityId, j) }
    val adhanToday = times?.forPrayer(prayer)

    PrayerTabs(prayer) { selected = it.key }

    AppCard {
        SettingRow(
            title = "فعال‌سازی ${prayer.title}",
            desc = "${prayer.adhanTitle}: " + (adhanToday?.let { fmtMinutes(it) } ?: "نامشخص"),
        ) { GoldSwitch(cfg.enabled) { v -> Repo.updateSection(prayer) { it.copy(enabled = v) } } }
    }

    Column(Modifier.alpha(if (cfg.enabled) 1f else 0.45f)) {
        val on = cfg.enabled
        val gap = cfg.gapSec ?: settings.defaultGapSec

        AppCard {
            CardTitle("⏱ زمان پخش")
            SettingRow("پخش پیش از اذان", "شروع = اذان − (مدت فایل + فاصله)") {
                GoldSwitch(cfg.beforeAdhan) { v -> if (on) Repo.updateSection(prayer) { it.copy(beforeAdhan = v) } }
            }
            if (cfg.beforeAdhan) {
                SettingRow("فاصله تا اذان", if (cfg.gapSec == null) "پیش‌فرض برنامه" else null) {
                    Stepper(
                        value = fmtGap(gap),
                        onMinus = { if (on) Repo.updateSection(prayer) { it.copy(gapSec = (gap - 30).coerceIn(0, 600)) } },
                        onPlus = { if (on) Repo.updateSection(prayer) { it.copy(gapSec = (gap + 30).coerceIn(0, 600)) } },
                    )
                }
                val file = Planner.pickFile(prayer, cfg, today)
                Column(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
                        .background(p.goldSoft).padding(12.dp),
                ) {
                    if (file == null) {
                        Text("ابتدا یک فایل صوتی اضافه کنید.", fontSize = 13.sp, color = p.text, lineHeight = 22.sp)
                    } else {
                        val dur = (file.durationMs + 999) / 1000
                        Text(
                            "فایل امروز: ${file.name}", fontSize = 13.5.sp, color = p.text, lineHeight = 23.sp,
                            style = TextStyle(textDirection = TextDirection.Content),
                        )
                        Text("مدت: ${fmtDuration(dur)} + فاصله ${fmtGap(gap)}", fontSize = 13.sp, color = p.text, lineHeight = 22.sp)
                        if (adhanToday != null) {
                            val start = Planner.startSecondsBeforeAdhan(adhanToday, file.durationMs, gap)
                            Text(
                                "شروع پخش: ${fmtSeconds(start)} (اذان ${fmtMinutes(adhanToday)})",
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.gold, lineHeight = 22.sp,
                            )
                        } else {
                            Text("زمان اذان امروز در دسترس نیست.", fontSize = 13.sp, color = p.danger, lineHeight = 22.sp)
                        }
                    }
                }
            } else {
                SettingRow("ساعت شروع ثابت", "هر روز دقیقاً در این ساعت پخش می‌شود") {}
                TimeStepper(
                    minutes = cfg.fixedMinutes,
                    onChange = { m -> if (on) Repo.updateSection(prayer) { it.copy(fixedMinutes = m) } },
                )
            }
        }

        AppCard {
            CardTitle("🔁 حالت پخش")
            Segmented(
                options = listOf("پشت‌سرهم", "تصادفی"),
                selected = if (cfg.mode == PlayMode.SEQUENTIAL) 0 else 1,
                onSelect = { i -> if (on) Repo.updateSection(prayer) { it.copy(mode = if (i == 0) PlayMode.SEQUENTIAL else PlayMode.RANDOM) } },
            )
            Hint(
                if (cfg.mode == PlayMode.SEQUENTIAL) {
                    "بر پایه روز سال شمسی: روز اول فایل ۱، روز دوم فایل ۲، … و پس از آخرین فایل دوباره از اول."
                } else {
                    "هر روز یک فایل به‌صورت تصادفی انتخاب می‌شود (در طول همان روز ثابت می‌ماند)."
                },
            )
        }

        AppCard {
            CardTitle("🎧 فایل‌ها (${cfg.files.size.fa()})")
            AudioList(prayer, cfg.files, todayIndex = Planner.pickFile(prayer, cfg, today)?.let { f -> cfg.files.indexOfFirst { it.uri == f.uri } } ?: -1, reorder = false)
            GhostButton("＋ افزودن فایل", Modifier.fillMaxWidth()) { if (on) pickAudio() }
        }
    }
}

/** Hour and minute steppers (24-hour). */
@Composable
fun TimeStepper(minutes: Int, onChange: (Int) -> Unit) {
    val h = minutes / 60
    val m = minutes % 60
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ساعت", fontSize = 11.sp, color = palette.muted)
            Stepper(
                value = h.fa().padStart(2, '۰'),
                onMinus = { onChange((((h + 23) % 24) * 60) + m) },
                onPlus = { onChange((((h + 1) % 24) * 60) + m) },
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("دقیقه", fontSize = 11.sp, color = palette.muted)
            Stepper(
                value = m.fa().padStart(2, '۰'),
                onMinus = { onChange(h * 60 + (m + 59) % 60) },
                onPlus = { onChange(h * 60 + (m + 1) % 60) },
            )
        }
    }
}

/**
 * File list with the COMPLETE file name (wraps over as many lines as needed). Each item is a small card:
 * name on top, then duration + "امروز" badge on one side and the ▲ ▼ ✕ buttons on the other.
 */
@Composable
fun AudioList(prayer: Prayer, files: List<AudioItem>, todayIndex: Int, reorder: Boolean) {
    val p = palette
    if (files.isEmpty()) {
        Hint("فایلی انتخاب نشده است.", Modifier.padding(bottom = 10.dp))
        return
    }
    files.forEachIndexed { i, f ->
        Column(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(p.surface2).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(p.surface), contentAlignment = Alignment.Center) {
                    Text("🎵", fontSize = 18.sp)
                }
                Text(
                    f.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.text, lineHeight = 22.sp,
                    style = TextStyle(textDirection = TextDirection.Content),
                    modifier = Modifier.weight(1f).padding(top = 1.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(fmtDuration((f.durationMs + 999) / 1000), fontSize = 12.sp, color = p.muted)
                if (i == todayIndex) {
                    Text(
                        "امروز", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.gold).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Box(Modifier.weight(1f))
                if (reorder) {
                    SmallIconButton("▲", enabled = i > 0) { Repo.moveFile(prayer, i, -1) }
                    SmallIconButton("▼", enabled = i < files.lastIndex) { Repo.moveFile(prayer, i, 1) }
                }
                SmallIconButton("✕", danger = true) { Repo.removeFile(prayer, i) }
            }
        }
    }
}

@Composable
fun LibraryScreen() {
    var selected by rememberSaveable { androidx.compose.runtime.mutableStateOf(Prayer.FAJR.key) }
    val prayer = Prayer.fromKey(selected) ?: Prayer.FAJR
    val sections by Repo.sections.collectAsState()
    val cfg = sections[prayer] ?: return
    val pickAudio = rememberAudioPicker(prayer)
    val today = LocalDate.now()

    AppCard {
        CardTitle("🎧 فایل‌های صوتی")
        Hint("فایل‌ها برای بخش انتخاب‌شده استفاده می‌شوند. ترتیب لیست در حالت «پشت‌سرهم» اهمیت دارد.", Modifier.padding(bottom = 10.dp))
        Segmented(
            options = Prayer.entries.map { it.shortTitle },
            selected = prayer.ordinal,
            onSelect = { selected = Prayer.entries[it].key },
        )
        VSpace(12)
        AudioList(
            prayer, cfg.files,
            todayIndex = Planner.pickFile(prayer, cfg, today)?.let { f -> cfg.files.indexOfFirst { it.uri == f.uri } } ?: -1,
            reorder = true,
        )
        PrimaryButton("＋ افزودن از حافظه گوشی", Modifier.fillMaxWidth()) { pickAudio() }
    }
}
