package com.amiral.monajat.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class JDate(val year: Int, val month: Int, val day: Int)

/** Solar Hijri (Jalali) calendar helpers. Gregorian -> Jalali only; that is all the app needs. */
object Jalali {

    val monthNames = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    fun monthName(month: Int): String = monthNames[(month - 1).coerceIn(0, 11)]

    fun weekdayName(d: DayOfWeek): String = when (d) {
        DayOfWeek.SATURDAY -> "شنبه"
        DayOfWeek.SUNDAY -> "یکشنبه"
        DayOfWeek.MONDAY -> "دوشنبه"
        DayOfWeek.TUESDAY -> "سه\u200Cشنبه"
        DayOfWeek.WEDNESDAY -> "چهارشنبه"
        DayOfWeek.THURSDAY -> "پنجشنبه"
        DayOfWeek.FRIDAY -> "جمعه"
    }

    fun fromGregorian(date: LocalDate): JDate = fromGregorian(date.year, date.monthValue, date.dayOfMonth)

    fun fromGregorian(gy: Int, gm: Int, gd: Int): JDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
        val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
        return JDate(jy, jm, jd)
    }

    /** 1-based day of the Jalali year (1 Farvardin = 1). */
    fun dayOfYear(j: JDate): Int =
        if (j.month <= 6) (j.month - 1) * 31 + j.day else 186 + (j.month - 7) * 30 + j.day

    fun format(j: JDate): String = "${j.day.fa()} ${monthName(j.month)} ${j.year.fa()}"
}

private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

fun String.faDigits(): String = buildString(length) {
    for (c in this@faDigits) append(if (c in '0'..'9') FA_DIGITS[c - '0'] else c)
}

fun Int.fa(): String = toString().faDigits()

/** Converts Persian / Arabic-Indic digits to ASCII so numbers can be parsed. */
fun String.asciiDigits(): String = buildString(length) {
    for (c in this@asciiDigits) {
        when (c) {
            in '۰'..'۹' -> append('0' + (c - '۰'))
            in '٠'..'٩' -> append('0' + (c - '٠'))
            else -> append(c)
        }
    }
}

/** "HH:MM" (Persian digits) for minutes after midnight. */
fun fmtMinutes(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    return "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}".faDigits()
}

/** "HH:MM" or "HH:MM:SS" (only when seconds are non-zero) for seconds after midnight. */
fun fmtSeconds(secs: Int): String {
    val s = ((secs % 86400) + 86400) % 86400
    val hh = (s / 3600).toString().padStart(2, '0')
    val mm = ((s % 3600) / 60).toString().padStart(2, '0')
    val ss = (s % 60)
    val base = "$hh:$mm"
    return (if (ss == 0) base else base + ":" + ss.toString().padStart(2, '0')).faDigits()
}

/** "۱۱ دقیقه و ۳۰ ثانیه". */
fun fmtDuration(totalSec: Long): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return when {
        m == 0L -> "${s.toInt().fa()} ثانیه"
        s == 0L -> "${m.toInt().fa()} دقیقه"
        else -> "${m.toInt().fa()} دقیقه و ${s.toInt().fa()} ثانیه"
    }
}

/** Gap text: "۱ دقیقه", "۱ و نیم دقیقه", "۳۰ ثانیه". */
fun fmtGap(sec: Int): String {
    val m = sec / 60
    val half = sec % 60 != 0
    return when {
        m == 0 && half -> "۳۰ ثانیه"
        m == 0 -> "بدون فاصله"
        half -> "${m.fa()} و نیم دقیقه"
        else -> "${m.fa()} دقیقه"
    }
}
