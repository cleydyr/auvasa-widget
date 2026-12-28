package io.github.cleydyr.auvasa.widget

import android.content.Context
import android.os.PowerManager
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.github.cleydyr.auvasa.core.RefreshPolicy
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Fetches arrivals and redraws every placed stop widget. */
object WidgetRefresher {
    private val mutex = Mutex()

    // Lost when the process dies, which only means one early request.
    private var lastAttempt: Long? = null
    private var failures = 0

    /** Called every minute: always counts down, and queries AUVASA when [RefreshPolicy] allows it. */
    suspend fun tick(context: Context) {
        // A refresh already running will redraw everything; a broadcast must not wait for it.
        if (!mutex.tryLock()) return
        try {
            tickLocked(context)
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun tickLocked(context: Context) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis() / 1000
        val nextBus = ids.flatMap { id ->
            WidgetArrivalCodec.decode(state(context, id)[WidgetKeys.ARRIVALS]).values
                .flatMap { it.arrivals }.map { it.epochSeconds }
        }.filter { it >= now }.minOrNull()
        val power = context.getSystemService(PowerManager::class.java)

        val fetch = context.repository.hasStaticData() && RefreshPolicy.shouldFetch(
            now = now,
            lastAttempt = lastAttempt,
            failures = failures,
            nextBus = nextBus,
            screenOn = power.isInteractive,
            powerSave = power.isPowerSaveMode,
        )
        if (fetch) fetchAndDraw(context, ids) else ids.forEach { redraw(context, it) }
    }

    /** Queries AUVASA regardless of the policy (tap on refresh, new widget, 15-minute job). */
    suspend fun refresh(context: Context) = mutex.withLock {
        val ids = widgetIds(context)
        if (ids.isNotEmpty()) fetchAndDraw(context, ids)
    }

    private suspend fun fetchAndDraw(context: Context, ids: List<GlanceId>) {
        val repository = context.repository
        lastAttempt = System.currentTimeMillis() / 1000
        var forceRefresh = true
        var realtimeOk = true
        for (id in ids) {
            val stops = WidgetStops.read(state(context, id))
            if (stops.isEmpty()) continue
            // One download serves every stop of every widget: the feed covers the whole city.
            val results = stops.associate { stop ->
                stop.id to runCatching { repository.arrivals(stop.id, forceRefresh = forceRefresh) }
                    .onSuccess { forceRefresh = false }
                    .getOrNull()
            }
            val ok = results.values.filterNotNull()
            if (ok.isEmpty() || ok.any { !it.realtimeOk }) realtimeOk = false
            updateAppWidgetState(context, id) { state ->
                state[WidgetKeys.ARRIVALS] = WidgetArrivalCodec.encode(results)
                when {
                    ok.isEmpty() -> state[WidgetKeys.STATUS] = "error"
                    ok.any { !it.realtimeOk } -> state[WidgetKeys.STATUS] = "nort"
                    else -> state.remove(WidgetKeys.STATUS)
                }
                if (ok.isNotEmpty()) state[WidgetKeys.UPDATED_AT] = System.currentTimeMillis()
            }
            redraw(context, id)
        }
        failures = if (realtimeOk) 0 else failures + 1
    }

    private suspend fun redraw(context: Context, id: GlanceId) {
        // Glance skips the redraw when the state is unchanged, but the minutes left did change.
        updateAppWidgetState(context, id) { it[WidgetKeys.DRAWN_AT] = System.currentTimeMillis() }
        StopWidget().update(context, id)
    }

    private suspend fun widgetIds(context: Context) =
        GlanceAppWidgetManager(context).getGlanceIds(StopWidget::class.java)

    private suspend fun state(context: Context, id: GlanceId) =
        getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
}
