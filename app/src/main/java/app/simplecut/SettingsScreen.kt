package app.simplecut

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val p = LocalP.current
    val context = LocalContext.current
    val snack = LocalSnack.current
    val v = Store.version.collectAsState().value
    var labOpen by remember { mutableStateOf(false) }
    var lq by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Label?>(null) }
    var coloring by remember { mutableStateOf<Label?>(null) }
    var win by remember { mutableFloatStateOf(Store.settings.stopWindowSec.toFloat()) }
    var auto by remember { mutableFloatStateOf(Store.settings.autoStopHours.toFloat()) }
    val enableNotif = rememberNotificationEnabler()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(Store.csv().toByteArray(Charsets.UTF_8)) }
                snack("Сохранено", null, null)
            } catch (e: Exception) { snack("Не удалось сохранить файл", null, null) }
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
        H("Кнопка «Стоп»")
        Item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Окно для второго нажатия", Modifier.weight(1f), color = p.ink)
                Text("${win.roundToInt()} с", fontWeight = FontWeight.SemiBold, color = p.ink, style = Num)
            }
            Slider(
                value = win, onValueChange = { win = it }, valueRange = 1f..6f, steps = 4,
                onValueChangeFinished = { Store.updateSettings(context) { stopWindowSec = win.roundToInt() } },
                colors = SliderDefaults.colors(thumbColor = p.ac, activeTrackColor = p.ac)
            )
            Note("Первое нажатие на «Стоп» взводит кнопку, второе в течение этого времени останавливает. Так же в виджете и в уведомлении.")
        }

        H("Защита от забывания")
        Item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Автостоп отрезка через", Modifier.weight(1f), color = p.ink)
                Text("${auto.roundToInt()} ч", fontWeight = FontWeight.SemiBold, color = p.ink, style = Num)
            }
            Slider(
                value = auto, onValueChange = { auto = it }, valueRange = 4f..48f, steps = 43,
                onValueChangeFinished = { Store.updateSettings(context) { autoStopHours = auto.roundToInt() } },
                colors = SliderDefaults.colors(thumbColor = p.ac, activeTrackColor = p.ac)
            )
            Note("Отрезок, который идёт дольше, закрывается ровно на этой отметке.")
        }

        H("Экран блокировки и виджет")
        Item {
            val allowed = v >= 0 && Surfaces.canNotify(context)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Кнопки в уведомлении и на экране блокировки", Modifier.weight(1f), color = p.ink)
                Switch(
                    checked = Store.settings.lockScreen,
                    onCheckedChange = { on ->
                        Store.updateSettings(context) { lockScreen = on }
                        if (on && !Surfaces.canNotify(context)) enableNotif()
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = p.ac)
                )
            }
            Note("Постоянное уведомление с таймером, кнопкой «Отрезать» и «Стоп». Работает без разблокировки. Убрать его можно только этим переключателем: смахнуть закреплённое уведомление Android не даёт.")
            if (Store.settings.lockScreen && !allowed) {
                Spacer(Modifier.height(8.dp))
                Text("Уведомления для SimplestCut выключены в системе, поэтому кнопок сейчас нет.", fontSize = 14.sp, color = p.dg)
                Spacer(Modifier.height(8.dp))
                BigButton("Включить уведомления", Modifier.fillMaxWidth()) { enableNotif() }
                Note("Если откроются системные настройки, включи там уведомления и вернись в приложение.")
            }
            Spacer(Modifier.height(8.dp))
            BigButton("Не давать системе усыплять приложение", Modifier.fillMaxWidth(), primary = false) {
                try { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {}
            }
            Note("Найди в списке SimplestCut и выбери «Не оптимизировать». Нажатия записываются в любом случае, но так таймер в уведомлении не отстаёт.")
            Spacer(Modifier.height(6.dp))
            Note("Виджет: долго нажми на пустое место рабочего стола → Виджеты → SimplestCut.")
        }

        H("Подписи")
        Item {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { labOpen = !labOpen },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Все подписи · ${Store.labels.size}", color = p.ink)
                    Text("закреплено ${Store.labels.count { it.pinned }}", fontSize = 13.sp, color = p.mu)
                }
                Icon(if (labOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (labOpen) "Свернуть" else "Развернуть", tint = p.ink)
            }
            if (labOpen) {
                OutlinedTextField(
                    value = lq, onValueChange = { lq = it }, placeholder = { Text("Поиск по подписям") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.bg, focusedContainerColor = p.bg, unfocusedBorderColor = p.ln, focusedBorderColor = p.ink)
                )
                val counts = remember(v) { Store.segments.groupingBy { it.label }.eachCount() }
                val q = lq.trim()
                val found = Store.labels.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                val pinned = found.filter { it.pinned }.sortedByDescending { it.created }
                val rest = found.filter { !it.pinned }.sortedByDescending { it.created }
                if (found.isEmpty()) Note(if (Store.labels.isEmpty()) "Подписей пока нет. Они появятся, когда подпишешь первый отрезок." else "Ничего не найдено")
                if (pinned.isNotEmpty()) { Sub("★ Закреплённые"); pinned.forEach { LabelRow(it, counts[it.id] ?: 0, { renaming = it }, { coloring = it }) } }
                if (rest.isNotEmpty()) { Sub("Остальные"); rest.forEach { LabelRow(it, counts[it.id] ?: 0, { renaming = it }, { coloring = it }) } }
                Spacer(Modifier.height(6.dp))
                Note("Сверху закреплённые, ниже остальные; внутри групп новые выше старых. Звёздочка закрепляет: подпись всегда видна при выборе. Нажми на кружок, чтобы сменить цвет, на название, чтобы переименовать.")
            }
        }

        H("Данные")
        Item {
            BigButton("Экспорт в CSV", Modifier.fillMaxWidth(), primary = false) { export.launch("simplestcut.csv") }
            Note("Все отрезки одним файлом: начало, конец, длительность, подпись. Данные хранятся только на этом телефоне.")
        }
    }

    coloring?.let { l ->
        AlertDialog(
            onDismissRequest = { coloring = null },
            title = { Text("Цвет: ${l.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in PICKER_COLORS.toList().chunked(6)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in row) {
                                val chosen = c == l.color
                                Box(
                                    Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                                        .then(if (chosen) Modifier.border(3.dp, p.ink, CircleShape) else Modifier)
                                        .clickable { Store.setColor(context, l.id, c); coloring = null },
                                    contentAlignment = Alignment.Center
                                ) { if (chosen) Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White)) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { coloring = null }) { Text("Отмена") } }
        )
    }

    renaming?.let { l ->
        var name by remember(l.id) { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Переименовать") },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
            },
            confirmButton = { TextButton(onClick = { Store.rename(context, l.id, name); renaming = null }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun LabelRow(l: Label, count: Int, onRename: () -> Unit, onColor: () -> Unit) {
    val p = LocalP.current
    val context = LocalContext.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            // the colour dot: tap to change the colour
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { onColor() }, contentAlignment = Alignment.Center) { Dot(Color(l.color), 24) }
            Text(l.name, Modifier.weight(1f).clickable { onRename() }.padding(horizontal = 12.dp, vertical = 10.dp), color = p.ink, fontSize = 16.sp)
            Text("$count", fontSize = 13.sp, color = p.mu, style = Num)
            IconButton(onClick = { Store.setPinned(context, l.id, !l.pinned) }) {
                Icon(Icons.Filled.Star, if (l.pinned) "Открепить" else "Закрепить", tint = if (l.pinned) p.ac else p.un)
            }
        }
        HorizontalDivider(color = p.ln)
    }
}

@Composable private fun H(t: String) = Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = LocalP.current.mu, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
@Composable private fun Sub(t: String) = Text(t, fontSize = 13.sp, color = LocalP.current.mu, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
@Composable private fun Note(t: String) = Text(t, fontSize = 13.sp, color = LocalP.current.mu, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun Item(content: @Composable () -> Unit) {
    val p = LocalP.current
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(p.sf).padding(horizontal = 14.dp, vertical = 12.dp)) { content() }
}

