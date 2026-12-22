package io.github.cleydyr.auvasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.core.Arrival
import io.github.cleydyr.auvasa.data.Route
import io.github.cleydyr.auvasa.data.Stop
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Coloured line badge ("1", "C2", "PSB"...). */
@Composable
fun LineBadge(route: Route?, fallback: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .widthIn(min = 40.dp)
            .background(route?.color?.let { Color(it) } ?: AuvasaRed, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = route?.shortName ?: fallback,
            color = route?.textColor?.let { Color(it) } ?: Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** "Ahora" / "5 min", with "≈" when the time is from the timetable. */
@Composable
fun etaText(arrival: Arrival, nowSeconds: Long): String {
    val minutes = ((arrival.epochSeconds - nowSeconds) / 60).coerceAtLeast(0).toInt()
    val text = if (minutes == 0) stringResource(R.string.now) else stringResource(R.string.minutes, minutes)
    return if (arrival.realtime) text else "≈$text"
}

/**
 * Shows [content] once AUVASA's static data is on the device; before that, offers to download it.
 */
@Composable
fun StaticDataGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val repository = context.repository
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var progress by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { ready = withContext(Dispatchers.IO) { repository.hasStaticData() } }

    when (ready) {
        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        true -> content()
        false -> Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.no_data_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.no_data_body), textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            val step = progress
            if (step != null) {
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text(progressLabel(step))
            } else {
                Button(onClick = {
                    error = null
                    progress = "download"
                    scope.launch {
                        try {
                            repository.updateStaticData { progress = it }
                            ready = true
                        } catch (e: Exception) {
                            error = e.message ?: e.javaClass.simpleName
                        } finally {
                            progress = null
                        }
                    }
                }) { Text(stringResource(R.string.download_data)) }
            }
            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.error_generic, it), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun progressLabel(step: String): String =
    if (step == "download") stringResource(R.string.downloading) else stringResource(R.string.importing, step)

/** Search box + results list of stops. */
@Composable
fun StopSearch(
    onStopSelected: (Stop) -> Unit,
    modifier: Modifier = Modifier,
    /** Stops shown with a check mark (multi-selection). */
    selectedIds: Set<String> = emptySet(),
) {
    val repository = LocalContext.current.repository
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Stop>()) }

    LaunchedEffect(query) {
        results = withContext(Dispatchers.IO) { repository.searchStops(query) }
    }

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(R.string.search_stops_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(results, key = { it.id }) { stop ->
                ListItem(
                    headlineContent = { Text(stop.name) },
                    supportingContent = { stop.code?.let { Text(stringResource(R.string.stop_code, it)) } },
                    trailingContent = {
                        if (stop.id in selectedIds) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier.clickable { onStopSelected(stop) },
                )
                HorizontalDivider()
            }
        }
    }
}

/** A list row for one upcoming bus. */
@Composable
fun ArrivalItem(arrival: Arrival, route: Route?, nowSeconds: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(route, arrival.routeId)
        Text(
            text = arrival.headsign ?: "",
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            maxLines = 1,
        )
        Text(
            text = etaText(arrival, nowSeconds),
            fontWeight = FontWeight.Bold,
            color = if (arrival.realtime) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CenteredMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SmallSpinner() = CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
