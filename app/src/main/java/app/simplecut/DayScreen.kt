package app.simplecut

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private sealed class DayItem {
    data class Seg(val s: Segment) : DayItem()
    data class Gap(val key: String, val ms: Long) : DayItem()
}

@Composable
fun DayScreen(ui: UiState) {
    val p = LocalP.current
    val context = LocalContext.current
    val snack = LocalSnack.current
    val v = Store.version.collectAsState().value
    val now = rememberNow()
    val today = Days.today()
    val day = ui.day
    val from = Days.startOf(day)
    val to = Days.startOf(day.plusDays(1))
    val isToday = day == today
    var cal by remember { mutableStateOf(false) }
    var openId by remember(day) { mutableStateOf<String?>(null) }

    val list = Store.inRange(from, to)
    val unl = list.filter { it.label == null && it.end != null }
    val rows = remember(v, day, now / 60_000) {
        val out = mutableListOf<DayItem>()
        var prevEnd: Long? = null
        for (s in list) {
            val pe = prevEnd
            if (pe != null && s.start - pe >= MINUTE) out += DayItem.Gap("gap-${s.id}", s.start - pe)
            out += DayItem.Seg(s)
            prevEnd = Store.endOf(s)
        }
        out
    }

    fun delete(id: String) {
        openId = null
        val s = Store.delete(context, id) ?: return
        snack("Отрезок ${Fmt.time(s.start)}–${s.end?.let { Fmt.time(it) } ?: "сейчас"} удалён", "Вернуть") { Store.restore(context, s) }
    }

    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                IconButton(onClick = { ui.day = day.minusDays(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Предыдущий день", tint = p.ink) }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { cal = true }.padding(6.dp)) {
                    Text(Fmt.dayLong(day), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                    Text((if (isToday) "сегодня, " else "") + Fmt.weekday(day) + " · календарь", fontSize = 13.sp, color = p.mu)
                }
                if (!isToday) Box(
                    Modifier.clip(RoundedCornerShape(18.dp)).border(1.dp, p.ln, RoundedCornerShape(18.dp)).clickable { ui.day = today }.padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text("Сегодня", fontSize = 14.sp, color = p.ink) }
                IconButton(onClick = { ui.day = day.plusDays(1) }, enabled = !isToday) {
                    Icon(Icons.Filled.KeyboardArrowRight, "Следующий день", tint = if (isToday) p.ln else p.ink)
                }
            }
            Tape(from, to, now)
        }
        if (list.isEmpty()) {
            item { Text("В этот день ничего не отмечено", color = p.mu, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        } else {
            item {
                BigButton(
                    if (unl.isNotEmpty()) "Подписать по порядку · " + Fmt.plural(unl.size, "отрезок", "отрезка", "отрезков") else "Все отрезки подписаны",
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
                    primary = unl.isNotEmpty(), enabled = unl.isNotEmpty()
                ) { unl.firstOrNull()?.let { ui.openSeg(it.id, review = true) } }
            }
            items(rows, key = { r -> when (r) { is DayItem.Seg -> r.s.id; is DayItem.Gap -> r.key } }) { row ->
                when (row) {
                    is DayItem.Gap -> GapRow(row.ms)
                    is DayItem.Seg -> {
                        val seg = row.s
                        SegRow(
                            s = seg, from = from, to = to, now = now,
                            open = openId == seg.id,
                            onOpen = { open -> openId = if (open) seg.id else null },
                            onTap = { if (openId != null) openId = null else ui.openSeg(seg.id) },
                            onDelete = { delete(seg.id) }
                        )
                    }
                }
            }
            item {
                Text(
                    "Нажми на отрезок, чтобы подписать или поправить. Свайп влево: появится «Удалить», ещё один свайп удалит.",
                    fontSize = 13.sp, color = p.mu, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    if (cal) CalendarDialog(CalKind.Day, day, null, onDismiss = { cal = false }) { a, _ -> ui.day = a; cal = false }
}

@Composable
private fun GapRow(ms: Long) {
    val p = LocalP.current
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = p.ln)
        Text("  не отслеживалось · ${Fmt.dur(ms)}  ", fontSize = 13.sp, color = p.mu)
        HorizontalDivider(Modifier.weight(1f), color = p.ln)
    }
}

/** One segment. Swipe left once shows "Удалить", a second swipe (or a tap on red) deletes. */
@Composable
private fun SegRow(
    s: Segment, from: Long, to: Long, now: Long, open: Boolean,
    onOpen: (Boolean) -> Unit, onTap: () -> Unit, onDelete: () -> Unit
) {
    val p = LocalP.current
    val density = LocalDensity.current
    val openPx = with(density) { 150.dp.toPx() }
    val thrOpen = with(density) { 60.dp.toPx() }
    val thrDel = with(density) { 50.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val base = if (open) -openPx else 0f
    val target = if (dragging) (base + drag).coerceAtMost(with(density) { 16.dp.toPx() }) else base
    val x by animateFloatAsState(target, if (dragging) snap() else tween(180), label = "swipe")
    val l = Store.label(s.label)
    val e = s.end ?: now
    val run = s.end == null

    val del by rememberUpdatedState(onDelete)
    val setOpen by rememberUpdatedState(onOpen)
    val isOpen by rememberUpdatedState(open)

    // The swipe is caught on the whole row, so the second swipe works on the red part too.
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(s.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; drag = 0f },
                    onDragEnd = {
                        dragging = false
                        when {
                            isOpen && drag < -thrDel -> del()
                            !isOpen && drag < -thrOpen -> setOpen(true)
                            isOpen && drag > 20f -> setOpen(false)
                            else -> {}
                        }
                        drag = 0f
                    },
                    onDragCancel = { dragging = false; drag = 0f }
                ) { change, amount -> change.consume(); drag += amount }
            }
    ) {
        Box(
            Modifier.matchParentSize().background(p.dg).clickable { onDelete() }.padding(end = 16.dp),
            contentAlignment = Alignment.CenterEnd
        ) { Text("Удалить · ещё свайп", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        Row(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .height(IntrinsicSize.Min)
                .background(p.sf)
                .then(if (run) Modifier.border(1.5.dp, p.ac, RoundedCornerShape(14.dp)) else Modifier)
                .clickable { onTap() }
                .padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp))) {
                if (l != null) Box(Modifier.matchParentSize().background(Color(l.color)))
                else Canvas(Modifier.matchParentSize()) { hatch(Offset.Zero, size, p.un, p.un2) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val st = Fmt.time(s.start) + if (s.start < from) " вчера" else ""
                val en = if (run) "сейчас" else Fmt.time(e) + if (e > to) " завтра" else ""
                Text("$st – $en", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.ink, style = Num, maxLines = 1)
                Text(l?.name ?: "без подписи", fontSize = 14.sp, color = if (l != null) p.ink else p.mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(Fmt.dur(e - s.start), fontSize = 14.sp, color = p.mu, style = Num)
        }
    }
}
