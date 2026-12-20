package com.amiral.monajat

import com.amiral.monajat.data.buildCityUrl
import com.amiral.monajat.data.isValidCityUrl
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
        assertEquals("https://irangaah.ir/azan/zabol/1405", buildCityUrl("https://irangaah.ir/azan/zabol/{year}", 1405))
        assertEquals("https://irangaah.ir/azan/zabol/1406", buildCityUrl("https://irangaah.ir/azan/zabol/", 1406))
        assertEquals("https://irangaah.ir/azan/zabol/1407", buildCityUrl("https://irangaah.ir/azan/zabol", 1407))
        assertEquals("https://x.ir/1405/azan", buildCityUrl("https://x.ir/{year}/azan", 1405))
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
