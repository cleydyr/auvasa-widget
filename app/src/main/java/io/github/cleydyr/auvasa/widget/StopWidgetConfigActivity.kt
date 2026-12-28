package io.github.cleydyr.auvasa.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.data.Stop
import io.github.cleydyr.auvasa.ui.AuvasaTheme
import io.github.cleydyr.auvasa.ui.SectionTitle
import io.github.cleydyr.auvasa.ui.StaticDataGate
import io.github.cleydyr.auvasa.ui.StopSearch
import kotlinx.coroutines.launch

/**
 * Shown by the launcher when the widget is placed (or reconfigured): pick up to
 * [MAX_WIDGET_STOPS] stops, in the order they will appear.
 */
class StopWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val selected: SnapshotStateList<WidgetStop> = mutableStateListOf()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // If the user backs out, the launcher must not add the widget.
        setResult(RESULT_CANCELED, resultIntent())
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // When reconfiguring, start from the stops the widget already shows.
        lifecycleScope.launch {
            if (selected.isEmpty()) {
                val prefs = getAppWidgetState(this@StopWidgetConfigActivity, PreferencesGlanceStateDefinition, glanceId())
                selected.addAll(WidgetStops.read(prefs))
            }
        }

        enableEdgeToEdge()
        setContent {
            AuvasaTheme {
                Scaffold(
                    topBar = { TopAppBar(title = { Text(stringResource(R.string.widget_pick_stops)) }) },
                    bottomBar = {
                        Button(
                            onClick = ::save,
                            enabled = selected.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        ) { Text(stringResource(R.string.widget_save, selected.size, MAX_WIDGET_STOPS)) }
                    },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        StaticDataGate {
                            Column(Modifier.fillMaxSize()) {
                                SelectedStops(selected)
                                StopSearch(
                                    onStopSelected = ::toggle,
                                    selectedIds = selected.mapTo(HashSet()) { it.id },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun toggle(stop: Stop) {
        val index = selected.indexOfFirst { it.id == stop.id }
        when {
            index >= 0 -> selected.removeAt(index)
            selected.size >= MAX_WIDGET_STOPS ->
                Toast.makeText(this, getString(R.string.widget_max_stops, MAX_WIDGET_STOPS), Toast.LENGTH_SHORT).show()
            else -> selected.add(WidgetStop(stop.id, stop.code?.let { "${stop.name} ($it)" } ?: stop.name))
        }
    }

    private fun save() {
        val stops = selected.toList()
        lifecycleScope.launch {
            val glanceId = glanceId()
            updateAppWidgetState(this@StopWidgetConfigActivity, glanceId) {
                it[WidgetKeys.STOPS] = WidgetStops.encode(stops)
                it.remove(WidgetKeys.LEGACY_STOP_ID)
                it.remove(WidgetKeys.LEGACY_STOP_NAME)
                it.remove(WidgetKeys.ARRIVALS)
                it.remove(WidgetKeys.UPDATED_AT)
                it[WidgetKeys.STATUS] = "loading"
            }
            StopWidget().update(this@StopWidgetConfigActivity, glanceId)
            WidgetRefreshWorker.refreshNow(this@StopWidgetConfigActivity)
            WidgetRefreshWorker.schedulePeriodic(this@StopWidgetConfigActivity)
            WidgetTickReceiver.schedule(this@StopWidgetConfigActivity)
            setResult(RESULT_OK, resultIntent())
            finish()
        }
    }

    private suspend fun glanceId(): GlanceId = GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId)

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}

/** The chosen stops, in widget order: move up or remove. */
@Composable
private fun SelectedStops(selected: SnapshotStateList<WidgetStop>) {
    if (selected.isEmpty()) return
    SectionTitle(stringResource(R.string.widget_selected_stops))
    selected.forEachIndexed { index, stop ->
        ListItem(
            leadingContent = { Text("${index + 1}", color = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(stop.name, maxLines = 1) },
            trailingContent = {
                androidx.compose.foundation.layout.Row {
                    if (index > 0) {
                        IconButton(onClick = { selected.add(index - 1, selected.removeAt(index)) }) {
                            Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.widget_move_up))
                        }
                    }
                    IconButton(onClick = { selected.removeAt(index) }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.widget_remove_stop))
                    }
                }
            },
        )
    }
    HorizontalDivider()
}
