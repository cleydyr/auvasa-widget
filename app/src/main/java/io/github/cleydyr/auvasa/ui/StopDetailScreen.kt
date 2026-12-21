package io.github.cleydyr.auvasa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AssistChip
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.data.ArrivalsResult
import io.github.cleydyr.auvasa.data.Route
import io.github.cleydyr.auvasa.data.Stop
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Loads arrivals for a stop (and optionally one line) and reloads them every 30 seconds.
 * Returns (result, loading, error, refresh).
 */
@Composable
fun rememberArrivals(stopId: String, routeId: String? = null): ArrivalsState {
    val repository = LocalContext.current.repository
    var result by remember { mutableStateOf<ArrivalsResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var trigger by remember { mutableIntStateOf(0) }
    var force by remember { mutableStateOf(false) }

    LaunchedEffect(stopId, routeId, trigger) {
        while (true) {
            loading = true
            try {
                result = repository.arrivals(stopId, routeId, forceRefresh = force)
                error = null
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
            force = false
            loading = false
            delay(30_000)
        }
    }
    return ArrivalsState(result, loading, error) { force = true; trigger++ }
}

class ArrivalsState(
    val result: ArrivalsResult?,
    val loading: Boolean,
    val error: String?,
    val refresh: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StopDetailScreen(stopId: String, nav: NavViewModel) {
    val repository = LocalContext.current.repository
    var stop by remember { mutableStateOf<Stop?>(null) }
    var routes by remember { mutableStateOf(emptyList<Route>()) }
    LaunchedEffect(stopId) {
        withContext(Dispatchers.IO) {
            stop = repository.stop(stopId)
            routes = repository.routesAtStop(stopId)
        }
    }
    val state = rememberArrivals(stopId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stop?.let { s -> s.code?.let { "${s.name} ($it)" } ?: s.name } ?: "")
                },
                navigationIcon = {
                    IconButton(onClick = { nav.pop() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (state.loading) SmallSpinner()
                    else IconButton(onClick = state.refresh) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        val now = System.currentTimeMillis() / 1000
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SectionTitle(stringResource(R.string.next_buses)) }
            arrivalsSection(state, now)
            item {
                SectionTitle(stringResource(R.string.lines_at_stop))
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    routes.forEach { route ->
                        AssistChip(
                            onClick = { nav.push(Screen.Timetable(route.id, stopId)) },
                            label = { Text(route.longName ?: route.shortName, maxLines = 1) },
                            leadingIcon = { LineBadge(route, route.id) },
                        )
                    }
                }
                CenteredMessage(stringResource(R.string.widget_tip))
            }
        }
    }
}

fun androidx.compose.foundation.lazy.LazyListScope.arrivalsSection(state: ArrivalsState, now: Long) {
    val result = state.result
    if (result != null && !result.realtimeOk) {
        item { Notice(stringResource(R.string.realtime_unavailable)) }
    }
    state.error?.let { item { Notice(stringResource(R.string.error_generic, it)) } }
    if (result != null && result.arrivals.isEmpty()) {
        item { CenteredMessage(stringResource(R.string.no_buses)) }
    }
    items(result?.arrivals.orEmpty(), key = { it.tripId + it.epochSeconds }) { arrival ->
        ArrivalItem(arrival, result?.routes?.get(arrival.routeId), now)
        HorizontalDivider()
    }
    if (result?.arrivals?.any { !it.realtime } == true) {
        item {
            Text(
                stringResource(R.string.scheduled_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
fun Notice(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
