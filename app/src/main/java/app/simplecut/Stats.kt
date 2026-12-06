package app.simplecut

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru")

/** One row of a breakdown: a label, or the "no label" bucket when [labelId] is null. */
data class Share(val labelId: String?, val name: String, val color: Int?, val ms: Long)

data class Breakdown(
    val items: List<Share>,
    val tracked: Long,
    val unlabeled: Long,
    val untracked: Long,
    /** Days of the period that have started, used for the per-day average. */
    val days: Int
)

object Stats {
    /** Totals for [from, to). Time after now is not counted; segments are clipped to the range. */
    fun breakdown(from: Long, to: Long): Breakdown {
        val now = Store.now()
        val end = minOf(to, now)
        val per = HashMap<String, Long>()
        var un = 0L
        var tr = 0L
        for (s in Store.segments) {
            val s0 = maxOf(s.start, from)
            val s1 = minOf(Store.endOf(s), end)
            if (s1 <= s0) continue
            val d = s1 - s0
            tr += d
            val l = s.label
            if (l != null && Store.label(l) != null) per[l] = (per[l] ?: 0L) + d else un += d
        }
        var days = 0
        var d = Days.dateOf(from)
        while (Days.startOf(d) < end && days < 4000) { days++; d = d.plusDays(1) }
        val items = per.entries.map { (id, ms) -> val l = Store.label(id)!!; Share(id, l.name, l.color, ms) }
            .sortedByDescending { it.ms }.toMutableList()
        if (un > 0) items += Share(null, "Без подписи", null, un)
        return Breakdown(items, tr, un, maxOf(0L, end - from - tr), maxOf(1, days))
    }
}

object Fmt {
    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    fun time(t: Long): String = hm.format(java.time.Instant.ofEpochMilli(t).atZone(Days.zone))

    fun dur(ms: Long): String {
        if (ms < MINUTE) return "${maxOf(0, ms / 1000)} с"
        val m = (ms + 30_000) / MINUTE
        val h = m / 60
        val r = m % 60
        return if (h > 0) "$h ч" + (if (r > 0) " $r мин" else "") else "$r мин"
    }

    fun short(ms: Long): String {
        val m = (ms + 30_000) / MINUTE
        val h = m / 60
        val r = m % 60
        return if (h > 0) "${h}ч ${r.toString().padStart(2, '0')}м" else "${r}м"
    }

    fun clock(ms: Long): String {
        val s = maxOf(0, ms / 1000)
        return "${s / 3600}:${((s / 60) % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    }

    fun dayLong(d: LocalDate): String = "${d.dayOfMonth} " + d.month.getDisplayName(TextStyle.FULL, RU).let { genitive(it) }
    fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, RU).lowercase(RU)
    fun weekdayShort(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, RU).lowercase(RU).take(2)
    fun dayShort(d: LocalDate): String = "${d.dayOfMonth} " + d.month.getDisplayName(TextStyle.SHORT, RU).trimEnd('.')
    fun month(d: LocalDate): String = d.month.getDisplayName(TextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase(RU) } + " " + d.year

    /** Java gives "декабрь"-like or already genitive forms depending on the version; make it "декабря". */
    private fun genitive(m: String): String {
        val map = mapOf(
            "январь" to "января", "февраль" to "февраля", "март" to "марта", "апрель" to "апреля",
            "май" to "мая", "июнь" to "июня", "июль" to "июля", "август" to "августа",
            "сентябрь" to "сентября", "октябрь" to "октября", "ноябрь" to "ноября", "декабрь" to "декабря"
        )
        return map[m.lowercase(RU)] ?: m.lowercase(RU)
    }

    fun plural(n: Int, one: String, few: String, many: String): String {
        val m10 = n % 10
        val m100 = n % 100
        val w = if (m10 == 1 && m100 != 11) one else if (m10 in 2..4 && (m100 < 12 || m100 > 14)) few else many
        return "$n $w"
    }
}
