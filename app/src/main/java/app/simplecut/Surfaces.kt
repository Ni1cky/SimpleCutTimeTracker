package app.simplecut

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.RemoteViews

const val ACTION_CUT = "app.simplecut.CUT"
const val ACTION_STOP = "app.simplecut.STOP"
const val ACTION_AUTOSTOP = "app.simplecut.AUTOSTOP"
const val ACTION_NOTIF_GONE = "app.simplecut.NOTIF_GONE"

/** Keeps the home-screen widget and the lock-screen notification in step with the data. */
object Surfaces {
    private const val CHANNEL = "controls"
    private const val NOTIF_ID = 1

    fun refresh(context: Context) {
        val c = context.applicationContext
        try { updateWidgets(c) } catch (_: Exception) {}
        try { updateNotification(c) } catch (_: Exception) {}
    }

    private fun pi(context: Context, action: String, code: Int): PendingIntent {
        val i = Intent(context, ActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun openApp(context: Context): PendingIntent {
        val i = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 10, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun statusLine(): String {
        val r = Store.running() ?: return "Таймер остановлен"
        val name = Store.label(r.label)?.name ?: "без подписи"
        return "$name · с ${Fmt.time(r.start)}"
    }

    private fun fillControls(rv: RemoteViews, context: Context, widget: Boolean) {
        val r = Store.running()
        val armed = Store.isArmed()
        rv.setTextViewText(R.id.cut, if (r != null) "Отрезать" else "Начать")
        rv.setOnClickPendingIntent(R.id.cut, pi(context, ACTION_CUT, 1))
        rv.setOnClickPendingIntent(R.id.stop, pi(context, ACTION_STOP, 2))
        rv.setTextViewText(R.id.stop, if (armed) "Ещё раз — стоп" else "■  Стоп")
        val bg = when {
            armed -> R.drawable.stop_armed
            widget -> R.drawable.stop_bg_w
            else -> R.drawable.stop_bg_n
        }
        rv.setInt(R.id.stop, "setBackgroundResource", bg)
        val text = when {
            armed -> context.getColor(R.color.stop_red)
            r == null -> context.getColor(if (widget) R.color.w_text_off else R.color.n_text_off)
            else -> context.getColor(if (widget) R.color.w_text else R.color.n_text)
        }
        rv.setTextColor(R.id.stop, text)
        rv.setBoolean(R.id.stop, "setEnabled", r != null)
    }

    // ---------- widget ----------

    fun updateWidgets(context: Context) {
        val m = AppWidgetManager.getInstance(context)
        val ids = m.getAppWidgetIds(ComponentName(context, Widget::class.java))
        if (ids.isEmpty()) return
        val rv = RemoteViews(context.packageName, R.layout.widget)
        val r = Store.running()
        rv.setTextViewText(R.id.status, statusLine())
        if (r != null) {
            rv.setViewVisibility(R.id.timer, View.VISIBLE)
            rv.setChronometer(R.id.timer, SystemClock.elapsedRealtime() - (Store.now() - r.start), null, true)
        } else {
            rv.setChronometer(R.id.timer, SystemClock.elapsedRealtime(), null, false)
            rv.setViewVisibility(R.id.timer, View.GONE)
        }
        rv.setOnClickPendingIntent(R.id.status, openApp(context))
        fillControls(rv, context, widget = true)
        m.updateAppWidget(ids, rv)
    }

    // ---------- notification ----------

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        // Default importance (not "silent") so that it shows on the lock screen; no sound, no vibration.
        val ch = NotificationChannel(CHANNEL, "Кнопки на экране блокировки", NotificationManager.IMPORTANCE_DEFAULT)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.setShowBadge(false)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    /** True only when the notification can really be shown: permission, app switch and our channel all allow it. */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannel(CHANNEL)
        return ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Opens the system page where the user can turn our notifications back on. */
    fun openNotificationSettings(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        ensureChannel(context)
        val channelOff = nm.areNotificationsEnabled() && (nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE)
        val i = if (channelOff)
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL)
        else
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(i) } catch (_: Exception) {
            try {
                context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }

    fun updateNotification(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!Store.settings.lockScreen || !canNotify(context)) { nm.cancel(NOTIF_ID); return }
        ensureChannel(context)
        val r = Store.running()
        val small = RemoteViews(context.packageName, R.layout.notif)
        fillControls(small, context, widget = false)
        val b = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (r != null) "Идёт отрезок" else "Таймер остановлен")
            .setSubText(if (r != null) statusLine() else null)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(small)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))
            .setDeleteIntent(pi(context, ACTION_NOTIF_GONE, 3))
            .setColor(0xFFE8501A.toInt())
        if (r != null) b.setUsesChronometer(true).setWhen(r.start).setShowWhen(true) else b.setShowWhen(false)
        nm.notify(NOTIF_ID, b.build())
    }
}

/** Taps from the widget and the notification, the auto-stop alarm and phone start-up. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        when (intent.action) {
            ACTION_CUT -> { Store.cut(context); buzz(context, 30) }
            ACTION_STOP -> {
                val stopped = Store.stopTap(context)
                buzz(context, if (stopped) 60 else 15)
                if (!stopped && Store.isArmed()) {
                    // Put the button back after the window; goAsync keeps the receiver alive for it.
                    // Store puts the button back itself; goAsync only keeps the process alive meanwhile.
                    val pending = goAsync()
                    Handler(Looper.getMainLooper()).postDelayed({
                        Store.disarm(context)
                        pending.finish()
                    }, Store.settings.stopWindowSec * 1000L + 300)
                }
            }
            // An alarm can come a little early; then simply wait for the next one.
            ACTION_AUTOSTOP -> if (!Store.autoStop(context)) Alarms.scheduleAutoStop(context)
            ACTION_NOTIF_GONE -> Surfaces.updateNotification(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Store.autoStop(context)
                Surfaces.refresh(context)
                Alarms.scheduleAutoStop(context)
            }
        }
    }

    private fun buzz(context: Context, ms: Long) {
        try {
            val v = context.getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}

class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Store.init(context)
        Store.autoStop(context, save = true)
        Surfaces.updateWidgets(context)
    }
}

object Alarms {
    private fun pi(context: Context) = PendingIntent.getBroadcast(
        context, 20, Intent(context, ActionReceiver::class.java).setAction(ACTION_AUTOSTOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Wakes up around the limit; the stop itself is always written at exactly start + limit. */
    fun scheduleAutoStop(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val r = Store.running()
        if (r == null) { am.cancel(pi(context)); return }
        val at = r.start + Store.settings.autoStopHours * HOUR
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(context)) } catch (_: Exception) {}
    }

    fun cancelAutoStop(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pi(context))
    }
}
