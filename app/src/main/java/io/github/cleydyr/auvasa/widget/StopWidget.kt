package io.github.cleydyr.auvasa.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.ui.MainActivity
import java.text.DateFormat
import java.util.Date

class StopWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                WidgetContent(currentState())
            }
        }
    }
}

/** Tap on the refresh icon: show "updating" and fetch new data. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { it[WidgetKeys.STATUS] = "loading" }
        StopWidget().update(context, glanceId)
        WidgetRefreshWorker.refreshNow(context)
    }
}

private val AUVASA_RED = Color(0xFFC8102E)

@Composable
private fun WidgetContent(prefs: Preferences) {
    val context = LocalContext.current
    val stops = WidgetStops.read(prefs)
    val status = prefs[WidgetKeys.STATUS]
    val sections = WidgetArrivalCodec.decode(prefs[WidgetKeys.ARRIVALS])

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .padding(10.dp),
    ) {
        // Header: stop name (or widget name for several stops) + refresh button
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stops.singleOrNull()?.name ?: context.getString(R.string.widget_name),
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
                    .clickable(actionStartActivity(openAppIntent(context, stops.singleOrNull()?.id))),
            )
            if (stops.isNotEmpty()) {
                Box(
                    modifier = GlanceModifier.size(28.dp).cornerRadius(14.dp)
                        .background(ColorProvider(AUVASA_RED))
                        .clickable(actionRunCallback<RefreshAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_refresh),
                        contentDescription = context.getString(R.string.refresh),
                        modifier = GlanceModifier.size(18.dp),
                        colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                    )
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))

        if (stops.isEmpty()) {
            Text(
                text = context.getString(R.string.widget_not_configured),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                modifier = GlanceModifier.clickable(actionStartActivity(openAppIntent(context, null))),
            )
            return@Column
        }

        val nowSeconds = System.currentTimeMillis() / 1000
        val showStopHeaders = stops.size > 1
        LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
            stops.forEach { stop ->
                val open = actionStartActivity(openAppIntent(context, stop.id))
                if (showStopHeaders) {
                    item {
                        Text(
                            text = stop.name,
                            style = TextStyle(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = GlanceTheme.colors.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp).clickable(open),
                        )
                    }
                }
                val section = sections[stop.id]
                // One row per line + destination, with its next two buses.
                val groups = section?.arrivals.orEmpty()
                    .filter { it.epochSeconds >= nowSeconds - 30 }
                    .groupBy { it.line to it.headsign }.values.toList()
                if (groups.isEmpty()) {
                    item {
                        val message = when {
                            section == null -> R.string.widget_loading
                            !section.ok -> R.string.widget_error
                            else -> R.string.widget_no_buses
                        }
                        Text(
                            text = context.getString(message),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                            modifier = GlanceModifier.padding(vertical = 2.dp).clickable(open),
                        )
                    }
                }
                groups.take(MAX_ROWS_PER_STOP).forEach { group ->
                    item {
                        Box(GlanceModifier.fillMaxWidth().clickable(open)) {
                            ArrivalRow(group, nowSeconds, context)
                        }
                    }
                }
            }
        }

        val footer = when (status) {
            "loading" -> context.getString(R.string.widget_loading)
            "error" -> context.getString(R.string.widget_error)
            else -> {
                val updated = prefs[WidgetKeys.UPDATED_AT]?.let {
                    context.getString(R.string.widget_updated, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)))
                } ?: ""
                if (status == "nort") "$updated · ${context.getString(R.string.widget_scheduled_only)}" else updated
            }
        }
        Text(
            text = footer,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp),
            maxLines = 1,
        )
    }
}

private const val MAX_ROWS_PER_STOP = 6

private fun openAppIntent(context: Context, stopId: String?) =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (stopId != null) {
            putExtra(MainActivity.EXTRA_STOP_ID, stopId)
            // Distinct data so that each stop gets its own PendingIntent.
            data = android.net.Uri.parse("auvasa://stop/$stopId")
        }
    }

@Composable
private fun ArrivalRow(group: List<WidgetArrival>, nowSeconds: Long, context: Context) {
    val first = group.first()
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.width(34.dp).height(22.dp).cornerRadius(6.dp)
                .background(ColorProvider(first.color?.let { Color(it) } ?: AUVASA_RED)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = first.line,
                style = TextStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ColorProvider(first.textColor?.let { Color(it) } ?: Color.White),
                ),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = first.headsign,
            style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurface),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = group.take(2).joinToString("  ") { formatEta(context, it, nowSeconds) },
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GlanceTheme.colors.primary),
            maxLines = 1,
        )
    }
}

/** "Ahora", "5 min" — prefixed with "≈" when it is a timetable time, not a realtime estimate. */
fun formatEta(context: Context, arrival: WidgetArrival, nowSeconds: Long): String {
    val minutes = ((arrival.epochSeconds - nowSeconds) / 60).coerceAtLeast(0)
    val text = if (minutes == 0L) context.getString(R.string.now) else context.getString(R.string.minutes, minutes.toInt())
    return if (arrival.realtime) text else "≈$text"
}
