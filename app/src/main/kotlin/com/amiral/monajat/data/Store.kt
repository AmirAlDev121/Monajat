package com.amiral.monajat.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** JSON <-> model conversion. Kept free of Android classes (except org.json) so it is easy to test. */
object Codec {

    fun audioToJson(a: AudioItem) = JSONObject()
        .put("uri", a.uri).put("name", a.name).put("durationMs", a.durationMs)

    fun audioFromJson(o: JSONObject) = AudioItem(
        uri = o.getString("uri"),
        name = o.optString("name", "audio"),
        durationMs = o.optLong("durationMs", 0L),
    )

    fun sectionToJson(c: SectionConfig): JSONObject {
        val o = JSONObject()
            .put("enabled", c.enabled)
            .put("beforeAdhan", c.beforeAdhan)
            .put("fixedMinutes", c.fixedMinutes)
            .put("mode", c.mode.name)
        if (c.gapSec != null) o.put("gapSec", c.gapSec)
        val arr = JSONArray()
        c.files.forEach { arr.put(audioToJson(it)) }
        o.put("files", arr)
        return o
    }

    fun sectionFromJson(o: JSONObject): SectionConfig {
        val files = ArrayList<AudioItem>()
        val arr = o.optJSONArray("files")
        if (arr != null) for (i in 0 until arr.length()) {
            runCatching { files.add(audioFromJson(arr.getJSONObject(i))) }
        }
        return SectionConfig(
            enabled = o.optBoolean("enabled", true),
            beforeAdhan = o.optBoolean("beforeAdhan", true),
            gapSec = if (o.has("gapSec")) o.getInt("gapSec") else null,
            fixedMinutes = o.optInt("fixedMinutes", 300),
            mode = runCatching { PlayMode.valueOf(o.optString("mode", "SEQUENTIAL")) }.getOrDefault(PlayMode.SEQUENTIAL),
            files = files,
        )
    }

    fun cityToJson(c: City) = JSONObject().put("id", c.id).put("name", c.name).put("url", c.urlTemplate)

    fun cityFromJson(o: JSONObject) = City(o.getString("id"), o.getString("name"), o.getString("url"))

    fun dayToJson(d: DayTimes) = JSONObject()
        .put("m", d.month).put("d", d.day)
        .put("fajr", d.fajr).put("sunrise", d.sunrise)
        .put("dhuhr", d.dhuhr).put("sunset", d.sunset).put("maghrib", d.maghrib)

    fun dayFromJson(o: JSONObject) = DayTimes(
        month = o.getInt("m"),
        day = o.getInt("d"),
        fajr = o.getInt("fajr"),
        sunrise = o.optInt("sunrise", -1),
        dhuhr = o.getInt("dhuhr"),
        sunset = o.optInt("sunset", -1),
        maghrib = o.getInt("maghrib"),
    )

    /**
     * Cache / import file format (also what "import JSON" expects):
     * { "cityId": "zabol", "year": 1405, "fetchedAt": 1700000000000, "source": "web",
     *   "days": [ {"m":1,"d":1,"fajr":248,"sunrise":327,"dhuhr":691,"sunset":1056,"maghrib":1073}, ... ] }
     * Times are minutes after midnight; sunrise/sunset may be omitted or -1.
     */
    fun yearToJson(y: YearData): JSONObject {
        val arr = JSONArray()
        y.days.forEach { arr.put(dayToJson(it)) }
        return JSONObject()
            .put("cityId", y.cityId).put("year", y.year)
            .put("fetchedAt", y.fetchedAt).put("source", y.source)
            .put("days", arr)
    }

    fun yearFromJson(o: JSONObject, fallbackCityId: String): YearData {
        val arr = o.getJSONArray("days")
        val days = ArrayList<DayTimes>(arr.length())
        for (i in 0 until arr.length()) days.add(dayFromJson(arr.getJSONObject(i)))
        return YearData(
            cityId = o.optString("cityId", fallbackCityId).ifBlank { fallbackCityId },
            year = o.getInt("year"),
            fetchedAt = o.optLong("fetchedAt", System.currentTimeMillis()),
            source = o.optString("source", "import"),
            days = days,
        )
    }
}

/** SharedPreferences-backed settings + file-backed year cache. */
class Store(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("monajat", Context.MODE_PRIVATE)
    private val cacheDir: File = File(context.filesDir, "adhan").apply { mkdirs() }

    // ---------- settings ----------

    fun loadSettings(): AppSettings = AppSettings(
        defaultGapSec = prefs.getInt("defaultGapSec", 60),
        darkTheme = if (prefs.contains("darkTheme")) prefs.getBoolean("darkTheme", false) else null,
        activeCityId = prefs.getString("activeCityId", City.DEFAULT_ID) ?: City.DEFAULT_ID,
        volumePercent = prefs.getInt("volumePercent", 100).coerceIn(0, 100),
        useAlarmStream = prefs.getBoolean("useAlarmStream", true),
    )

    fun saveSettings(s: AppSettings) {
        prefs.edit().apply {
            putInt("defaultGapSec", s.defaultGapSec)
            if (s.darkTheme == null) remove("darkTheme") else putBoolean("darkTheme", s.darkTheme)
            putString("activeCityId", s.activeCityId)
            putInt("volumePercent", s.volumePercent.coerceIn(0, 100))
            putBoolean("useAlarmStream", s.useAlarmStream)
        }.apply()
    }

    // ---------- sections ----------

    fun loadSections(): Map<Prayer, SectionConfig> {
        val defaults = mapOf(
            Prayer.FAJR to SectionConfig(fixedMinutes = 4 * 60 + 45),
            Prayer.DHUHR to SectionConfig(fixedMinutes = 11 * 60),
            Prayer.MAGHRIB to SectionConfig(enabled = false, beforeAdhan = false, fixedMinutes = 16 * 60 + 30),
        )
        val raw = prefs.getString("sections", null) ?: return defaults
        return runCatching {
            val root = JSONObject(raw)
            Prayer.entries.associateWith { p ->
                if (root.has(p.key)) Codec.sectionFromJson(root.getJSONObject(p.key)) else defaults.getValue(p)
            }
        }.getOrDefault(defaults)
    }

    fun saveSections(map: Map<Prayer, SectionConfig>) {
        val root = JSONObject()
        map.forEach { (p, c) -> root.put(p.key, Codec.sectionToJson(c)) }
        prefs.edit().putString("sections", root.toString()).apply()
    }

    // ---------- cities ----------

    fun loadCities(): List<City> {
        val raw = prefs.getString("cities", null) ?: return listOf(City.DEFAULT)
        return runCatching {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).map { Codec.cityFromJson(arr.getJSONObject(it)) }
            // Migrate older spellings (e.g. ".../zabol/1405") to the clean "{year}" form.
            val clean = list.map { it.copy(urlTemplate = normalizeCityTemplate(it.urlTemplate)) }
            if (clean != list) saveCities(clean)
            clean.ifEmpty { listOf(City.DEFAULT) }
        }.getOrDefault(listOf(City.DEFAULT))
    }

    fun saveCities(cities: List<City>) {
        val arr = JSONArray()
        cities.forEach { arr.put(Codec.cityToJson(it)) }
        prefs.edit().putString("cities", arr.toString()).apply()
    }

    // ---------- manual entries (offline fallback) ----------

    /** key = "cityId|jy|jm|jd" */
    fun loadManual(): Map<String, DayTimes> {
        val raw = prefs.getString("manual", null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { Codec.dayFromJson(o.getJSONObject(it)) }
        }.getOrDefault(emptyMap())
    }

    fun saveManual(map: Map<String, DayTimes>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, Codec.dayToJson(v)) }
        prefs.edit().putString("manual", o.toString()).apply()
    }

    // ---------- alarm-stream volume backup (restored after playback, even after a crash) ----------

    /** The user's own alarm volume index saved before the app raised it for playback, or null. */
    fun alarmVolumeBackup(): Int? = if (prefs.contains("alarmVolumeBackup")) prefs.getInt("alarmVolumeBackup", 0) else null

    fun setAlarmVolumeBackup(index: Int?) {
        prefs.edit().apply { if (index == null) remove("alarmVolumeBackup") else putInt("alarmVolumeBackup", index) }.commit()
    }

    // ---------- last played (prevents double playback) ----------

    fun lastPlayedEpochDay(p: Prayer): Long? =
        if (prefs.contains("played_${p.key}")) prefs.getLong("played_${p.key}", 0L) else null

    fun setLastPlayedEpochDay(p: Prayer, epochDay: Long) {
        prefs.edit().putLong("played_${p.key}", epochDay).commit()
    }

    // ---------- year cache files ----------

    private fun yearFile(cityId: String, year: Int) = File(cacheDir, "${safeId(cityId)}_$year.json")

    private fun safeId(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    @Synchronized
    fun saveYear(y: YearData) {
        val f = yearFile(y.cityId, y.year)
        val tmp = File(cacheDir, f.name + ".tmp")
        tmp.writeText(Codec.yearToJson(y).toString(), Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }

    @Synchronized
    fun loadYear(cityId: String, year: Int): YearData? {
        val f = yearFile(cityId, year)
        if (!f.exists()) return null
        return runCatching { Codec.yearFromJson(JSONObject(f.readText(Charsets.UTF_8)), cityId) }.getOrNull()
    }

    @Synchronized
    fun listYears(cityId: String): List<Int> {
        val prefix = safeId(cityId) + "_"
        return cacheDir.listFiles()
            ?.filter { it.name.startsWith(prefix) && it.name.endsWith(".json") }
            ?.mapNotNull { it.name.removePrefix(prefix).removeSuffix(".json").toIntOrNull() }
            ?.sortedDescending()
            ?: emptyList()
    }

    @Synchronized
    fun deleteCity(cityId: String) {
        listYears(cityId).forEach { yearFile(cityId, it).delete() }
    }
}
