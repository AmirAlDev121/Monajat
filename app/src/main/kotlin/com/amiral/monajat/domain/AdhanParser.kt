package com.amiral.monajat.domain

import com.amiral.monajat.data.DayTimes

/**
 * Parses an irangaah.ir-style adhan page.
 *
 * The page holds one table per Jalali month (or one long table with month headers); a row looks like
 *   روز | اذان صبح | طلوع | اذان ظهر | غروب | اذان مغرب
 *   ۱ فروردین | ۰۴:۰۸ | ۰۵:۲۷ | ۱۱:۳۱ | ۱۷:۳۶ | ۱۷:۵۳
 *
 * Instead of depending on exact tags/classes (fragile), the HTML is flattened to a token stream and the
 * parser looks for runs of 5 consecutive HH:MM tokens. The tokens just before such a run give the day and,
 * either in the same cell ("۱ فروردین") or from the most recent month header, the month.
 */
object AdhanParser {

    private val monthIndex: Map<String, Int> = Jalali.monthNames.mapIndexed { i, n -> n to i + 1 }.toMap()

    private val tags = Regex("<[^>]+>")
    private val timeToken = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")

    fun parse(html: String): List<DayTimes> {
        val tokens = tokenize(html)
        val out = LinkedHashMap<Int, DayTimes>()
        var currentMonth = 0
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            monthIndex[t]?.let { currentMonth = it }

            if (isTime(t)) {
                // Measure the WHOLE run of consecutive times. A run that is not exactly 5 (or 3) long is a
                // table with different columns, so it is skipped instead of being cut and mis-assigned.
                var j = i
                while (j < tokens.size && isTime(tokens[j])) j++
                val n = j - i
                if (n == 5 || n == 3) {
                    val row = buildRow(tokens, i, n, currentMonth)
                    if (row != null) out.putIfAbsent(row.month * 100 + row.day, row)
                }
                i = j
                continue
            }
            i++
        }
        return out.values.sortedWith(compareBy({ it.month }, { it.day }))
    }

    private fun buildRow(tokens: List<String>, start: Int, n: Int, currentMonth: Int): DayTimes? {
        var month = currentMonth
        var day = 0
        // Look back over the cells in front of the times (at most 4 tokens, never into the previous row):
        //   "۱ فروردین"            -> day 1, month from the cell
        //   "۱"                    -> day 1, month from the last month header
        //   "شنبه ۱ فروردین"       -> a weekday word in front is skipped
        var k = 1
        while (k <= 4 && start - k >= 0) {
            val tk = tokens[start - k]
            if (isTime(tk)) break
            val pm = monthIndex[tk]
            if (pm != null) {
                month = pm
                day = tokens.getOrNull(start - k - 1)?.toIntOrNull() ?: 0
                break
            }
            val num = tk.toIntOrNull()
            if (num != null && num in 1..31) {
                day = num
                break
            }
            k++
        }
        if (month !in 1..12 || day !in 1..31) return null
        if (month >= 7 && day > 30) return null

        val m = (start until start + n).map { toMinutes(tokens[it]) ?: return null }
        return if (n == 5) {
            // fajr, sunrise, dhuhr, sunset, maghrib must be chronological, otherwise the row is not what we think.
            if (!(m[0] <= m[1] && m[1] <= m[2] && m[2] <= m[3] && m[3] <= m[4])) return null
            DayTimes(month, day, m[0], m[1], m[2], m[3], m[4])
        } else {
            if (!(m[0] <= m[1] && m[1] <= m[2])) return null
            DayTimes(month, day, m[0], -1, m[1], -1, m[2])
        }
    }

    private fun isTime(t: String) = timeToken.matches(t) && toMinutes(t) != null

    /** "05:37" -> 337, null when not a valid time of day. */
    fun toMinutes(t: String): Int? {
        val parts = t.trim().asciiDigits().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    /** Removes every `<open ...> ... </close>` block (case-insensitive) with plain indexOf loops, no regex recursion. */
    private fun stripBlocks(src: String, open: String, close: String): String {
        val sb = StringBuilder(src.length)
        var pos = 0
        while (true) {
            val start = src.indexOf(open, pos, ignoreCase = true)
            if (start < 0) break
            sb.append(src, pos, start).append(' ')
            val end = src.indexOf(close, start + open.length, ignoreCase = true)
            if (end < 0) { pos = src.length; break }
            pos = end + close.length
        }
        if (pos < src.length) sb.append(src, pos, src.length)
        return sb.toString()
    }

    internal fun tokenize(html: String): List<String> {
        var s = html
        s = stripBlocks(s, "<script", "</script>")
        s = stripBlocks(s, "<style", "</style>")
        s = stripBlocks(s, "<!--", "-->")
        s = tags.replace(s, " ")
        s = s.replace("&nbsp;", " ").replace("&#160;", " ").replace("&zwnj;", "").replace("&#8204;", "")
            .replace("&rlm;", "").replace("&lrm;", "")
        s = s.asciiDigits()
        s = s.replace('ي', 'ی').replace('ك', 'ک')
        // zero-width / bidi marks that can sit inside month names or between cells
        for (c in listOf("\u200C", "\u200B", "\u200D", "\u200F", "\u200E", "\u202A", "\u202B", "\u202C", "\uFEFF")) s = s.replace(c, "")
        s = s.replace('|', ' ').replace('\u00A0', ' ')
        return s.split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
}
