package com.amiral.monajat

import com.amiral.monajat.data.buildCityUrl
import com.amiral.monajat.data.isValidCityUrl
import com.amiral.monajat.data.normalizeCityTemplate
import com.amiral.monajat.domain.AdhanParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanParserTest {

    /** Day cell contains the month name, as on irangaah.ir: "۱ فروردین". */
    private val sampleInlineMonth = """
        <html><head><style>td{color:red}</style><script>var x = "۰۱:۰۱ ۰۲:۰۲ ۰۳:۰۳ ۰۴:۰۴ ۰۵:۰۵";</script></head><body>
        <h2>اوقات شرعی زابل فروردین ۱۴۰۵</h2>
        <table>
          <tr><th>روز</th><th>اذان صبح</th><th>طلوع</th><th>اذان ظهر</th><th>غروب</th><th>اذان مغرب</th></tr>
          <tr><td>۱ فروردین</td><td>۰۴:۰۸</td><td>۰۵:۲۷</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td></tr>
          <tr><td>۲ فروردین</td><td>۰۴:۰۷</td><td>۰۵:۲۶</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td></tr>
          <tr><td>۳۱ فروردین</td><td>۰۳:۴۰</td><td>۰۵:۰۳</td><td>۱۱:۲۶</td><td>۱۷:۵۰</td><td>۱۸:۰۸</td></tr>
        </table>
        <table>
          <tr><th>روز</th><th>اذان صبح</th><th>طلوع</th><th>اذان ظهر</th><th>غروب</th><th>اذان مغرب</th></tr>
          <tr><td>۱ اردیبهشت</td><td>۰۳:۳۹</td><td>۰۵:۰۲</td><td>۱۱:۲۶</td><td>۱۷:۵۰</td><td>۱۸:۰۹</td></tr>
        </table></body></html>
    """.trimIndent()

    /** Day cell holds only the number, month comes from a header. */
    private val sampleHeaderMonth = """
        <div><h3>تیر</h3>
        <table>
          <tr><td>۱</td><td>۰۳:۴۹</td><td>۰۵:۱۶</td><td>۱۲:۰۴</td><td>۱۸:۵۲</td><td>۱۹:۱۸</td></tr>
          <tr><td>۲</td><td>۰۳:۵۰</td><td>۰۵:۱۷</td><td>۱۲:۰۴</td><td>۱۸:۵۲</td><td>۱۹:۱۸</td></tr>
        </table></div>
    """.trimIndent()

    @Test
    fun parsesMonthNameInsideDayCell() {
        val days = AdhanParser.parse(sampleInlineMonth)
        assertEquals(4, days.size)
        val d1 = days.first { it.month == 1 && it.day == 1 }
        assertEquals(4 * 60 + 8, d1.fajr)
        assertEquals(5 * 60 + 27, d1.sunrise)
        assertEquals(11 * 60 + 31, d1.dhuhr)
        assertEquals(17 * 60 + 36, d1.sunset)
        assertEquals(17 * 60 + 53, d1.maghrib)
        assertTrue(days.any { it.month == 1 && it.day == 31 })
        assertTrue(days.any { it.month == 2 && it.day == 1 })
    }

    @Test
    fun scriptAndStyleContentIsIgnored() {
        val days = AdhanParser.parse(sampleInlineMonth)
        assertFalse(days.any { it.fajr == 60 + 1 })
    }

    @Test
    fun parsesNumberOnlyRowsWithMonthHeader() {
        val days = AdhanParser.parse(sampleHeaderMonth)
        assertEquals(2, days.size)
        assertEquals(4, days[0].month)
        assertEquals(1, days[0].day)
        assertEquals(3 * 60 + 49, days[0].fajr)
        assertEquals(19 * 60 + 18, days[0].maghrib)
    }

    @Test
    fun resultIsSortedAndDeduplicated() {
        val html = sampleInlineMonth + sampleInlineMonth
        val days = AdhanParser.parse(html)
        assertEquals(4, days.size)
        assertEquals(listOf(1 to 1, 1 to 2, 1 to 31, 2 to 1), days.map { it.month to it.day })
    }

    @Test
    fun garbageProducesNoDays() {
        assertTrue(AdhanParser.parse("<html><body>Not found</body></html>").isEmpty())
        assertTrue(AdhanParser.parse("").isEmpty())
    }

    @Test
    fun toMinutes() {
        assertEquals(337, AdhanParser.toMinutes("05:37"))
        assertEquals(337, AdhanParser.toMinutes("۰۵:۳۷"))
        assertEquals(0, AdhanParser.toMinutes("0:00"))
        assertNull(AdhanParser.toMinutes("25:00"))
        assertNull(AdhanParser.toMinutes("12:60"))
        assertNull(AdhanParser.toMinutes("abc"))
    }

    @Test
    fun cityUrlForms() {
        // {year} template
        assertEquals("https://irangaah.ir/azan/zabol/1405", buildCityUrl("https://irangaah.ir/azan/zabol/{year}", 1405))
        assertEquals("https://x.ir/1405/azan", buildCityUrl("https://x.ir/{year}/azan", 1405))
        assertEquals("https://x.ir/azan/zabol/1405", buildCityUrl("https://x.ir/azan/zabol/{YEAR}", 1405))
        // base URL with or without a trailing slash -> year appended once
        assertEquals("https://irangaah.ir/azan/zabol/1405", buildCityUrl("https://irangaah.ir/azan/zabol/", 1405))
        assertEquals("https://irangaah.ir/azan/zabol/1406", buildCityUrl("https://irangaah.ir/azan/zabol", 1406))
        assertEquals("https://x.ir/1405", buildCityUrl("https://x.ir", 1405))
    }

    @Test
    fun cityUrlWithExistingYearIsReplacedNotAppended() {
        // The reported bug: ".../zabol/1405" must not become ".../zabol/1405/1405".
        assertEquals("https://irangaah.ir/azan/zabol/1405", buildCityUrl("https://irangaah.ir/azan/zabol/1405", 1405))
        assertEquals("https://irangaah.ir/azan/zabol/1406", buildCityUrl("https://irangaah.ir/azan/zabol/1405", 1406))
        assertEquals("https://irangaah.ir/azan/zabol/1407", buildCityUrl("https://irangaah.ir/azan/zabol/1405/", 1407))
        assertEquals("https://irangaah.ir/azan/zabol/1406", buildCityUrl("https://irangaah.ir/azan/zabol/۱۴۰۵", 1406))
        // an already doubled year collapses
        assertEquals("https://irangaah.ir/azan/zabol/1406", buildCityUrl("https://irangaah.ir/azan/zabol/1405/1405", 1406))
        // query strings survive
        assertEquals("https://x.ir/a/1406?lang=fa", buildCityUrl("https://x.ir/a/1405?lang=fa", 1406))
        // only years 1300-1499 count; other numbers are real path segments
        assertEquals("https://x.ir/azan/12345/1405", buildCityUrl("https://x.ir/azan/12345", 1405))
        assertEquals("https://x.ir/azan/1200/1405", buildCityUrl("https://x.ir/azan/1200", 1405))
        // the host is never mistaken for a year
        assertEquals("https://x.ir/1405", buildCityUrl("https://x.ir/1405", 1405))
    }

    @Test
    fun cityTemplateIsNormalisedToCleanStoredForm() {
        val clean = "https://irangaah.ir/azan/zabol/{year}"
        assertEquals(clean, normalizeCityTemplate("https://irangaah.ir/azan/zabol/1405"))
        assertEquals(clean, normalizeCityTemplate("https://irangaah.ir/azan/zabol/"))
        assertEquals(clean, normalizeCityTemplate("https://irangaah.ir/azan/zabol"))
        assertEquals(clean, normalizeCityTemplate(clean))
        assertEquals(clean, normalizeCityTemplate("  $clean  "))
        assertEquals(clean, normalizeCityTemplate(normalizeCityTemplate("https://irangaah.ir/azan/zabol/1405")))
    }

    /**
     * Sample shaped like the layout described for https://irangaah.ir/azan/zabol/1405: one section per Jalali month,
     * Persian digits, a weekday in the day cell, header row "روز | اذان صبح | طلوع | اذان ظهر | غروب | اذان مغرب".
     * NOTE: written from that description (the real page could not be fetched while building), not a saved copy of
     * the live page. If the live page differs, replace this sample with a sanitised copy of it.
     */
    private val sampleRealLayout = """
        <main><h1>اوقات شرعی زابل در سال ۱۴۰۵</h1>
        <section><h2>فروردین ۱۴۰۵</h2><table><thead><tr><th>روز</th><th>اذان صبح</th><th>طلوع</th><th>اذان ظهر</th><th>غروب</th><th>اذان مغرب</th></tr></thead><tbody>
        <tr><td>شنبه ۱ فروردین</td><td>۰۴:۰۸</td><td>۰۵:۲۷</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td></tr>
        <tr><td>یکشنبه ۲ فروردین</td><td>۰۴:۰۷</td><td>۰۵:۲۶</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۴</td></tr></tbody></table></section>
        <section><h2>آذر ۱۴۰۵</h2><table><tbody>
        <tr><td>۲۹</td><td>۰۵:۱۸</td><td>۰۶:۳۹</td><td>۱۱:۲۲</td><td>۱۶:۲۷</td><td>۱۶:۴۵</td></tr></tbody></table></section></main>
    """.trimIndent()

    @Test
    fun parsesRealLayoutWithWeekdayCellsAndMonthHeadersWithYear() {
        val days = AdhanParser.parse(sampleRealLayout)
        assertEquals(3, days.size)
        val d2 = days.first { it.month == 1 && it.day == 2 }
        assertEquals(4 * 60 + 7, d2.fajr)
        assertEquals(17 * 60 + 54, d2.maghrib)
        val azar29 = days.first { it.month == 9 && it.day == 29 }
        assertEquals(5 * 60 + 18, azar29.fajr)
        assertEquals(11 * 60 + 22, azar29.dhuhr)
        assertEquals(16 * 60 + 45, azar29.maghrib)
    }

    @Test
    fun rowsWithADifferentNumberOfTimesAreSkippedNotMisassigned() {
        // 6 consecutive times (an extra column) must not be cut down to 5 and mapped to the wrong prayers.
        val six = "<td>۱ فروردین</td><td>۰۰:۱۰</td><td>۰۴:۰۸</td><td>۰۵:۲۷</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td>"
        assertTrue(AdhanParser.parse(six).isEmpty())
    }

    @Test
    fun timesWithSecondsAreAccepted() {
        val html = "<td>۳ فروردین</td><td>۰۴:۰۸:۳۰</td><td>۰۵:۲۷:۰۰</td><td>۱۱:۳۱</td><td>۱۷:۳۶</td><td>۱۷:۵۳</td>"
        val d = AdhanParser.parse(html).single()
        assertEquals(4 * 60 + 8, d.fajr)
        assertEquals(3, d.day)
    }

    @Test
    fun cityUrlValidation() {
        assertTrue(isValidCityUrl("https://irangaah.ir/azan/zabol/{year}"))
        assertTrue(isValidCityUrl("http://example.com/"))
        assertFalse(isValidCityUrl("irangaah.ir/azan"))
        assertFalse(isValidCityUrl("ftp://irangaah.ir"))
        assertFalse(isValidCityUrl("https://nodot"))
        assertFalse(isValidCityUrl("https://a.ir/with space"))
    }
}
