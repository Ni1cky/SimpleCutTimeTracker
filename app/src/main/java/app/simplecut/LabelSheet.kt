package app.simplecut

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import kotlin.math.abs

data class ChipSets(val day: List<String>, val pinned: List<String>, val recent: List<String>)

/**
 * Labels to offer for a segment: those used the same day (closest in time first, so going back to
 * what you did just before is one tap), then pinned ones, then the ones used in the last two weeks.
 */
fun chipSets(seg: Segment): ChipSets {
    val d = Days.dateOf(seg.start)
    val a = Days.startOf(d)
    val b = Days.startOf(d.plusDays(1))
    val dist = HashMap<String, Long>()
    for (x in Store.inRange(a, b)) {
        val l = x.label ?: continue
        if (x.id == seg.id || Store.label(l) == null) continue
        val dd = abs(x.start - seg.start)
        if (dd < (dist[l] ?: Long.MAX_VALUE)) dist[l] = dd
    }
    val day = dist.entries.sortedBy { it.value }.map { it.key }
    val pinned = Store.labels.filter { it.pinned && it.id !in day }.sortedByDescending { it.created }.map { it.id }
    val from = Days.startOf(d.minusDays(14))
    val lastUse = HashMap<String, Long>()
    for (x in Store.segments) {
        val l = x.label ?: continue
        if (x.start in from until b) lastUse[l] = maxOf(lastUse[l] ?: 0L, x.start)
    }
    val recent = lastUse.entries
        .filter { it.key !in day && it.key !in pinned && Store.label(it.key) != null }
        .sortedByDescending { it.value }.take(8).map { it.key }
    return ChipSets(day, pinned, recent)
}

/** Same calendar day as [base], at hh:mm. */
fun timeOn(base: Long, h: Int, m: Int): Long =
    Instant.ofEpochMilli(base).atZone(Days.zone).withHour(h).withMinute(m).withSecond(0).withNano(0).toInstant().toEpochMilli()

/** Same clock time on the next calendar day. */
fun nextDay(t: Long): Long = Instant.ofEpochMilli(t).atZone(Days.zone).plusDays(1).toInstant().toEpochMilli()

private fun hm(t: Long): Pair<Int, Int> { val z = Instant.ofEpochMilli(t).atZone(Days.zone); return z.hour to z.minute }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LabelSheet(startId: String, review: Boolean, onDismiss: () -> Unit) {
    val p = LocalP.current
    val context = LocalContext.current
    val snack = LocalSnack.current
    val v = Store.version.collectAsState().value
    var cur by remember { mutableStateOf(startId) }
    var mode by remember { mutableStateOf(0) } // 0 label, 1 time, 2 split
    var q by remember { mutableStateOf("") }
    var pinNew by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val skipped = remember { mutableSetOf<String>() }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = rememberNow()

    val s = Store.segment(cur)
    if (s == null) { androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }; return }
    val dayFrom = Days.startOf(Days.dateOf(s.start))
    val dayTo = Days.startOf(Days.dateOf(s.start).plusDays(1))

    fun nextUnlabeled() {
        val unlabeled = Store.inRange(dayFrom, dayTo).filter { it.label == null && it.end != null }
        val rest = unlabeled.filter { it.id != cur && it.id !in skipped }
        val n = rest.firstOrNull { it.start > s.start } ?: rest.firstOrNull()
        if (n != null) { cur = n.id; q = ""; mode = 0; err = null; return }
        snack(if (unlabeled.isEmpty()) "Все отрезки дня подписаны" else "Разбор закончен, без подписи осталось: ${unlabeled.size}", null, null)
        onDismiss()
    }

    fun pick(id: String) {
        Store.assign(context, cur, id)
        val name = Store.label(id)?.name ?: ""
        if (review) nextUnlabeled() else { snack("Подписано: $name", null, null); onDismiss() }
    }

    fun create() {
        val name = q.trim()
        if (name.isEmpty()) return
        val l = Store.createLabel(context, name, pinNew)
        q = ""; pinNew = false
        pick(l.id)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = p.bg) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            val e = Store.endOf(s)
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("${Fmt.time(s.start)} – ${if (s.end == null) "сейчас" else Fmt.time(e)}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink, style = Num)
                    Text(Fmt.dur((if (s.end == null) now else e) - s.start) + if (s.end == null) " · идёт" else "", fontSize = 14.sp, color = p.mu)
                }
                if (review) {
                    val left = Store.inRange(dayFrom, dayTo).count { it.label == null && it.end != null }
                    if (left > 0) Box(Modifier.padding(top = 6.dp)) { Pill("осталось $left") }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Закрыть", tint = p.ink) }
            }
            Spacer(Modifier.height(10.dp))

            when (mode) {
                0 -> {
                    OutlinedTextField(
                        value = q, onValueChange = { q = it },
                        placeholder = { Text("Найти или создать подпись") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.sf, focusedContainerColor = p.sf, unfocusedBorderColor = p.ln, focusedBorderColor = p.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            val t = q.trim()
                            val ex = Store.labels.firstOrNull { it.name.equals(t, ignoreCase = true) }
                            if (ex != null) pick(ex.id) else create()
                        })
                    )
                    val query = q.trim()
                    if (query.isNotEmpty()) {
                        val found = Store.labels.filter { it.name.contains(query, ignoreCase = true) }.sortedByDescending { it.created }
                        if (found.isNotEmpty()) {
                            Section("Найдено")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (l in found) LabelChip(l.name, Color(l.color), selected = l.id == s.label) { pick(l.id) }
                            }
                        }
                        if (Store.labels.none { it.name.equals(query, ignoreCase = true) }) {
                            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(p.ink).clickable { create() }.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("＋ Создать «$query»", color = p.bg, fontSize = 15.sp, maxLines = 1) }
                                IconButton(onClick = { pinNew = !pinNew }) { Icon(Icons.Filled.Star, "Сразу закрепить", tint = if (pinNew) p.ac else p.un) }
                                Text("закрепить", fontSize = 13.sp, color = p.mu)
                            }
                        }
                    } else {
                        val cs = remember(v, cur) { chipSets(s) }
                        if (cs.day.isNotEmpty()) {
                            Section("В этот день · ближние по времени первыми")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (id in cs.day) Store.label(id)?.let { l -> LabelChip(l.name, Color(l.color), selected = id == s.label) { pick(id) } }
                            }
                        }
                        if (cs.pinned.isNotEmpty()) {
                            Section("★ Закреплённые")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (id in cs.pinned) Store.label(id)?.let { l -> LabelChip(l.name, Color(l.color), selected = id == s.label) { pick(id) } }
                            }
                        }
                        if (cs.recent.isNotEmpty()) {
                            Section("Недавние")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (id in cs.recent) Store.label(id)?.let { l -> LabelChip(l.name, Color(l.color), selected = id == s.label) { pick(id) } }
                            }
                        }
                        if (cs.day.isEmpty() && cs.pinned.isEmpty() && cs.recent.isEmpty()) Section("Подписей пока нет: введи название выше")
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = p.ln)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (review) {
                            BigButton("Пропустить", Modifier.weight(1f), primary = false) { skipped += cur; nextUnlabeled() }
                            BigButton("Готово", Modifier.weight(1f)) { onDismiss() }
                        } else {
                            BigButton("Время", Modifier.weight(1f), primary = false) { err = null; mode = 1 }
                            BigButton("Разрезать", Modifier.weight(1f), primary = false) { err = null; mode = 2 }
                            if (s.label != null) BigButton("Снять подпись", Modifier.weight(1.2f), primary = false) { Store.assign(context, cur, null) }
                        }
                    }
                }

                1 -> {
                    var start by remember(cur) { mutableStateOf(hm(s.start)) }
                    var end by remember(cur) { mutableStateOf(hm(e)) }
                    var move by remember { mutableStateOf(true) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeField("Начало", start, Modifier.weight(1f)) { start = it }
                        if (s.end != null) TimeField("Конец", end, Modifier.weight(1f)) { end = it }
                        else Column(Modifier.weight(1f)) {
                            Text("Конец", fontSize = 13.sp, color = p.mu)
                            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(p.sf).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                                Text("идёт", color = p.mu, fontSize = 18.sp)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(p.sf).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Двигать и соседние отрезки", color = p.ink)
                            Text("Включено: общая граница сдвигается у обоих, дырок не будет. Выключено: двигается только этот.", fontSize = 13.sp, color = p.mu)
                        }
                        Switch(checked = move, onCheckedChange = { move = it }, colors = SwitchDefaults.colors(checkedTrackColor = p.ac))
                    }
                    err?.let { Text(it, color = p.dg, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Назад", Modifier.weight(1f), primary = false) { mode = 0 }
                        BigButton("Сохранить", Modifier.weight(1f)) {
                            // A time left as it was keeps its exact seconds.
                            val ns = if (start == hm(s.start)) s.start else timeOn(s.start, start.first, start.second)
                            var ne: Long? = if (s.end == null) null else if (end == hm(s.end!!)) s.end else timeOn(s.end!!, end.first, end.second)
                            if (ne != null && ne <= ns) ne = timeOn(ns, end.first, end.second).let { if (it <= ns) nextDay(it) else it }
                            when (val res = Store.editTime(context, cur, ns, ne, move)) {
                                is Result.Ok -> { mode = 0; snack("Время сохранено", null, null) }
                                is Result.Error -> err = res.message
                            }
                        }
                    }
                }

                else -> {
                    val mid = s.start + ((e - s.start) / 2 / MINUTE) * MINUTE
                    var at by remember(cur) { mutableStateOf(hm(mid)) }
                    TimeField("Разрезать в", at, Modifier.fillMaxWidth()) { at = it }
                    Text("Получатся два отрезка. У первого останется подпись, второй будет без подписи. Так чинится забытое нажатие.", fontSize = 13.sp, color = p.mu, modifier = Modifier.padding(top = 8.dp))
                    err?.let { Text(it, color = p.dg, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Назад", Modifier.weight(1f), primary = false) { mode = 0 }
                        BigButton("Разрезать", Modifier.weight(1f)) {
                            var t = timeOn(s.start, at.first, at.second)
                            if (t <= s.start) t = nextDay(t)
                            val id = Store.split(context, cur, t)
                            if (id == null) err = "Точка должна быть внутри отрезка (${Fmt.time(s.start)}–${if (s.end == null) "сейчас" else Fmt.time(e)})"
                            else { snack("Разрезано в ${Fmt.time(t)}", null, null); cur = id; mode = 0 }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, fontSize = 13.sp, color = LocalP.current.mu, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

/** A time button; tapping opens a 24-hour time input. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, value: Pair<Int, Int>, modifier: Modifier = Modifier, onChange: (Pair<Int, Int>) -> Unit) {
    val p = LocalP.current
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, fontSize = 13.sp, color = p.mu)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(p.sf).clickable { open = true }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text("%02d:%02d".format(value.first, value.second), fontSize = 20.sp, color = p.ink, style = Num)
        }
    }
    if (open) {
        val st = rememberTimePickerState(value.first, value.second, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onChange(st.hour to st.minute); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Отмена") } },
            text = { TimeInput(st) }
        )
    }
}
