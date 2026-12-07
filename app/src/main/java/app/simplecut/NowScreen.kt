package app.simplecut

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NowScreen(ui: UiState) {
    val p = LocalP.current
    val context = LocalContext.current
    val view = LocalView.current
    val snack = LocalSnack.current
    val v = Store.version.collectAsState().value
    val armed = Store.isArmed()
    val now = rememberNow(if (armed) 50L else 1000L)
    val r = Store.running()
    val today = Days.today()
    val dayFrom = Days.startOf(today)
    val dayTo = Days.startOf(today.plusDays(1))

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        // status
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (r != null) "Идёт отрезок" else "Таймер остановлен", fontSize = 14.sp, color = p.mu)
            Text(
                if (r != null) Fmt.clock(now - r.start) else "0:00:00",
                fontSize = 56.sp, fontWeight = FontWeight.Bold, color = if (r != null) p.ink else p.mu, style = Num, lineHeight = 60.sp
            )
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r != null) {
                    Text("с ${Fmt.time(r.start)}" + if (r.start < dayFrom) " вчера" else "", fontSize = 14.sp, color = p.mu)
                    val l = Store.label(r.label)
                    LabelChip(l?.name ?: "подписать", l?.let { Color(it.color) }, dashed = l == null) { ui.openSeg(r.id) }
                } else Text("Нажми круг, чтобы начать отрезок", fontSize = 14.sp, color = p.mu)
            }
        }

        // the cut button
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp), contentAlignment = Alignment.Center) {
            val d = minOf(maxWidth * 0.78f, 300.dp)
            val src = remember { MutableInteractionSource() }
            val pressed by src.collectIsPressedAsState()
            Box(Modifier.size(d, d + 10.dp)) {
                Box(Modifier.size(d).offset(y = 10.dp).clip(CircleShape).background(p.acDark))
                Box(
                    Modifier
                        .size(d)
                        .offset(y = if (pressed) 8.dp else 0.dp)
                        .clip(CircleShape)
                        .background(p.ac)
                        .clickable(interactionSource = src, indication = null, role = Role.Button) {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            val had = Store.running() != null
                            val t = Store.cut(context)
                            snack(if (had) "Граница в ${Fmt.time(t)} · новый отрезок пошёл" else "Отрезок начат в ${Fmt.time(t)}", null, null)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (r != null) "Отрезать" else "Начать", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(if (r != null) "и начать новый отрезок" else "новый отрезок", color = Color.White.copy(alpha = .9f), fontSize = 14.sp)
                    }
                }
            }
        }

        StopStrip(now)

        // label the running one right now, if wanted
        if (r != null && r.label == null) {
            val cs = remember(v, r.id) { chipSets(r) }
            val ids = (cs.day + cs.pinned).take(8)
            if (ids.isNotEmpty()) Card(title = "Подписать текущий сейчас (можно и потом)") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (id in ids) {
                        val l = Store.label(id) ?: continue
                        LabelChip(l.name, Color(l.color)) {
                            Store.assign(context, r.id, id)
                            snack("Текущий отрезок: ${l.name}", null, null)
                        }
                    }
                }
            }
        }

        // the one that just ended
        Store.previous()?.let { prev ->
            val l = Store.label(prev.label)
            Card(title = "Предыдущий отрезок") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val pd = Days.dateOf(prev.start)
                    val prefix = if (pd == today) "" else if (pd == today.minusDays(1)) "вчера " else Fmt.dayShort(pd) + " "
                    Text("$prefix${Fmt.time(prev.start)}–${Fmt.time(prev.end!!)}", fontWeight = FontWeight.SemiBold, style = Num, color = p.ink)
                    Text("  · ${Fmt.dur(prev.end!! - prev.start)}", color = p.mu, modifier = Modifier.weight(1f))
                    LabelChip(l?.name ?: "подписать", l?.let { Color(it.color) }, dashed = l == null) { ui.openSeg(prev.id) }
                }
            }
        }

        // today
        val unl = Store.inRange(dayFrom, dayTo).count { it.label == null && it.end != null }
        Card(title = "Сегодня") {
            Tape(dayFrom, dayTo, now)
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickable { ui.day = today; ui.tab = 1 },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (unl > 0) "Разобрать день" else "Открыть день", fontWeight = FontWeight.SemiBold, color = p.ink)
                if (unl > 0) Text(
                    "$unl без подписи", color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.ac).padding(horizontal = 7.dp, vertical = 1.dp)
                )
                Text("→", color = p.ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** "Стоп": the first press arms it for a few seconds, the second one stops. */
@Composable
fun StopStrip(now: Long) {
    val p = LocalP.current
    val context = LocalContext.current
    val view = LocalView.current
    val snack = LocalSnack.current
    val r = Store.running()
    // [now] only drives the redraw; the decision uses the same clock as Store.
    val t = maxOf(now, 0L).let { Store.now() }
    val armed = r != null && t < Store.armedUntil
    val frac = if (armed) ((Store.armedUntil - t).toFloat() / (Store.settings.stopWindowSec * 1000f)).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (armed) p.dg.copy(alpha = .10f) else p.sf)
            .border(if (armed) 2.dp else 1.5.dp, if (armed) p.dg else p.ln, RoundedCornerShape(14.dp))
            .clickable(enabled = r != null, role = Role.Button) {
                val stopped = Store.stopTap(context)
                view.performHapticFeedback(if (stopped) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
                if (stopped) {
                    val s = Store.previous()
                    if (s != null) snack("Остановлено в ${Fmt.time(s.end!!)} · ${Fmt.dur(s.end!! - s.start)}", null, null)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (armed) {
            Text("Нажми ещё раз, чтобы остановить", color = p.dg, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(4.dp).background(p.dg))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(if (r != null) p.ink else p.mu))
                Spacer(Modifier.width(8.dp))
                Text("Стоп", fontWeight = FontWeight.SemiBold, color = if (r != null) p.ink else p.mu)
            }
        }
    }
}

@Suppress("unused")
private fun Modifier.fullHeight() = this.fillMaxHeight()
