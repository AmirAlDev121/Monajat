package com.amiral.monajat.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.amiral.monajat.domain.AdhanParser
import com.amiral.monajat.domain.JDate
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.Plan
import com.amiral.monajat.domain.fa
import com.amiral.monajat.scheduler.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** [detail] is a multi-line technical diagnostic (URL, HTTP status, headers, first characters of the body). */
class FetchException(message: String, val detail: String? = null) : Exception(message)

/**
 * Single source of truth for settings, cities, sections and the adhan cache.
 * Initialised from Application.onCreate (and defensively from receivers/services).
 */
object Repo {

    private lateinit var appContext: Context
    private lateinit var store: Store

    @Volatile
    private var ready = false

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sections = MutableStateFlow<Map<Prayer, SectionConfig>>(emptyMap())
    val sections: StateFlow<Map<Prayer, SectionConfig>> = _sections.asStateFlow()

    private val _cities = MutableStateFlow<List<City>>(emptyList())
    val cities: StateFlow<List<City>> = _cities.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _cacheIndex = MutableStateFlow<List<YearInfo>>(emptyList())
    val cacheIndex: StateFlow<List<YearInfo>> = _cacheIndex.asStateFlow()

    private val _refresh = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refresh: StateFlow<RefreshState> = _refresh.asStateFlow()

    private val _manual = MutableStateFlow<Map<String, DayTimes>>(emptyMap())
    val manual: StateFlow<Map<String, DayTimes>> = _manual.asStateFlow()

    private val _upcoming = MutableStateFlow<List<Plan>>(emptyList())
    val upcoming: StateFlow<List<Plan>> = _upcoming.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val memCache = HashMap<String, YearData>()
    private val lastAttempt = ConcurrentHashMap<String, Long>()

    // ------------------------------------------------------------------ init

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            appContext = context.applicationContext
            store = Store(appContext)
            val cities = store.loadCities()
            var settings = store.loadSettings()
            if (cities.none { it.id == settings.activeCityId }) {
                settings = settings.copy(activeCityId = cities.first().id)
                store.saveSettings(settings)
            }
            _cities.value = cities
            _settings.value = settings
            _sections.value = store.loadSections()
            _manual.value = store.loadManual()
            ready = true
        }
        scope.launch { rebuildCacheIndex() }
    }

    private fun message(text: String) {
        _messages.tryEmit(text)
    }

    fun activeCity(): City {
        val s = _settings.value
        val list = _cities.value
        return list.firstOrNull { it.id == s.activeCityId } ?: list.first()
    }

    // ------------------------------------------------------------------ lookups

    private fun yearData(cityId: String, year: Int): YearData? {
        val key = "$cityId|$year"
        return synchronized(memCache) {
            memCache[key] ?: store.loadYear(cityId, year)?.also { memCache[key] = it }
        }
    }

    /** Adhan times for a Jalali date: manual entry first, then the cached year. */
    fun timesFor(cityId: String, j: JDate): DayTimes? {
        _manual.value["$cityId|${j.year}|${j.month}|${j.day}"]?.let { return it }
        val y = yearData(cityId, j.year) ?: return null
        return y.days.firstOrNull { it.month == j.month && it.day == j.day }
    }

    /**
     * Single definition of "do we have today's adhan times, and from where". Both the Today and the Settings
     * screens use this so they can never disagree. Manual entries win over the cached year (explicit override).
     */
    fun todaySource(cityId: String, j: JDate): TodaySource {
        if (_manual.value.containsKey("$cityId|${j.year}|${j.month}|${j.day}")) return TodaySource.MANUAL
        val y = yearData(cityId, j.year) ?: return TodaySource.NONE
        return if (y.days.any { it.month == j.month && it.day == j.day }) TodaySource.CACHE else TodaySource.NONE
    }

    fun clearManualToday() {
        val j = Jalali.fromGregorian(LocalDate.now())
        val key = "${activeCity().id}|${j.year}|${j.month}|${j.day}"
        _manual.update { it - key }
        scope.launch {
            store.saveManual(_manual.value)
            Scheduler.rescheduleAll(appContext)
        }
        message("ورود دستی امروز حذف شد")
    }

    fun timesForDate(date: LocalDate): DayTimes? = timesFor(_settings.value.activeCityId, Jalali.fromGregorian(date))

    fun lastPlayed(p: Prayer): Long? = store.lastPlayedEpochDay(p)

    fun markPlayed(p: Prayer, epochDay: Long) = store.setLastPlayedEpochDay(p, epochDay)

    fun publishUpcoming(plans: List<Plan>) {
        _upcoming.value = plans
    }

    // ------------------------------------------------------------------ sections / audio

    fun updateSection(p: Prayer, change: (SectionConfig) -> SectionConfig) {
        _sections.update { cur -> cur + (p to change(cur.getValue(p))) }
        persistSectionsAndReschedule()
    }

    private fun persistSectionsAndReschedule() {
        scope.launch {
            store.saveSections(_sections.value)
            Scheduler.rescheduleAll(appContext)
        }
    }

    fun addFiles(p: Prayer, uris: List<Uri>) {
        scope.launch {
            val added = ArrayList<AudioItem>()
            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val name = queryName(uri) ?: uri.lastPathSegment ?: "audio"
                val dur = readDuration(uri)
                if (dur <= 0L) {
                    message("خواندن مدت فایل «$name» ممکن نشد")
                    continue
                }
                added.add(AudioItem(uri.toString(), name, dur))
            }
            if (added.isNotEmpty()) {
                updateSection(p) { cfg ->
                    val existing = cfg.files.map { it.uri }.toSet()
                    cfg.copy(files = cfg.files + added.filter { it.uri !in existing })
                }
            }
        }
    }

    fun removeFile(p: Prayer, index: Int) = updateSection(p) { cfg ->
        if (index in cfg.files.indices) cfg.copy(files = cfg.files.filterIndexed { i, _ -> i != index }) else cfg
    }

    fun moveFile(p: Prayer, index: Int, delta: Int) = updateSection(p) { cfg ->
        val to = index + delta
        if (index !in cfg.files.indices || to !in cfg.files.indices) {
            cfg
        } else {
            val list = cfg.files.toMutableList()
            val item = list.removeAt(index)
            list.add(to, item)
            cfg.copy(files = list)
        }
    }

    private fun queryName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun readDuration(uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(appContext, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            runCatching { r.release() }
        }
    }

    // ------------------------------------------------------------------ settings

    fun setDefaultGap(sec: Int) {
        _settings.update { it.copy(defaultGapSec = sec.coerceIn(0, 600)) }
        scope.launch {
            store.saveSettings(_settings.value)
            Scheduler.rescheduleAll(appContext)
        }
    }

    fun setVolume(percent: Int) {
        _settings.update { it.copy(volumePercent = percent.coerceIn(0, 100)) }
        scope.launch { store.saveSettings(_settings.value) }
    }

    fun setUseAlarmStream(on: Boolean) {
        _settings.update { it.copy(useAlarmStream = on) }
        scope.launch { store.saveSettings(_settings.value) }
    }

    fun alarmVolumeBackup(): Int? = store.alarmVolumeBackup()

    fun setAlarmVolumeBackup(index: Int?) = store.setAlarmVolumeBackup(index)

    fun setDarkTheme(dark: Boolean?) {
        _settings.update { it.copy(darkTheme = dark) }
        scope.launch { store.saveSettings(_settings.value) }
    }

    // ------------------------------------------------------------------ cities

    /** Returns an error message, or null on success. */
    fun addCity(name: String, url: String): String? {
        validateCity(name, url, null)?.let { return it }
        val id = "c" + System.currentTimeMillis().toString(36)
        _cities.update { it + City(id, name.trim(), normalizeCityTemplate(url)) }
        scope.launch { store.saveCities(_cities.value); rebuildCacheIndex() }
        return null
    }

    fun editCity(id: String, name: String, url: String): String? {
        validateCity(name, url, id)?.let { return it }
        val old = _cities.value.firstOrNull { it.id == id } ?: return "شهر پیدا نشد"
        val clean = normalizeCityTemplate(url)
        val urlChanged = normalizeCityTemplate(old.urlTemplate) != clean
        _cities.update { list -> list.map { if (it.id == id) it.copy(name = name.trim(), urlTemplate = clean) else it } }
        scope.launch {
            store.saveCities(_cities.value)
            if (urlChanged) {
                // Data from a different address must not be mixed with the new one.
                store.deleteCity(id)
                synchronized(memCache) { memCache.keys.removeAll { it.startsWith("$id|") } }
                rebuildCacheIndex()
                if (id == _settings.value.activeCityId) ensureData(force = true)
            }
        }
        return null
    }

    private fun validateCity(name: String, url: String, editingId: String?): String? {
        if (name.isBlank()) return "نام شهر را وارد کنید."
        if (!isValidCityUrl(url)) return "آدرس باید با http:// یا https:// شروع شود."
        if (_cities.value.any { it.id != editingId && it.name.trim() == name.trim() }) {
            return "شهری با این نام قبلاً ثبت شده است."
        }
        return null
    }

    /** Returns an error message, or null on success. The active city (and the last city) cannot be deleted. */
    fun deleteCity(id: String): String? {
        if (id == _settings.value.activeCityId) return "ابتدا شهر دیگری را فعال کنید"
        if (_cities.value.size <= 1) return "حداقل یک شهر لازم است"
        _cities.update { list -> list.filter { it.id != id } }
        scope.launch {
            store.saveCities(_cities.value)
            store.deleteCity(id)
            synchronized(memCache) { memCache.keys.removeAll { it.startsWith("$id|") } }
            rebuildCacheIndex()
        }
        return null
    }

    fun setActiveCity(id: String) {
        if (_cities.value.none { it.id == id } || _settings.value.activeCityId == id) return
        _settings.update { it.copy(activeCityId = id) }
        scope.launch {
            store.saveSettings(_settings.value)
            _refresh.value = RefreshState.Idle
            Scheduler.rescheduleAll(appContext) // uses the new city's cache immediately, if any
            ensureData(force = false)
        }
    }

    // ------------------------------------------------------------------ fetch / cache

    fun refreshActive(force: Boolean) {
        scope.launch { ensureData(force) }
    }

    /**
     * Makes sure the active city has data for the current Jalali year (and, near the end of the year,
     * for the next one). Old years stay cached. Safe to call from any thread.
     */
    suspend fun ensureData(force: Boolean = false) {
        val city = activeCity()
        val j = Jalali.fromGregorian(LocalDate.now())
        ensureYear(city, j.year, force, userVisible = true)
        if (j.month == 12 && j.day >= 10) ensureYear(city, j.year + 1, force = false, userVisible = false)
        Scheduler.rescheduleAll(appContext)
    }

    private suspend fun ensureYear(city: City, year: Int, force: Boolean, userVisible: Boolean): Boolean {
        val key = "${city.id}|$year"
        val existing = yearData(city.id, year)
        if (!force && existing != null && existing.days.size >= 300) return true
        val now = System.currentTimeMillis()
        if (!force && now - (lastAttempt[key] ?: 0L) < 30 * 60 * 1000L) return existing != null
        lastAttempt[key] = now

        if (userVisible) _refresh.value = RefreshState.Loading(city.id, year)
        return try {
            val data = withContext(Dispatchers.IO) { fetchYear(city, year) }
            store.saveYear(data)
            synchronized(memCache) { memCache[key] = data }
            rebuildCacheIndex()
            if (userVisible) {
                _refresh.value = RefreshState.Idle
                message("تقویم کامل سال ${year.fa()} برای «${city.name}» ذخیره شد")
            }
            true
        } catch (e: Exception) {
            if (userVisible) _refresh.value = RefreshState.Failed(
                city.id, year, friendlyError(e),
                (e as? FetchException)?.detail ?: (e.javaClass.simpleName + ": " + (e.message ?: "")),
            )
            false
        }
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is FetchException -> e.message ?: "خطا"
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException -> "اتصال به سایت برقرار نشد"
        is java.io.IOException -> "خطا در دریافت اطلاعات از سایت"
        else -> e.message ?: "خطای نامشخص"
    }

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private fun collapse(s: String, max: Int): String = s.replace(Regex("\\s+"), " ").trim().take(max)

    private fun sniffCharset(headerValue: String?, head: ByteArray): java.nio.charset.Charset {
        val fromHeader = Regex("charset=\"?([\\w-]+)", RegexOption.IGNORE_CASE).find(headerValue ?: "")?.groupValues?.get(1)
        val fromMeta = Regex("charset=\"?([\\w-]+)", RegexOption.IGNORE_CASE)
            .find(String(head, 0, minOf(head.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)
        for (name in listOf(fromHeader, fromMeta)) {
            if (name != null) runCatching { java.nio.charset.Charset.forName(name) }.getOrNull()?.let { return it }
        }
        return Charsets.UTF_8
    }

    /**
     * Downloads and parses the page for [year]. Any failure carries a [FetchException.detail] with the exact URL,
     * HTTP status, content type and the first 200 characters of the response so the cause (network / HTTP status /
     * parser) can be told apart from the Settings screen.
     */
    private fun fetchYear(city: City, year: Int): YearData {
        val startUrl = city.urlFor(year)
        val diag = StringBuilder("درخواست: $startUrl")
        try {
            var url = URL(startUrl)
            var body: ByteArray? = null
            var contentType: String? = null
            for (hop in 0..5) {
                val conn = url.openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 30_000
                    conn.requestMethod = "GET"
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("User-Agent", BROWSER_UA)
                    conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    conn.setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.7")
                    val code = conn.responseCode
                    diag.append("\nHTTP $code ${conn.responseMessage ?: ""} ← ${url}")
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val loc = conn.getHeaderField("Location") ?: throw FetchException("تغییر مسیر نامعتبر از سایت", diag.toString())
                        diag.append("\nتغییر مسیر به: $loc")
                        url = URL(url, loc)
                        continue
                    }
                    contentType = conn.contentType
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                    diag.append("\nContent-Type: ${contentType ?: "-"} | ${bytes.size} بایت")
                    if (code !in 200..299) {
                        val head = collapse(String(bytes, sniffCharset(contentType, bytes)), 200)
                        diag.append("\nشروع پاسخ: $head")
                        throw FetchException("پاسخ سایت: HTTP $code", diag.toString())
                    }
                    body = bytes
                    break
                } finally {
                    conn.disconnect()
                }
            }
            val bytes = body ?: throw FetchException("تعداد تغییر مسیرها زیاد بود", diag.toString())
            val page = String(bytes, sniffCharset(contentType, bytes))
            val days = AdhanParser.parse(page)
            diag.append("\nروزهای شناخته‌شده: ${days.size}")
            if (days.size < 28) {
                diag.append("\nشروع پاسخ: ${collapse(page, 200)}")
                throw FetchException("ساختار صفحه قابل تشخیص نبود (${days.size} روز پیدا شد)", diag.toString())
            }
            return YearData(city.id, year, System.currentTimeMillis(), "web", days)
        } catch (e: FetchException) {
            throw e
        } catch (e: java.io.IOException) {
            diag.append("\n${e.javaClass.simpleName}: ${e.message ?: ""}")
            throw FetchException(friendlyError(e), diag.toString())
        }
    }

    private fun rebuildCacheIndex() {
        val list = ArrayList<YearInfo>()
        for (c in _cities.value) {
            for (y in store.listYears(c.id)) {
                val d = yearData(c.id, y) ?: continue
                list.add(YearInfo(c.id, y, d.days.size, d.fetchedAt, d.source))
            }
        }
        _cacheIndex.value = list
    }

    // ------------------------------------------------------------------ offline fallback

    /** Imports a JSON file in the cache format into the active city. */
    fun importJson(uri: Uri) {
        scope.launch {
            try {
                val text = appContext.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                    ?: throw FetchException("فایل خوانده نشد")
                val city = activeCity()
                val parsed = Codec.yearFromJson(JSONObject(text), city.id)
                val valid = parsed.days.filter {
                    it.month in 1..12 && it.day in 1..31 &&
                        it.fajr in 0..1439 && it.dhuhr in 0..1439 && it.maghrib in 0..1439
                }
                if (valid.isEmpty()) throw FetchException("فایل هیچ روز معتبری ندارد")
                val data = parsed.copy(cityId = city.id, source = "import", fetchedAt = System.currentTimeMillis(), days = valid)
                store.saveYear(data)
                synchronized(memCache) { memCache["${city.id}|${data.year}"] = data }
                rebuildCacheIndex()
                message("${valid.size} روز برای «${city.name}» درون‌ریزی شد")
                Scheduler.rescheduleAll(appContext)
            } catch (e: Exception) {
                message("درون‌ریزی ناموفق: " + (e.message ?: "فایل نامعتبر"))
            }
        }
    }

    fun saveManualToday(fajrMin: Int, dhuhrMin: Int, maghribMin: Int) {
        val city = activeCity()
        val j = Jalali.fromGregorian(LocalDate.now())
        val key = "${city.id}|${j.year}|${j.month}|${j.day}"
        _manual.update { it + (key to DayTimes(j.month, j.day, fajrMin, -1, dhuhrMin, -1, maghribMin)) }
        scope.launch {
            store.saveManual(_manual.value)
            Scheduler.rescheduleAll(appContext)
        }
        message("زمان‌های امروز ذخیره شد")
    }

    fun hasManualToday(): Boolean {
        val j = Jalali.fromGregorian(LocalDate.now())
        return _manual.value.containsKey("${activeCity().id}|${j.year}|${j.month}|${j.day}")
    }
}
