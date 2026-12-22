package io.github.cleydyr.auvasa.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.cleydyr.auvasa.repository
import java.util.concurrent.TimeUnit

/** Fetches arrivals for every placed stop widget and redraws them. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val manager = GlanceAppWidgetManager(context)
        val ids = manager.getGlanceIds(StopWidget::class.java)
        if (ids.isEmpty()) return Result.success()

        val repository = context.repository
        if (!repository.hasStaticData()) {
            runCatching { repository.updateStaticData() }
        }

        var forceRefresh = true
        for (id in ids) {
            val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
            val stops = WidgetStops.read(prefs)
            if (stops.isEmpty()) continue
            // The realtime feed is cached for a few seconds, so only the first stop downloads it.
            val results = stops.associate { stop ->
                stop.id to runCatching { repository.arrivals(stop.id, forceRefresh = forceRefresh) }
                    .onSuccess { forceRefresh = false }
                    .getOrNull()
            }
            updateAppWidgetState(context, id) { state ->
                state[WidgetKeys.ARRIVALS] = WidgetArrivalCodec.encode(results)
                val ok = results.values.filterNotNull()
                when {
                    ok.isEmpty() -> state[WidgetKeys.STATUS] = "error"
                    ok.any { !it.realtimeOk } -> state[WidgetKeys.STATUS] = "nort"
                    else -> state.remove(WidgetKeys.STATUS)
                }
                if (ok.isNotEmpty()) state[WidgetKeys.UPDATED_AT] = System.currentTimeMillis()
            }
            StopWidget().update(context, id)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "widget-refresh-periodic"
        private const val NOW = "widget-refresh-now"

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Refresh as soon as possible (tap on the widget, new widget placed). */
        fun refreshNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        /** Android allows periodic work every 15 minutes at most; tap the widget for fresher data. */
        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }
    }
}
