package app.simplecut

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContent { SimplestCutTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        Store.autoStop(this)
        // Notifications may have been switched back on in system settings meanwhile.
        Surfaces.refresh(this)
        Store.version.value = Store.version.value + 1
    }
}

/** Shows a short message at the bottom, optionally with one action (like "Вернуть"). */
typealias Snack = (message: String, action: String?, onAction: (() -> Unit)?) -> Unit

val LocalSnack = staticCompositionLocalOf<Snack> { { _, _, _ -> } }

@Stable
class UiState {
    var tab by mutableIntStateOf(0)
    var settings by mutableStateOf(false)
    var day: LocalDate by mutableStateOf(Days.today())
    var sheetSeg: String? by mutableStateOf(null)
    var sheetReview by mutableStateOf(false)
    var statsMode by mutableIntStateOf(0)
    var statsDay: LocalDate by mutableStateOf(Days.today())
    var statsWeek: LocalDate by mutableStateOf(Days.weekStart(Days.today()))
    var rangeFrom: LocalDate by mutableStateOf(Days.today().minusDays(13))
    var rangeTo: LocalDate by mutableStateOf(Days.today())
    fun openSeg(id: String, review: Boolean = false) { sheetSeg = id; sheetReview = review }
}

@Composable
fun AppRoot() {
    val p = LocalP.current
    val ui = remember { UiState() }
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snack: Snack = { msg, action, onAction ->
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(msg, actionLabel = action, duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }

    // Android 13+: ask once for permission to show the lock-screen notification.
    val enableNotif = rememberNotificationEnabler()
    LaunchedEffect(Unit) {
        // Only on the very first launch; later the switch in settings is the way.
        if (Build.VERSION.SDK_INT >= 33 && Store.settings.lockScreen && !Surfaces.canNotify(context) && !askedForNotifications(context)) {
            enableNotif()
        }
    }

    // If the app stayed open past midnight, views that showed "today" move on to the new today.
    val v = Store.version.collectAsState().value
    val shownToday = remember { mutableStateOf(Days.today()) }
    LaunchedEffect(v) {
        val t = Days.today()
        val old = shownToday.value
        if (t != old) {
            if (ui.day == old) ui.day = t
            if (ui.statsDay == old) ui.statsDay = t
            if (ui.statsWeek == Days.weekStart(old)) ui.statsWeek = Days.weekStart(t)
            if (ui.rangeTo == old) { ui.rangeFrom = ui.rangeFrom.plusDays(java.time.temporal.ChronoUnit.DAYS.between(old, t)); ui.rangeTo = t }
            shownToday.value = t
        }
    }

    BackHandler(enabled = ui.settings) { ui.settings = false }
    BackHandler(enabled = !ui.settings && ui.tab != 0) { ui.tab = 0 }

    CompositionLocalProvider(LocalSnack provides snack) {
        Scaffold(
            containerColor = p.bg,
            snackbarHost = { SnackbarHost(host) },
            topBar = {
                Row(
                    Modifier.fillMaxWidth().background(p.bg).statusBarsPadding().height(58.dp).padding(start = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (ui.settings) {
                        IconButton(onClick = { ui.settings = false }) { Icon(Icons.Filled.ArrowBack, "Назад", tint = p.ink) }
                    } else Box(Modifier.width(12.dp))
                    Text(
                        if (ui.settings) "Настройки" else listOf("SimplestCut", "День", "Статистика")[ui.tab],
                        fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f)
                    )
                    if (!ui.settings) IconButton(onClick = { ui.settings = true }) { Icon(Icons.Filled.Settings, "Настройки", tint = p.ink) }
                }
            },
            bottomBar = {
                if (!ui.settings) {
                    Column(Modifier.background(p.bg).navigationBarsPadding()) {
                        HorizontalDivider(color = p.ln)
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Сейчас", "День", "Статистика").forEachIndexed { i, name ->
                                val on = ui.tab == i
                                Column(
                                    Modifier.weight(1f).clickable {
                                        if (i == 1 && ui.tab != 1) ui.day = Days.today()
                                        ui.tab = i
                                    }.padding(top = 8.dp, bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Box(
                                        Modifier.size(56.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(if (on) p.sf2 else p.bg),
                                        contentAlignment = Alignment.Center
                                    ) { NavIcon(i, if (on) p.ink else p.mu) }
                                    Text(name, fontSize = 12.sp, color = if (on) p.ink else p.mu, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when {
                    ui.settings -> SettingsScreen()
                    ui.tab == 0 -> NowScreen(ui)
                    ui.tab == 1 -> DayScreen(ui)
                    else -> StatsScreen(ui)
                }
            }
        }
        ui.sheetSeg?.let { id ->
            androidx.compose.runtime.key(id) {
                LabelSheet(id, ui.sheetReview, onDismiss = { ui.sheetSeg = null })
            }
        }
    }
}
