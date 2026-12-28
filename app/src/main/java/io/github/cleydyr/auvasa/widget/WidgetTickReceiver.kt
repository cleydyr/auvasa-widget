package io.github.cleydyr.auvasa.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import io.github.cleydyr.auvasa.core.RefreshPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Keeps the widget's minutes counting down.
 *
 * The alarm is inexact (no special permission) and never wakes the phone: one that comes due
 * while it sleeps is delivered when it wakes up. Android may delay it, so the 15-minute
 * [WidgetRefreshWorker] stays as a safety net and re-arms it.
 */
class WidgetTickReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        schedule(app)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetRefresher.tick(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("WidgetTick", "Could not refresh the widgets", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Arms the next tick, replacing any pending one; does nothing when no widget is placed. */
        fun schedule(context: Context) {
            val widgets = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, StopWidgetReceiver::class.java))
            if (widgets.isEmpty()) return
            context.getSystemService(AlarmManager::class.java).set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + RefreshPolicy.TICK_SECONDS * 1000,
                pendingIntent(context),
            )
        }

        fun cancel(context: Context) {
            context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
        }

        private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
