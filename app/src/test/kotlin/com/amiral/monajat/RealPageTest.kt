package com.amiral.monajat

import com.amiral.monajat.data.DayTimes
import com.amiral.monajat.domain.AdhanParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the parser against zabol_1405_real.html: the real <section class="azan-table-section"> of
 * https://irangaah.ir/azan/zabol/1405 (saved page), i.e. <tbody id="yearBody"> with one
 * <tr class="azan-month-row"><td colspan="6">فروردین</td></tr> per month followed by rows like
 * <tr><td>۱ فروردین</td><td>۰۴:۰۸</td><td>۰۵:۲۷</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td></tr>.
 */
class RealPageTest {

    private val days: List<DayTimes> by lazy {
        val html = javaClass.classLoader!!.getResourceAsStream("zabol_1405_real.html")!!
            .use { String(it.readBytes(), Charsets.UTF_8) }
        AdhanParser.parse(html)
    }

    private fun day(m: Int, d: Int): DayTimes = days.first { it.month == m && it.day == d }

    private fun assertDay(m: Int, d: Int, fajr: String, sunrise: String, dhuhr: String, sunset: String, maghrib: String) {
        val x = day(m, d)
        val t = { s: String -> AdhanParser.toMinutes(s)!! }
        assertEquals("fajr $m/$d", t(fajr), x.fajr)
        assertEquals("sunrise $m/$d", t(sunrise), x.sunrise)
        assertEquals("dhuhr $m/$d", t(dhuhr), x.dhuhr)
        assertEquals("sunset $m/$d", t(sunset), x.sunset)
        assertEquals("maghrib $m/$d", t(maghrib), x.maghrib)
    }

    @Test
    fun fullYearIsParsed() {
        assertEquals(365, days.size)
        val perMonth = days.groupBy { it.month }.mapValues { it.value.size }
        assertEquals(listOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29), (1..12).map { perMonth[it] })
        assertNull(days.firstOrNull { it.month == 12 && it.day == 30 })
    }

    @Test
    fun spotChecksAcrossMonths() {
        assertDay(1, 1, "04:08", "05:27", "11:31", "17:36", "17:53")     // ۱ فروردین
        assertDay(1, 31, "03:27", "04:51", "11:23", "17:55", "18:13")    // ۳۱ فروردین
        assertDay(7, 1, "03:53", "05:13", "11:16", "17:20", "17:37")     // ۱ مهر
        assertDay(9, 29, "04:52", "06:17", "11:21", "16:26", "16:45")    // ۲۹ آذر
        assertDay(12, 29, "04:09", "05:29", "11:32", "17:35", "17:52")   // ۲۹ اسفند
    }

    @Test
    fun everyDayIsChronological() {
        for (d in days) {
            assertTrue("${d.month}/${d.day}", d.fajr < d.sunrise && d.sunrise < d.dhuhr && d.dhuhr < d.sunset && d.sunset < d.maghrib)
        }
    }
}
