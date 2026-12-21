package io.github.cleydyr.auvasa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.core.GtfsTime
import io.github.cleydyr.auvasa.data.Stop
import io.github.cleydyr.auvasa.data.TimetableEntry
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Timetable of one line at one stop for a chosen day, plus its next realtime arrivals. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimetableScreen(routeId: String, stopId: String, nav: NavViewModel) {
    val repository = LocalContext.current.repository
    val today = remember { LocalDate.now(GtfsTime.ZONE) }
    var dateEpochDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var stop by remember { mutableStateOf<Stop?>(null) }
    var entries by remember { mutableStateOf<List<TimetableEntry>?>(null) }
    val route = remember(routeId) { repository.routes()[routeId] }

    LaunchedEffect(stopId) { stop = withContext(Dispatchers.IO) { repository.stop(stopId) } }
    LaunchedEffect(routeId, stopId, dateEpochDay) {
        entries = null
        entries = withContext(Dispatchers.IO) { repository.timetable(routeId, stopId, date) }
    }
    val arrivals = rememberArrivals(stopId, routeId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineBadge(route, routeId)
                        Text(
                            stop?.name ?: "",
                            modifier = Modifier.padding(start = 12.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { nav.pop() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (arrivals.loading) SmallSpinner()
                    else IconButton(onClick = arrivals.refresh) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        val now = System.currentTimeMillis() / 1000
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SectionTitle(stringResource(R.string.next_buses)) }
            arrivalsSection(arrivals, now)

            item {
                SectionTitle(stringResource(R.string.timetable))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { dateEpochDay-- }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_day))
                    }
                    Text(
                        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = { dateEpochDay++ }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_day))
                    }
                }
            }

            val list = entries
            when {
                list == null -> item { CenteredMessage("…") }
                list.isEmpty() -> item { CenteredMessage(stringResource(R.string.no_service)) }
                else -> {
                    val nowSecondsOfDay = if (date == today) LocalTime.now(GtfsTime.ZONE).toSecondOfDay() else -1
                    val byHour = list.groupBy { it.secondsOfDay / 3600 }.toSortedMap().entries.toList()
                    items(byHour, key = { it.key }) { (hour, times) ->
                        HourRow(hour, times, nowSecondsOfDay, date.isBefore(today))
                        HorizontalDivider()
                    }
                    val headsigns = list.mapNotNull { it.headsign }.distinct()
                    if (headsigns.size == 1) {
                        item { CenteredMessage("→ ${headsigns.single()}") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HourRow(hour: Int, times: List<TimetableEntry>, nowSecondsOfDay: Int, pastDay: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "%02d".format(hour % 24),
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(40.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            times.forEach { entry ->
                val past = pastDay || (nowSecondsOfDay >= 0 && entry.secondsOfDay < nowSecondsOfDay)
                Text(
                    GtfsTime.formatClock(entry.secondsOfDay),
                    fontFamily = FontFamily.Monospace,
                    color = if (past) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
