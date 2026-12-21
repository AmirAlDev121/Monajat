package com.amiral.monajat.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amiral.monajat.data.City
import com.amiral.monajat.data.RefreshState
import com.amiral.monajat.data.Repo
import com.amiral.monajat.data.TodaySource
import com.amiral.monajat.domain.AdhanParser
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.fa
import com.amiral.monajat.domain.faDigits
import com.amiral.monajat.domain.fmtGap
import com.amiral.monajat.domain.fmtMinutes
import com.amiral.monajat.scheduler.Scheduler
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private sealed interface Dialog {
    data object None : Dialog
    data class CityEdit(val city: City?) : Dialog
    data class CityDelete(val city: City) : Dialog
    data object Manual : Dialog
}

@Composable
fun SettingsScreen(onAbout: () -> Unit) {
    val p = palette
    val context = LocalContext.current
    val settings by Repo.settings.collectAsState()
    val cities by Repo.cities.collectAsState()
    val cacheIndex by Repo.cacheIndex.collectAsState()
    val refresh by Repo.refresh.collectAsState()
    var dialog by remember { mutableStateOf<Dialog>(Dialog.None) }

    // Permission state is re-read every time the app returns to the foreground.
    var permTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) permTick++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Repo.importJson(uri)
    }

    val today = LocalDate.now()
    val j = Jalali.fromGregorian(today)

    // ---- date ----
    AppCard {
        CardTitle("📅 تاریخ")
        SettingRow("تاریخ امروز", "بر پایه ساعت سیستم — شمسی") {
            Text(Jalali.format(j), fontWeight = FontWeight.Bold, color = p.text, fontSize = 14.sp)
        }
    }

    // ---- cities ----
    AppCard {
        CardTitle("🏙️ شهرها") { Badge("${cities.size.fa()} شهر") }
        Hint(
            "با زدن روی هر شهر، آن را فعال کنید. آدرس می‌تواند شامل {year} باشد یا با / تمام شود؛ سال شمسی خودکار اضافه می‌شود.",
            Modifier.padding(bottom = 10.dp),
        )
        cities.forEach { c ->
            val active = c.id == settings.activeCityId
            val years = cacheIndex.filter { it.cityId == c.id }.sortedByDescending { it.year }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (active) p.goldSoft else p.surface)
                    .border(1.5.dp, if (active) p.gold else p.line, RoundedCornerShape(16.dp))
                    .clickable { Repo.setActiveCity(c.id) }.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.padding(top = 2.dp)) { RadioDot(active) }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.text)
                        if (active) Badge("فعال")
                    }
                    Text(
                        c.urlTemplate, fontSize = 11.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(textDirection = TextDirection.Ltr),
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                    Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (years.isEmpty()) {
                            Chip("بدون داده ذخیره‌شده", danger = true, onSurface = active)
                        } else {
                            years.take(3).forEach { Chip("${it.year.fa()} · ${it.days.fa()} روز", ok = true, onSurface = active) }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallIconButton("✎") { dialog = Dialog.CityEdit(c) }
                    SmallIconButton("🗑", enabled = !active) { dialog = Dialog.CityDelete(c) }
                }
            }
        }
        GhostButton("＋ افزودن شهر", Modifier.fillMaxWidth()) { dialog = Dialog.CityEdit(null) }
    }

    // ---- cache status ----
    val city = cities.firstOrNull { it.id == settings.activeCityId }
    val info = cacheIndex.firstOrNull { it.cityId == settings.activeCityId && it.year == j.year }
    val manual by Repo.manual.collectAsState()
    val source = remember(cacheIndex, manual, settings.activeCityId, j) { Repo.todaySource(settings.activeCityId, j) }
    val loading = refresh is RefreshState.Loading
    AppCard {
        CardTitle("💾 حافظه نهان — ${city?.name ?: ""}")
        when {
            loading -> Text("⟳ در حال دریافت اطلاعات سال ${j.year.fa()}…", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            info != null -> {
                SettingRow("شهر", null) { Text(city?.name ?: "", fontWeight = FontWeight.Bold, color = p.text) }
                SettingRow("سال", null) { Text(j.year.fa(), fontWeight = FontWeight.Bold, color = p.text) }
                SettingRow("روزهای ذخیره‌شده", null) { Badge("${info.days.fa()} روز") }
                SettingRow("آخرین دریافت", if (info.source == "import") "درون‌ریزی دستی" else "از وب") {
                    Text(fmtTime(info.fetchedAt), fontSize = 12.sp, color = p.muted)
                }
                SettingRow("وضعیت", null) { Badge("✓ آفلاین در دسترس") }
                val failed = refresh as? RefreshState.Failed
                if (failed != null && failed.cityId == settings.activeCityId) {
                    Hint("آخرین تلاش برای به‌روزرسانی ناموفق بود: ${failed.message}")
                }
            }
            else -> {
                val failed = refresh as? RefreshState.Failed
                WarnBox(
                    (if (failed != null && failed.cityId == settings.activeCityId) "${failed.message} و " else "هنوز ") +
                        "داده‌ای برای «${city?.name ?: ""}» در سال ${j.year.fa()} ذخیره نشده است. می‌توانید دوباره تلاش کنید، زمان‌های امروز را دستی وارد کنید یا فایل JSON درون‌ریزی کنید.",
                )
            }
        }
        SettingRow(
            "زمان‌های امروز",
            when (source) {
                TodaySource.MANUAL -> "دستی وارد شده؛ فقط برای امروز معتبر است"
                TodaySource.CACHE -> "از تقویم ذخیره‌شده سال"
                TodaySource.NONE -> "موجود نیست"
            },
        ) {
            when (source) {
                TodaySource.MANUAL -> Badge("✓ دستی")
                TodaySource.CACHE -> Badge("✓ آماده")
                TodaySource.NONE -> Badge("! ناموجود", danger = true)
            }
        }
        if (source == TodaySource.MANUAL) {
            VSpace(8)
            GhostButton("حذف ورود دستی امروز", Modifier.fillMaxWidth(), danger = true) { Repo.clearManualToday() }
        }
        VSpace(10)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("⟳ به‌روزرسانی", Modifier.weight(1f), enabled = !loading) { Repo.refreshActive(force = true) }
            GhostButton("درون‌ریزی JSON", Modifier.weight(1f)) { importLauncher.launch(arrayOf("*/*")) }
        }
        VSpace(8)
        GhostButton("ورود دستی زمان‌های امروز", Modifier.fillMaxWidth()) { dialog = Dialog.Manual }
        Hint("قالب JSON: {\"year\":${j.year}, \"days\":[{\"m\":1,\"d\":1,\"fajr\":248,\"dhuhr\":691,\"maghrib\":1073}, …]} — زمان‌ها بر حسب دقیقه از نیمه‌شب.")
    }

    // ---- general ----
    AppCard {
        CardTitle("⚙️ عمومی")
        SettingRow("فاصله پیش‌فرض", "بین پایان مناجات و اذان") {
            Stepper(
                value = fmtGap(settings.defaultGapSec),
                onMinus = { Repo.setDefaultGap(settings.defaultGapSec - 30) },
                onPlus = { Repo.setDefaultGap(settings.defaultGapSec + 30) },
            )
        }
        SettingRow("تم تیره", if (settings.darkTheme == null) "طبق تنظیم سیستم" else null) {
            GoldSwitch(settings.darkTheme ?: p.isDark) { Repo.setDarkTheme(it) }
        }
        if (settings.darkTheme != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                TextButton(onClick = { Repo.setDarkTheme(null) }) { Text("پیروی از سیستم", color = p.gold, fontSize = 12.sp) }
            }
        }
        SettingRow("زبان", null) { Badge("فارسی") }
    }

    // ---- permissions ----
    @Suppress("UNUSED_VARIABLE") val tick = permTick
    val notifGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val exactOk = Scheduler.canScheduleExact(context)
    val batteryOk = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    AppCard {
        CardTitle("🔔 مجوزها")
        SettingRow("اعلان‌ها", "لازم برای نمایش پخش در پس‌زمینه") {
            if (notifGranted) Badge("✓ داده شد") else PrimaryButton("اجازه") {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        SettingRow("آلارم دقیق", "برای شروع پخش دقیق در زمان تعیین‌شده") {
            if (exactOk) Badge("✓ داده شد") else PrimaryButton("اجازه") {
                if (Build.VERSION.SDK_INT >= 31) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                        )
                    }
                }
            }
        }
        SettingRow("بهینه‌سازی باتری", "برای اطمینان، برنامه را مستثنی کنید") {
            if (batteryOk) Badge("✓ مستثنی") else PrimaryButton("تنظیم") {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    .onFailure { Toast.makeText(context, "تنظیمات باتری باز نشد", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    GhostButton("درباره برنامه ←", Modifier.fillMaxWidth(), onClick = onAbout)
    VSpace(8)

    // ---- dialogs ----
    when (val d = dialog) {
        is Dialog.CityEdit -> CityDialog(d.city, onDismiss = { dialog = Dialog.None })
        is Dialog.CityDelete -> AlertDialog(
            onDismissRequest = { dialog = Dialog.None },
            title = { Text("حذف «${d.city.name}»؟") },
            text = { Text("داده‌های ذخیره‌شده این شهر هم پاک می‌شود.") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteCity(d.city.id)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                    dialog = Dialog.None
                }) { Text("حذف", color = p.danger) }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.None }) { Text("انصراف") } },
        )
        Dialog.Manual -> ManualDialog(onDismiss = { dialog = Dialog.None })
        Dialog.None -> Unit
    }
}

@Composable
private fun CityDialog(city: City?, onDismiss: () -> Unit) {
    val p = palette
    var name by remember { mutableStateOf(city?.name ?: "") }
    var url by remember { mutableStateOf(city?.urlTemplate ?: "https://irangaah.ir/azan/") }
    var error by remember { mutableStateOf<String?>(null) }
    val year = Jalali.fromGregorian(LocalDate.now()).year

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (city == null) "افزودن شهر" else "ویرایش شهر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null },
                    label = { Text("نام شهر") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it; error = null },
                    label = { Text("آدرس صفحه اذان") }, singleLine = false, modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(textDirection = TextDirection.Ltr, fontSize = 13.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (url.isNotBlank()) {
                    Text(
                        "ذخیره می‌شود: " + com.amiral.monajat.data.normalizeCityTemplate(url) + "\n" +
                            "آدرس نهایی برای ${year.fa()}:\n" + com.amiral.monajat.data.buildCityUrl(url, year) + "\n" +
                            "آدرس نهایی برای ${(year + 1).fa()}:\n" + com.amiral.monajat.data.buildCityUrl(url, year + 1),
                        fontSize = 11.sp, color = p.muted, lineHeight = 18.sp,
                        style = TextStyle(textDirection = TextDirection.Ltr),
                    )
                }
                Text("هر شکلی قبول است: {year}، آدرس پایه (با / یا بدون آن) یا آدرسی که سال دارد؛ سال هیچ‌وقت دوبار اضافه نمی‌شود.", fontSize = 11.sp, color = p.muted)
                error?.let { Text(it, color = p.danger, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val err = if (city == null) Repo.addCity(name, url) else Repo.editCity(city.id, name, url)
                if (err == null) onDismiss() else error = err
            }) { Text("ذخیره", color = p.gold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

@Composable
private fun ManualDialog(onDismiss: () -> Unit) {
    val p = palette
    var fajr by remember { mutableStateOf("") }
    var dhuhr by remember { mutableStateOf("") }
    var maghrib by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val j = Jalali.fromGregorian(LocalDate.now())

    @Composable
    fun field(label: String, value: String, set: (String) -> Unit) {
        OutlinedTextField(
            value = value, onValueChange = { set(it); error = null }, label = { Text(label) },
            placeholder = { Text("05:37") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(textDirection = TextDirection.Ltr),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ورود دستی زمان‌های امروز") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${Jalali.format(j)} — قالب ساعت: HH:MM", fontSize = 12.sp, color = p.muted)
                field("اذان صبح", fajr) { fajr = it }
                field("اذان ظهر", dhuhr) { dhuhr = it }
                field("اذان مغرب", maghrib) { maghrib = it }
                error?.let { Text(it, color = p.danger, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val f = AdhanParser.toMinutes(fajr)
                val d = AdhanParser.toMinutes(dhuhr)
                val m = AdhanParser.toMinutes(maghrib)
                when {
                    f == null || d == null || m == null -> error = "ساعت‌ها را به‌صورت HH:MM وارد کنید."
                    !(f < d && d < m) -> error = "ترتیب زمان‌ها باید صبح، ظهر، مغرب باشد."
                    else -> {
                        Repo.saveManualToday(f, d, m)
                        onDismiss()
                    }
                }
            }) { Text("ذخیره", color = p.gold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

private fun fmtTime(millis: Long): String {
    val j = Jalali.fromGregorian(java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
    val t = SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))
    return "${j.year.fa()}/${j.month.fa()}/${j.day.fa()} ${t.faDigits()}"
}
