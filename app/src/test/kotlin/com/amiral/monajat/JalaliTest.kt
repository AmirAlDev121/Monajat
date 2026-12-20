package com.amiral.monajat

import com.amiral.monajat.domain.JDate
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.asciiDigits
import com.amiral.monajat.domain.fa
import com.amiral.monajat.domain.fmtDuration
import com.amiral.monajat.domain.fmtGap
import com.amiral.monajat.domain.fmtMinutes
import com.amiral.monajat.domain.fmtSeconds
import org.junit.Assert.assertEquals
import org.junit.Test

class JalaliTest {

    @Test
    fun nowruzBoundaries() {
        assertEquals(JDate(1405, 1, 1), Jalali.fromGregorian(2026, 3, 21))
        assertEquals(JDate(1404, 12, 29), Jalali.fromGregorian(2026, 3, 20))
        assertEquals(JDate(1406, 1, 1), Jalali.fromGregorian(2027, 3, 21))
        assertEquals(JDate(1404, 1, 1), Jalali.fromGregorian(2025, 3, 21))
    }

    @Test
    fun leapYear1403HasThirtyDaysInEsfand() {
        assertEquals(JDate(1403, 1, 1), Jalali.fromGregorian(2024, 3, 20))
        assertEquals(JDate(1403, 12, 30), Jalali.fromGregorian(2025, 3, 20))
    }

    @Test
    fun midYearDates() {
        assertEquals(JDate(1405, 9, 29), Jalali.fromGregorian(2026, 12, 20))
        assertEquals(JDate(1405, 10, 1), Jalali.fromGregorian(2026, 12, 22))
    }

    @Test
    fun dayOfYear() {
        assertEquals(1, Jalali.dayOfYear(JDate(1405, 1, 1)))
        assertEquals(186, Jalali.dayOfYear(JDate(1405, 6, 31)))
        assertEquals(187, Jalali.dayOfYear(JDate(1405, 7, 1)))
        assertEquals(275, Jalali.dayOfYear(JDate(1405, 9, 29)))
        assertEquals(365, Jalali.dayOfYear(JDate(1405, 12, 29)))
    }

    @Test
    fun formatting() {
        assertEquals("۲۹ آذر ۱۴۰۵", Jalali.format(JDate(1405, 9, 29)))
        assertEquals("۰۵:۳۷", fmtMinutes(5 * 60 + 37))
        assertEquals("۲۳:۵۰", fmtMinutes(-10))
        assertEquals("۰۵:۲۴:۳۰", fmtSeconds(19470))
        assertEquals("۰۵:۲۴", fmtSeconds(5 * 3600 + 24 * 60))
        assertEquals("۱۱ دقیقه و ۳۰ ثانیه", fmtDuration(690))
        assertEquals("۱ دقیقه", fmtGap(60))
        assertEquals("۱ و نیم دقیقه", fmtGap(90))
        assertEquals("۳۰ ثانیه", fmtGap(30))
        assertEquals("بدون فاصله", fmtGap(0))
        assertEquals("۱۴۰۵", 1405.fa())
    }

    @Test
    fun digitConversion() {
        assertEquals("04:08", "۰۴:۰۸".asciiDigits())
        assertEquals("12:34", "١٢:٣٤".asciiDigits())
    }
}
