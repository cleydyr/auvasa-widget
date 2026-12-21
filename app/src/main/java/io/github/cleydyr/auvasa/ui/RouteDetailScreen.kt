package io.github.cleydyr.auvasa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.data.RouteDirection
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A line's stops, per direction. Tapping a stop opens its timetable for this line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailScreen(routeId: String, nav: NavViewModel) {
    val repository = LocalContext.current.repository
    val route = remember(routeId) { repository.routes()[routeId] }
    var directions by remember { mutableStateOf<List<RouteDirection>?>(null) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(routeId) { directions = withContext(Dispatchers.IO) { repository.directions(routeId) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(route?.let { "${it.shortName} · ${it.longName ?: ""}" } ?: routeId, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { nav.pop() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val dirs = directions
            if (dirs == null) {
                SmallSpinner()
                return@Column
            }
            if (dirs.size > 1) {
                TabRow(selectedTabIndex = selected.coerceIn(0, dirs.lastIndex)) {
                    dirs.forEachIndexed { i, d ->
                        Tab(
                            selected = selected == i,
                            onClick = { selected = i },
                            text = { Text(d.headsign, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
            val stops = dirs.getOrNull(selected.coerceIn(0, (dirs.size - 1).coerceAtLeast(0)))?.stops.orEmpty()
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(stops, key = { i, s -> "$i-${s.id}" }) { i, stop ->
                    ListItem(
                        leadingContent = { Text("${i + 1}") },
                        headlineContent = { Text(stop.name) },
                        supportingContent = { stop.code?.let { Text(stringResource(R.string.stop_code, it)) } },
                        modifier = Modifier.clickable { nav.push(Screen.Timetable(routeId, stop.id)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
