package com.amiral.monajat.domain

import com.amiral.monajat.data.AudioItem
import com.amiral.monajat.data.DayTimes
import com.amiral.monajat.data.PlayMode
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.SectionConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random

/** What will be played, and when, for one prayer on one date. */
data class Plan(
    val prayer: Prayer,
    val date: LocalDate,
    val file: AudioItem,
    /** Seconds after midnight of [date]; may be negative (starts the previous evening). */
    val startSecOfDay: Int,
    /** Adhan time in minutes after midnight, or null when a fixed start time is used without adhan data. */
    val adhanMinutes: Int?,
) {
    val startDateTime: LocalDateTime get() = date.atStartOfDay().plusSeconds(startSecOfDay.toLong())

    fun startMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
        startDateTime.atZone(zone).toInstant().toEpochMilli()
}

object Planner {

    fun effectiveGapSec(cfg: SectionConfig, defaultGapSec: Int): Int = cfg.gapSec ?: defaultGapSec

    /**
     * Picks the file for [date].
     * Sequential: Jalali day-of-year (1 Farvardin = 1) maps to files in order and wraps around.
     * Random: a per-day, per-prayer seeded choice, so every recomputation on the same day agrees.
     */
    fun pickFile(prayer: Prayer, cfg: SectionConfig, date: LocalDate): AudioItem? {
        val files = cfg.files
        if (files.isEmpty()) return null
        val index = when (cfg.mode) {
            PlayMode.SEQUENTIAL -> {
                val doy = Jalali.dayOfYear(Jalali.fromGregorian(date))
                (doy - 1) % files.size
            }
            PlayMode.RANDOM -> {
                val seed = date.toEpochDay() * 31L + prayer.ordinal * 7L + 12345L
                Random(seed).nextInt(files.size)
            }
        }
        return files[index]
    }

    /** startTime = adhan - (duration + gap). Duration is rounded up to whole seconds. */
    fun startSecondsBeforeAdhan(adhanMinutes: Int, durationMs: Long, gapSec: Int): Int {
        val durSec = ((durationMs + 999) / 1000).toInt()
        return adhanMinutes * 60 - (durSec + gapSec)
    }

    /**
     * Builds the plan for [prayer] on [date], or null when disabled, no files, or (for "before adhan")
     * no adhan time is known for that day.
     */
    fun planFor(
        prayer: Prayer,
        cfg: SectionConfig,
        defaultGapSec: Int,
        date: LocalDate,
        times: DayTimes?,
    ): Plan? {
        if (!cfg.enabled) return null
        val file = pickFile(prayer, cfg, date) ?: return null
        return if (cfg.beforeAdhan) {
            val adhan = times?.forPrayer(prayer) ?: return null
            Plan(
                prayer, date, file,
                startSecondsBeforeAdhan(adhan, file.durationMs, effectiveGapSec(cfg, defaultGapSec)),
                adhan,
            )
        } else {
            Plan(prayer, date, file, cfg.fixedMinutes * 60, times?.forPrayer(prayer))
        }
    }

    /**
     * The next plan that starts after (now - graceSec) for [prayer], looking at today, tomorrow and the day after.
     * [timesFor] resolves adhan times for a date. [alreadyPlayedEpochDay] suppresses a day that already played.
     */
    fun nextPlan(
        prayer: Prayer,
        cfg: SectionConfig,
        defaultGapSec: Int,
        nowMillis: Long,
        zone: ZoneId,
        alreadyPlayedEpochDay: Long?,
        graceSec: Int = 45,
        timesFor: (LocalDate) -> DayTimes?,
    ): Plan? {
        val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        for (offset in -1L..2L) {
            val date = today.plusDays(offset)
            if (alreadyPlayedEpochDay != null && date.toEpochDay() == alreadyPlayedEpochDay) continue
            val plan = planFor(prayer, cfg, defaultGapSec, date, timesFor(date)) ?: continue
            if (plan.startMillis(zone) >= nowMillis - graceSec * 1000L) return plan
        }
        return null
    }
}
