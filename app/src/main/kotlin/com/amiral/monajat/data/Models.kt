package com.amiral.monajat.data

import com.amiral.monajat.domain.asciiDigits

/** The three prayer sections of the app. */
enum class Prayer(
    val key: String,
    val title: String,
    val shortTitle: String,
    val adhanTitle: String,
    val emoji: String,
) {
    FAJR("fajr", "نماز صبح", "صبح", "اذان صبح", "🌅"),
    DHUHR("dhuhr", "نماز ظهر و عصر", "ظهر", "اذان ظهر", "☀️"),
    MAGHRIB("maghrib", "نماز مغرب و عشا", "مغرب", "اذان مغرب", "🌇");

    companion object {
        fun fromKey(key: String?): Prayer? = entries.firstOrNull { it.key == key }
    }
}

enum class PlayMode { SEQUENTIAL, RANDOM }

/** One audio file picked by the user (via the Storage Access Framework). */
data class AudioItem(
    val uri: String,
    val name: String,
    val durationMs: Long,
)

/**
 * Per-section configuration.
 *
 * @param gapSec null means "use the global default gap".
 * @param fixedMinutes fixed start time (minutes after midnight) used when [beforeAdhan] is false.
 */
data class SectionConfig(
    val enabled: Boolean = true,
    val beforeAdhan: Boolean = true,
    val gapSec: Int? = null,
    val fixedMinutes: Int = 5 * 60,
    val mode: PlayMode = PlayMode.SEQUENTIAL,
    val files: List<AudioItem> = emptyList(),
)

/** A city whose adhan page can be fetched. [urlTemplate] may contain {year}. */
data class City(
    val id: String,
    val name: String,
    val urlTemplate: String,
) {
    /** Resolves the page URL for a Jalali [year]. Handles `{year}` templates and bases ending in `/`. */
    fun urlFor(year: Int): String = buildCityUrl(urlTemplate, year)

    companion object {
        const val DEFAULT_ID = "zabol"
        val DEFAULT = City(DEFAULT_ID, "زابل", "https://irangaah.ir/azan/zabol/{year}")
    }
}

private val YEAR_PLACEHOLDER = Regex("\\{year\\}", RegexOption.IGNORE_CASE)
private val JALALI_YEAR_SEGMENT = Regex("^1[34]\\d{2}$")

/**
 * Turns any accepted spelling of a city address into the clean stored form that contains `{year}`:
 *  - `https://irangaah.ir/azan/zabol/{year}`  -> unchanged
 *  - `https://irangaah.ir/azan/zabol/`        -> `https://irangaah.ir/azan/zabol/{year}`
 *  - `https://irangaah.ir/azan/zabol`         -> `https://irangaah.ir/azan/zabol/{year}`
 *  - `https://irangaah.ir/azan/zabol/1405`    -> `https://irangaah.ir/azan/zabol/{year}` (trailing Jalali year 1300-1499 is replaced, never appended)
 * Persian digits are accepted, a query string / fragment is kept after the year, and an already doubled
 * trailing year (`.../1405/1405`) collapses to one placeholder.
 */
fun normalizeCityTemplate(raw: String): String {
    val t = raw.trim().asciiDigits()
    if (YEAR_PLACEHOLDER.containsMatchIn(t)) return YEAR_PLACEHOLDER.replace(t, "{year}")

    val cut = t.indexOfFirst { it == '?' || it == '#' }
    val tail = if (cut >= 0) t.substring(cut) else ""
    var path = (if (cut >= 0) t.substring(0, cut) else t).trimEnd('/')

    // Drop trailing year segments, but never the host itself.
    while (true) {
        val afterScheme = path.substringAfter("://", path)
        if (!afterScheme.contains('/')) break
        val last = path.substringAfterLast('/')
        if (!JALALI_YEAR_SEGMENT.matches(last)) break
        path = path.dropLast(last.length).trimEnd('/')
    }
    return "$path/{year}$tail"
}

/** Resolves the page URL for a Jalali [year] from any accepted template spelling. */
fun buildCityUrl(template: String, year: Int): String =
    normalizeCityTemplate(template).replace("{year}", year.toString())

fun isValidCityUrl(url: String): Boolean {
    val t = url.trim()
    if (!(t.startsWith("http://") || t.startsWith("https://"))) return false
    val host = t.substringAfter("://").substringBefore("/")
    return host.contains('.') && host.length >= 4 && !t.contains(' ')
}

data class AppSettings(
    val defaultGapSec: Int = 60,
    /** null = follow the system theme. */
    val darkTheme: Boolean? = null,
    val activeCityId: String = City.DEFAULT_ID,
    /** App playback level, 0..100. Independent of the phone's volume keys (see PlaybackService). */
    val volumePercent: Int = 100,
    /** true: play on the alarm stream (not muted by silent mode, separate from media volume). */
    val useAlarmStream: Boolean = true,
)

/** Times are minutes after midnight; sunrise/sunset are -1 when the page does not list them. */
data class DayTimes(
    val month: Int,
    val day: Int,
    val fajr: Int,
    val sunrise: Int,
    val dhuhr: Int,
    val sunset: Int,
    val maghrib: Int,
) {
    fun forPrayer(p: Prayer): Int = when (p) {
        Prayer.FAJR -> fajr
        Prayer.DHUHR -> dhuhr
        Prayer.MAGHRIB -> maghrib
    }
}

/** The cached adhan table for one city and one Jalali year. */
data class YearData(
    val cityId: String,
    val year: Int,
    val fetchedAt: Long,
    /** "web", "import" */
    val source: String,
    val days: List<DayTimes>,
)

/** Where today's adhan times come from; Today and Settings screens both derive their status from this. */
enum class TodaySource { MANUAL, CACHE, NONE }

/** Summary shown in the Settings cache status. */
data class YearInfo(
    val cityId: String,
    val year: Int,
    val days: Int,
    val fetchedAt: Long,
    val source: String,
)

sealed class RefreshState {
    data object Idle : RefreshState()
    data class Loading(val cityId: String, val year: Int) : RefreshState()
    data class Failed(val cityId: String, val year: Int, val message: String, val detail: String? = null) : RefreshState()
}
