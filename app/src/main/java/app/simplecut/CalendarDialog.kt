package app.simplecut

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate

enum class CalKind { Day, Week, Range }

/** Month grid. Day: one tap. Week: any day of the week. Range: first day, then last day. */
@Composable
fun CalendarDialog(kind: CalKind, selA: LocalDate, selB: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val p = LocalP.current
    val today = Days.today()
    var month by remember { mutableStateOf(selA.withDayOfMonth(1)) }
    var first by remember { mutableStateOf<LocalDate?>(null) }
    val hasData = remember { Store.segments.map { Days.dateOf(it.start) }.toSet() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = p.bg) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Прошлый месяц", tint = p.ink) }
                    Text(Fmt.month(month), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = p.ink)
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowRight, "Следующий месяц", tint = p.ink) }
                }
                Text(
                    when (kind) {
                        CalKind.Day -> "Выбери день"
                        CalKind.Week -> "Выбери любой день недели"
                        CalKind.Range -> if (first == null) "Выбери первый день периода" else "Теперь последний день"
                    },
                    fontSize = 13.sp, color = p.mu, modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                )
                Row(Modifier.fillMaxWidth()) {
                    for (w in listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")) Text(w, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = p.mu)
                }
                val start = Days.weekStart(month)
                for (week in 0 until 6) {
                    val rowStart = start.plusDays(week * 7L)
                    if (week == 5 && rowStart.month != month.month) break
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until 7) {
                            val d = rowStart.plusDays(i.toLong())
                            val future = d.isAfter(today)
                            val sel: Boolean
                            val inside: Boolean
                            when (kind) {
                                CalKind.Day -> { sel = d == selA; inside = false }
                                CalKind.Week -> { sel = false; inside = !d.isBefore(selA) && d.isBefore(selA.plusDays(7)) }
                                CalKind.Range -> {
                                    val f = first
                                    if (f != null) { sel = d == f; inside = false }
                                    else { sel = d == selA || d == selB; inside = selB != null && d.isAfter(selA) && d.isBefore(selB) }
                                }
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (sel) p.ink else if (inside) p.sf2 else p.bg)
                                    .then(if (d == today && !sel) Modifier.border(1.5.dp, p.ln, RoundedCornerShape(12.dp)) else Modifier)
                                    .clickable(enabled = !future) {
                                        when (kind) {
                                            CalKind.Day, CalKind.Week -> onPick(d, d)
                                            CalKind.Range -> {
                                                val f = first
                                                if (f == null) first = d
                                                else if (f.isBefore(d)) onPick(f, d) else onPick(d, f)
                                            }
                                        }
                                    }
                                    .alpha(if (future) .35f else if (d.month != month.month) .5f else 1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${d.dayOfMonth}", color = if (sel) p.bg else p.ink, style = Num)
                                if (d in hasData) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp).clip(CircleShape).background(p.ac))
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(top = 6.dp)) { Text("Отмена", color = p.ink) }
            }
        }
    }
}
