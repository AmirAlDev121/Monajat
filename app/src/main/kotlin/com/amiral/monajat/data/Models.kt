package com.amiral.monajat.data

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

fun buildCityUrl(template: String, year: Int): String {
    val t = template.trim()
    return when {
        t.contains("{year}") -> t.replace("{year}", year.toString())
        t.endsWith("/") -> t + year
        else -> "$t/$year"
    }
}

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
    data class Failed(val cityId: String, val year: Int, val message: String) : RefreshState()
}
