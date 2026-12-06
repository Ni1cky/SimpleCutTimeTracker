package app.simplecut

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun StatsScreen(ui: UiState) {
    val p = LocalP.current
    @Suppress("UNUSED_VARIABLE") val v by Store.version.collectAsState()
    val now = rememberNow(30_000L)
    val today = Days.today()
    var cal by remember { mutableStateOf(false) }

    val a: LocalDate
    val bExcl: LocalDate
    val title: String
    val canNext: Boolean
    when (ui.statsMode) {
        0 -> { a = ui.statsDay; bExcl = a.plusDays(1); title = Fmt.dayLong(a) + ", " + Fmt.weekday(a); canNext = a.isBefore(today) }
        1 -> { a = ui.statsWeek; bExcl = a.plusDays(7); title = Fmt.dayShort(a) + " – " + Fmt.dayShort(bExcl.minusDays(1)); canNext = !bExcl.isAfter(today) }
        else -> { a = ui.rangeFrom; bExcl = ui.rangeTo.plusDays(1); title = Fmt.dayShort(a) + " – " + Fmt.dayShort(ui.rangeTo); canNext = false }
    }
    val from = Days.startOf(a)
    val to = Days.startOf(bExcl)
    val g = Stats.breakdown(from, to)
    val multi = ui.statsMode != 0

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        // mode switch
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.sf).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("День", "Неделя", "Период").forEachIndexed { i, n ->
                val on = ui.statsMode == i
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) p.bg else p.sf).clickable { ui.statsMode = i },
                    contentAlignment = Alignment.Center
                ) { Text(n, color = if (on) p.ink else p.mu, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
            }
        }
        // period
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
            if (ui.statsMode != 2) IconButton(onClick = {
                if (ui.statsMode == 0) ui.statsDay = ui.statsDay.minusDays(1) else ui.statsWeek = ui.statsWeek.minusDays(7)
            }) { Icon(Icons.Filled.KeyboardArrowLeft, "Назад", tint = p.ink) }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { cal = true }.padding(6.dp)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                Text(if (ui.statsMode == 2) "нажми, чтобы выбрать первый и последний день" else "календарь", fontSize = 13.sp, color = p.mu)
            }
            if (ui.statsMode != 2) IconButton(enabled = canNext, onClick = {
                if (ui.statsMode == 0) ui.statsDay = ui.statsDay.plusDays(1) else ui.statsWeek = ui.statsWeek.plusDays(7)
            }) { Icon(Icons.Filled.KeyboardArrowRight, "Вперёд", tint = if (canNext) p.ink else p.ln) }
        }

        if (g.tracked == 0L) {
            Text("За этот период ничего не отмечено", color = p.mu, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Kpi(Fmt.short(g.tracked), "отслежено", Modifier.weight(1f))
                Kpi(Fmt.short(g.unlabeled), "без подписи", Modifier.weight(1f))
                Kpi(Fmt.short(g.untracked), "не отслеживалось", Modifier.weight(1f))
            }

            val nDays = ChronoUnit.DAYS.between(a, bExcl).toInt()
            Row(Modifier.fillMaxWidth().height(430.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (nDays <= 31) Column(Modifier.weight(1.5f).fillMaxHeight()) {
                    Text(if (multi) "По дням" else "Как шёл день", fontSize = 14.sp, color = p.mu, modifier = Modifier.padding(bottom = 8.dp))
                    Chrono(a, nDays, now, Modifier.weight(1f))
                    if (nDays > 1) Row(Modifier.fillMaxWidth().padding(start = 36.dp, top = 4.dp)) {
                        for (i in 0 until nDays) {
                            val d = a.plusDays(i.toLong())
                            val lab = if (nDays <= 7) Fmt.weekdayShort(d) else if (i % ((nDays + 6) / 7) == 0) "${d.dayOfMonth}" else ""
                            Text(lab, Modifier.weight(1f), fontSize = 11.sp, color = p.mu, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text("Доли", fontSize = 14.sp, color = p.mu, modifier = Modifier.padding(bottom = 8.dp))
                    Shares(g, Modifier.weight(1f).padding(bottom = if (nDays in 2..31) 20.dp else 0.dp))
                }
            }

            Donut(g)

            // table
            Spacer(Modifier.height(10.dp))
            TableRow("Подпись", "Всего", "%", if (multi) "В день" else null, header = true)
            HorizontalDivider(color = p.ln)
            for (it in g.items) {
                TableRow(it.name, Fmt.short(it.ms), "${Math.round(it.ms * 100.0 / g.tracked)}", if (multi) Fmt.short(it.ms / g.days) else null, color = it.color?.let { c -> Color(c) }, muted = it.labelId == null, hatched = it.labelId == null)
                HorizontalDivider(color = p.ln)
            }
            TableRow("Не отслеживалось", Fmt.short(g.untracked), "", if (multi) Fmt.short(g.untracked / g.days) else null, muted = true)
            HorizontalDivider(color = p.ln)
            val partial = to > Store.now()
            Text(
                "Проценты считаются от отслеженного времени. " +
                    (if (multi) "«В день» = всего, делённое на " + Fmt.plural(g.days, "день", "дня", "дней") + (if (partial) " (только прошедшие дни)" else "") + ". " else "") +
                    "Отрезки через полночь делятся между днями.",
                fontSize = 12.sp, color = p.mu, modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (cal) {
        when (ui.statsMode) {
            0 -> CalendarDialog(CalKind.Day, ui.statsDay, null, { cal = false }) { d, _ -> ui.statsDay = d; cal = false }
            1 -> CalendarDialog(CalKind.Week, ui.statsWeek, null, { cal = false }) { d, _ -> ui.statsWeek = Days.weekStart(d); cal = false }
            else -> CalendarDialog(CalKind.Range, ui.rangeFrom, ui.rangeTo, { cal = false }) { x, y -> ui.rangeFrom = x; ui.rangeTo = y; cal = false }
        }
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    val p = LocalP.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(p.sf).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = p.ink, style = Num, maxLines = 1)
        Text(label, fontSize = 12.sp, color = p.mu, lineHeight = 14.sp)
    }
}

/** Days as columns from 00:00 at the top to 24:00 at the bottom. */
@Composable
private fun Chrono(first: LocalDate, n: Int, now: Long, modifier: Modifier) {
    val p = LocalP.current
    Row(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.width(30.dp).fillMaxHeight()) {
            val h = maxHeight
            for (x in listOf(0, 3, 6, 9, 12, 15, 18, 21, 24)) {
                Text(
                    x.toString().padStart(2, '0'), fontSize = 11.sp, color = p.mu,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = h * (x / 24f) - 7.dp)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        val days = (0 until n).map { first.plusDays(it.toLong()) }
        val data = days.map { d ->
            val d0 = Days.startOf(d); val d1 = Days.startOf(d.plusDays(1))
            Triple(d0, d1, Store.inRange(d0, d1).map { Triple(maxOf(it.start, d0), minOf(Store.endOf(it), d1), labelColor(it.label)) })
        }
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val gap = 3.dp.toPx()
            val cw = (size.width - gap * (n - 1)) / n
            data.forEachIndexed { i, (d0, d1, segs) ->
                val x = i * (cw + gap)
                val span = (d1 - d0).toFloat()
                drawRoundRect(p.sf, Offset(x, 0f), Size(cw, size.height), CornerRadius(6.dp.toPx()))
                for ((s0, s1, c) in segs) {
                    val y0 = (s0 - d0) / span * size.height
                    val hh = maxOf(1f, (s1 - s0) / span * size.height)
                    if (c != null) drawRect(c, Offset(x, y0), Size(cw, hh)) else hatch(Offset(x, y0), Size(cw, hh), p.un, p.un2)
                }
                if (now in (d0 + 1) until d1) {
                    val y = (now - d0) / span * size.height
                    drawRect(p.ink, Offset(x, y - 1f), Size(cw, 2.dp.toPx()))
                }
            }
        }
    }
}

/** One column split by share, biggest at the bottom, with labels for the visible parts. */
@Composable
private fun Shares(g: Breakdown, modifier: Modifier) {
    val p = LocalP.current
    Row(modifier.fillMaxWidth()) {
        Canvas(Modifier.width(44.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp))) {
            var y = size.height
            for (it in g.items) {
                val h = it.ms.toFloat() / g.tracked * size.height
                y -= h
                val c = it.color
                if (c != null) drawRect(Color(c), Offset(0f, y), Size(size.width, h)) else hatch(Offset(0f, y), Size(size.width, h), p.un, p.un2)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            for (it in g.items.reversed()) {
                val frac = it.ms.toFloat() / g.tracked
                Box(Modifier.fillMaxWidth().weight(maxOf(frac, 0.0001f)), contentAlignment = Alignment.CenterStart) {
                    if (frac >= 0.045f) Text(
                        "${Math.round(frac * 100)}% ${it.name}", fontSize = 12.sp, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun Donut(g: Breakdown) {
    val p = LocalP.current
    Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.width(170.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.width * 0.17f
                val inset = stroke / 2
                var startA = -90f
                for (it in g.items) {
                    val sweep = it.ms.toFloat() / g.tracked * 360f
                    val c = it.color?.let { x -> Color(x) } ?: p.un
                    drawArc(c, startA, maxOf(0f, sweep - 0.8f), false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                    startA += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.short(g.tracked), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink, style = Num)
                Text("отслежено", fontSize = 12.sp, color = p.mu)
            }
        }
        Column(Modifier.weight(1f)) {
            for (it in g.items.take(5)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Dot(it.color?.let { c -> Color(c) }, 10)
                    Text(it.name, Modifier.weight(1f).padding(start = 8.dp), fontSize = 14.sp, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${Math.round(it.ms * 100.0 / g.tracked)}%", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.ink, style = Num)
                }
            }
            if (g.items.size > 5) Text("и ещё ${g.items.size - 5} в таблице", fontSize = 13.sp, color = p.mu)
        }
    }
}

@Composable
private fun TableRow(name: String, total: String, pct: String, perDay: String?, header: Boolean = false, color: Color? = null, muted: Boolean = false, hatched: Boolean = false) {
    val p = LocalP.current
    val c = if (header || muted) p.mu else p.ink
    val fs = if (header) 12.sp else 14.sp
    Row(Modifier.fillMaxWidth().padding(vertical = if (header) 6.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (!header && (color != null || hatched)) { Dot(color, 10); Spacer(Modifier.width(8.dp)) }
            Text(name, fontSize = fs, color = c, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(total, Modifier.width(72.dp), fontSize = fs, color = c, style = Num, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Text(pct, Modifier.width(40.dp), fontSize = fs, color = c, style = Num, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        if (perDay != null) Text(perDay, Modifier.width(72.dp), fontSize = fs, color = c, style = Num, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
