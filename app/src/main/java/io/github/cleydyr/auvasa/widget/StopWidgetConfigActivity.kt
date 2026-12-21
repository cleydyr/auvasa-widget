package io.github.cleydyr.auvasa.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.data.Stop
import io.github.cleydyr.auvasa.ui.AuvasaTheme
import io.github.cleydyr.auvasa.ui.StaticDataGate
import io.github.cleydyr.auvasa.ui.StopSearch
import kotlinx.coroutines.launch

/** Shown by the launcher when the widget is placed (or reconfigured): pick the stop to display. */
class StopWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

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

        enableEdgeToEdge()
        setContent {
            AuvasaTheme {
                Scaffold(
                    topBar = { TopAppBar(title = { Text(stringResource(R.string.widget_pick_stop)) }) },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        StaticDataGate {
                            StopSearch(onStopSelected = ::onStopSelected)
                        }
                    }
                }
            }
        }
    }

    private fun onStopSelected(stop: Stop) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@StopWidgetConfigActivity).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(this@StopWidgetConfigActivity, glanceId) {
                it[WidgetKeys.STOP_ID] = stop.id
                it[WidgetKeys.STOP_NAME] = stop.code?.let { code -> "${stop.name} ($code)" } ?: stop.name
                it.remove(WidgetKeys.ARRIVALS)
                it.remove(WidgetKeys.UPDATED_AT)
                it[WidgetKeys.STATUS] = "loading"
            }
            StopWidget().update(this@StopWidgetConfigActivity, glanceId)
            WidgetRefreshWorker.refreshNow(this@StopWidgetConfigActivity)
            WidgetRefreshWorker.schedulePeriodic(this@StopWidgetConfigActivity)
            setResult(RESULT_OK, resultIntent())
            finish()
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}
