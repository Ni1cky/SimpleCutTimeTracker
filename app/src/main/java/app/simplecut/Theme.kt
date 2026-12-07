package app.simplecut

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class Palette(
    val bg: Color, val sf: Color, val sf2: Color, val ink: Color, val mu: Color, val ln: Color,
    val ac: Color, val acDark: Color, val dg: Color, val un: Color, val un2: Color
)

private val Light = Palette(
    bg = Color(0xFFFFFFFF), sf = Color(0xFFF2F3F5), sf2 = Color(0xFFE6E7EB), ink = Color(0xFF111214),
    mu = Color(0xFF585C64), ln = Color(0xFFDFE1E5), ac = Color(0xFFE8501A), acDark = Color(0xFF9C3510),
    dg = Color(0xFFC8231A), un = Color(0xFFA9ADB5), un2 = Color(0xFFC9CCD2)
)
private val Dark = Palette(
    bg = Color(0xFF111214), sf = Color(0xFF1B1C20), sf2 = Color(0xFF26282D), ink = Color(0xFFF1F2F4),
    mu = Color(0xFFA4A8B0), ln = Color(0xFF30323A), ac = Color(0xFFFF6A33), acDark = Color(0xFFA8411B),
    dg = Color(0xFFFF5B50), un = Color(0xFF5D616B), un2 = Color(0xFF454850)
)

val LocalP = staticCompositionLocalOf { Light }

@Composable
fun SimplestCutTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(
        primary = p.ac, onPrimary = Color.White, background = p.bg, surface = p.bg, onSurface = p.ink,
        onBackground = p.ink, surfaceVariant = p.sf, onSurfaceVariant = p.mu, outline = p.ln, error = p.dg,
        surfaceContainerLow = p.bg, surfaceContainer = p.sf, surfaceContainerHigh = p.sf, inverseSurface = p.ink, inverseOnSurface = p.bg,
        inversePrimary = p.ac, secondaryContainer = p.sf2, onSecondaryContainer = p.ink
    ) else lightColorScheme(
        primary = p.ac, onPrimary = Color.White, background = p.bg, surface = p.bg, onSurface = p.ink,
        onBackground = p.ink, surfaceVariant = p.sf, onSurfaceVariant = p.mu, outline = p.ln, error = p.dg,
        surfaceContainerLow = p.bg, surfaceContainer = p.sf, surfaceContainerHigh = p.sf, inverseSurface = p.ink, inverseOnSurface = p.bg,
        inversePrimary = p.ac, secondaryContainer = p.sf2, onSecondaryContainer = p.ink
    )
    CompositionLocalProvider(LocalP provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Wall-clock time that updates on its own every [periodMs]. */
@Composable
fun rememberNow(periodMs: Long = 1000L): Long {
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            t = System.currentTimeMillis()
            delay(periodMs - (System.currentTimeMillis() % periodMs) + 5)
        }
    }
    return t
}

val Num = TextStyle(fontFeatureSettings = "tnum")

fun labelColor(id: String?): Color? = Store.label(id)?.let { Color(it.color) }

/** Diagonal stripes: how time without a label looks everywhere. */
fun DrawScope.hatch(topLeft: Offset, size: Size, a: Color, b: Color) {
    drawRect(b, topLeft, size)
    clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
        val step = 8.dp.toPx()
        var x = topLeft.x - size.height
        while (x < topLeft.x + size.width) {
            drawLine(a, Offset(x, topLeft.y + size.height), Offset(x + size.height, topLeft.y), strokeWidth = step / 2)
            x += step
        }
    }
}

@Composable
fun Dot(color: Color?, size: Int = 12) {
    val p = LocalP.current
    if (color != null) Box(Modifier.size(size.dp).clip(CircleShape).background(color))
    else Canvas(Modifier.size(size.dp).clip(CircleShape)) { hatch(Offset.Zero, this.size, p.un, p.un2) }
}

/** A rounded label chip. [dashed] is the "add a label" look. */
@Composable
fun LabelChip(text: String, color: Color?, selected: Boolean = false, dashed: Boolean = false, onClick: () -> Unit) {
    val p = LocalP.current
    Row(
        Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(p.bg)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.ink else p.ln), RoundedCornerShape(19.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Dot(color)
        Text(text, fontSize = 15.sp, color = if (dashed) p.mu else p.ink, maxLines = 1)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, title: String? = null, content: @Composable () -> Unit) {
    val p = LocalP.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.sf)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (title != null) {
            Text(title, fontSize = 14.sp, color = p.mu)
            Spacer(Modifier.height(6.dp))
        }
        content()
    }
}

/** A day as one horizontal band from 00:00 to 24:00. */
@Composable
fun Tape(from: Long, to: Long, now: Long) {
    val p = LocalP.current
    val segs = Store.inRange(from, to).map { Triple(maxOf(it.start, from), minOf(Store.endOf(it), to), labelColor(it.label)) }
    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, p.ln, RoundedCornerShape(8.dp))
                .background(p.bg)
                .clipToBounds()
        ) {
            val span = (to - from).toFloat()
            for ((s0, s1, c) in segs) {
                val x0 = (s0 - from) / span * size.width
                val w = maxOf(1.5f, (s1 - s0) / span * size.width)
                if (c != null) drawRect(c, Offset(x0, 0f), Size(w, size.height)) else hatch(Offset(x0, 0f), Size(w, size.height), p.un, p.un2)
            }
            if (now in (from + 1) until to) {
                val x = (now - from) / span * size.width
                drawRect(p.ink, Offset(x - 1f, 0f), Size(2.dp.toPx(), size.height))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (h in listOf("0", "6", "12", "18", "24")) Text(h, fontSize = 12.sp, color = p.mu)
        }
    }
}

/** Simple outline icons drawn in code, so no icon library is needed for them. */
@Composable
fun NavIcon(kind: Int, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.width
        val w = 2.dp.toPx()
        when (kind) {
            0 -> {
                drawCircle(color, s * 0.36f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawCircle(color, s * 0.13f, center)
            }
            1 -> {
                drawLine(color, Offset(s * .15f, s * .25f), Offset(s * .85f, s * .25f), w)
                drawLine(color, Offset(s * .15f, s * .5f), Offset(s * .85f, s * .5f), w)
                drawLine(color, Offset(s * .15f, s * .75f), Offset(s * .6f, s * .75f), w)
            }
            else -> {
                drawLine(color, Offset(s * .22f, s * .85f), Offset(s * .22f, s * .45f), w * 1.2f)
                drawLine(color, Offset(s * .5f, s * .85f), Offset(s * .5f, s * .15f), w * 1.2f)
                drawLine(color, Offset(s * .78f, s * .85f), Offset(s * .78f, s * .55f), w * 1.2f)
            }
        }
    }
}

@Composable
fun Pill(text: String) {
    val p = LocalP.current
    Text(
        text, fontSize = 12.sp, color = p.ink,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.sf).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalP.current
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (!enabled) p.sf else if (primary) p.ink else p.sf)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (!enabled) p.mu else if (primary) p.bg else p.ink, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium, fontSize = 15.sp)
    }
}

@Composable
fun SquareBox(content: @Composable (Float) -> Unit) {
    BoxWithConstraints { content(maxWidth.value) }
}
