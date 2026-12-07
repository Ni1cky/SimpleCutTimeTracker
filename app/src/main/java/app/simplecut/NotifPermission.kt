package app.simplecut

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private const val PREFS = "ui"
private const val KEY_ASKED = "asked_notif"

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

fun askedForNotifications(context: Context) = context.getSharedPreferences(PREFS, 0).getBoolean(KEY_ASKED, false)

/**
 * Returns an action that turns notifications on by the only route that still works:
 * the system dialog while Android still shows it, otherwise the app's notification settings.
 * After two refusals Android stops showing the dialog, and asking again silently does nothing.
 */
@Composable
fun rememberNotificationEnabler(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        context.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY_ASKED, true).apply()
        Surfaces.refresh(context)
        Store.version.value = Store.version.value + 1
    }
    return enabler@{
        if (Surfaces.canNotify(context)) { Surfaces.refresh(context); return@enabler }
        val permissionMissing = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!permissionMissing) { Surfaces.openNotificationSettings(context); return@enabler }
        val activity = context.findActivity()
        val dialogStillShown = !askedForNotifications(context) ||
            (activity != null && activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        if (dialogStillShown) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else Surfaces.openNotificationSettings(context)
    }
}
