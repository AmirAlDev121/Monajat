package com.amiral.monajat

import com.amiral.monajat.data.AudioItem
import com.amiral.monajat.data.Codec
import com.amiral.monajat.data.DayTimes
import com.amiral.monajat.data.PlayMode
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.SectionConfig
import com.amiral.monajat.data.YearData
import com.amiral.monajat.domain.Planner
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PlannerTest {

    private fun file(n: Int, sec: Long) = AudioItem("content://f/$n", "f$n.mp3", sec * 1000)
    private val files = listOf(file(1, 690), file(2, 520), file(3, 305))
    private val fajr537 = DayTimes(9, 29, fajr = 5 * 60 + 37, sunrise = -1, dhuhr = 11 * 60 + 26, sunset = -1, maghrib = 16 * 60 + 56)

    @Test
    fun startTimeIsAdhanMinusDurationAndGap() {
        // 11 min 30 s + 1 min gap = 12 min 30 s before adhan, as in the spec example.
        val s = Planner.startSecondsBeforeAdhan(adhanMinutes = 5 * 60 + 37, durationMs = 690_000, gapSec = 60)
        assertEquals(5 * 3600 + 37 * 60 - 750, s)
        assertEquals(5 * 3600 + 24 * 60 + 30, s)
    }

    @Test
    fun durationIsRoundedUpToWholeSeconds() {
        assertEquals(600 - 61, Planner.startSecondsBeforeAdhan(10, 60_001, 0))
        assertEquals(10 * 60 - 2, Planner.startSecondsBeforeAdhan(10, 1_001, 0))
    }

    @Test
    fun sequentialWrapsAroundOnJalaliDayOfYear() {
        val cfg = SectionConfig(mode = PlayMode.SEQUENTIAL, files = files)
        // 1 Farvardin 1405 = 2026-03-21 -> day 1 -> first file
        assertEquals("f1.mp3", Planner.pickFile(Prayer.FAJR, cfg, LocalDate.of(2026, 3, 21))!!.name)
        assertEquals("f2.mp3", Planner.pickFile(Prayer.FAJR, cfg, LocalDate.of(2026, 3, 22))!!.name)
        assertEquals("f3.mp3", Planner.pickFile(Prayer.FAJR, cfg, LocalDate.of(2026, 3, 23))!!.name)
        assertEquals("f1.mp3", Planner.pickFile(Prayer.FAJR, cfg, LocalDate.of(2026, 3, 24))!!.name)
    }

    @Test
    fun randomIsStableWithinADayAndStaysInRange() {
        val cfg = SectionConfig(mode = PlayMode.RANDOM, files = files)
        var d = LocalDate.of(2026, 1, 1)
        repeat(60) {
            val a = Planner.pickFile(Prayer.DHUHR, cfg, d)!!
            val b = Planner.pickFile(Prayer.DHUHR, cfg, d)!!
            assertEquals(a, b)
            assertNotNull(files.firstOrNull { it == a })
            d = d.plusDays(1)
        }
    }

    @Test
    fun noFilesOrDisabledMeansNoPlan() {
        val d = LocalDate.of(2026, 12, 20)
        assertNull(Planner.planFor(Prayer.FAJR, SectionConfig(files = emptyList()), 60, d, fajr537))
        assertNull(Planner.planFor(Prayer.FAJR, SectionConfig(enabled = false, files = files), 60, d, fajr537))
    }

    @Test
    fun beforeAdhanNeedsAdhanTimeButFixedDoesNot() {
        val d = LocalDate.of(2026, 12, 20)
        assertNull(Planner.planFor(Prayer.FAJR, SectionConfig(beforeAdhan = true, files = files), 60, d, null))
        val fixed = Planner.planFor(Prayer.FAJR, SectionConfig(beforeAdhan = false, fixedMinutes = 285, files = files), 60, d, null)
        assertNotNull(fixed)
        assertEquals(285 * 60, fixed!!.startSecOfDay)
    }

    @Test
    fun customGapOverridesDefault() {
        val d = LocalDate.of(2026, 3, 21) // file 1, 690 s
        val cfg = SectionConfig(files = files, gapSec = 150)
        val plan = Planner.planFor(Prayer.FAJR, cfg, defaultGapSec = 60, date = d, times = fajr537)!!
        assertEquals((5 * 60 + 37) * 60 - (690 + 150), plan.startSecOfDay)
    }

    @Test
    fun nextPlanSkipsAlreadyPlayedDayAndMovesToTomorrow() {
        val zone = ZoneId.of("Asia/Tehran")
        val today = LocalDate.of(2026, 3, 21)
        val cfg = SectionConfig(files = files)
        val now = today.atTime(3, 0).atZone(zone).toInstant().toEpochMilli()
        val times = { _: LocalDate -> fajr537 }

        val first = Planner.nextPlan(Prayer.FAJR, cfg, 60, now, zone, null, timesFor = times)!!
        assertEquals(today, first.date)

        val second = Planner.nextPlan(Prayer.FAJR, cfg, 60, now, zone, today.toEpochDay(), timesFor = times)!!
        assertEquals(today.plusDays(1), second.date)
    }

    @Test
    fun nextPlanIsInTheFutureWhenTodayAlreadyPassed() {
        val zone = ZoneId.of("Asia/Tehran")
        val today = LocalDate.of(2026, 3, 21)
        val cfg = SectionConfig(files = files)
        val now = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val plan = Planner.nextPlan(Prayer.FAJR, cfg, 60, now, zone, null) { fajr537 }!!
        assertEquals(today.plusDays(1), plan.date)
    }

    @Test
    fun yearJsonRoundTrip() {
        val y = YearData("zabol", 1405, 123456789L, "web", listOf(fajr537, DayTimes(1, 1, 248, 327, 691, 1056, 1073)))
        val back = Codec.yearFromJson(JSONObject(Codec.yearToJson(y).toString()), "other")
        assertEquals(y, back)
    }

    @Test
    fun importJsonWithoutOptionalFields() {
        val text = """{"year":1405,"days":[{"m":1,"d":1,"fajr":248,"dhuhr":691,"maghrib":1073}]}"""
        val y = Codec.yearFromJson(JSONObject(text), "tehran")
        assertEquals("tehran", y.cityId)
        assertEquals(1, y.days.size)
        assertEquals(-1, y.days[0].sunrise)
    }

    @Test
    fun sectionConfigRoundTrip() {
        val cfg = SectionConfig(false, false, 90, 285, PlayMode.RANDOM, files)
        assertEquals(cfg, Codec.sectionFromJson(JSONObject(Codec.sectionToJson(cfg).toString())))
        val noGap = SectionConfig(files = files)
        assertNull(Codec.sectionFromJson(JSONObject(Codec.sectionToJson(noGap).toString())).gapSec)
    }
}
