package io.github.cleydyr.auvasa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cleydyr.auvasa.R
import io.github.cleydyr.auvasa.data.Route
import io.github.cleydyr.auvasa.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavViewModel) {
    var tab by remember { mutableIntStateOf(nav.homeTab) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            StaticDataGate {
                Column(Modifier.fillMaxSize()) {
                    DataStatusBar()
                    TabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0; nav.homeTab = 0 }, text = { Text(stringResource(R.string.tab_stops)) })
                        Tab(selected = tab == 1, onClick = { tab = 1; nav.homeTab = 1 }, text = { Text(stringResource(R.string.tab_lines)) })
                    }
                    when (tab) {
                        0 -> StopSearch(onStopSelected = { nav.push(Screen.StopDetail(it.id)) })
                        else -> RouteList(onRouteSelected = { nav.push(Screen.RouteDetail(it.id)) })
                    }
                }
            }
        }
    }
}

/** "Datos del 21/12/2026 · Actualizar" */
@Composable
private fun DataStatusBar() {
    val repository = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    var importedAt by remember { mutableStateOf<Long?>(null) }
    var progress by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { importedAt = withContext(Dispatchers.IO) { repository.importedAt() } }

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val step = progress
        val label = when {
            step != null -> progressLabel(step)
            error != null -> stringResource(R.string.error_generic, error!!)
            else -> importedAt?.let {
                stringResource(R.string.data_from, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)))
            } ?: ""
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (step != null) {
            SmallSpinner()
        } else {
            TextButton(onClick = {
                error = null
                progress = "download"
                scope.launch {
                    try {
                        repository.updateStaticData { progress = it }
                        importedAt = repository.importedAt()
                    } catch (e: Exception) {
                        error = e.message ?: e.javaClass.simpleName
                    } finally {
                        progress = null
                    }
                }
            }) { Text(stringResource(R.string.update_data)) }
        }
    }
}

@Composable
private fun RouteList(onRouteSelected: (Route) -> Unit) {
    val repository = LocalContext.current.repository
    var routes by remember { mutableStateOf(emptyList<Route>()) }
    LaunchedEffect(Unit) { routes = withContext(Dispatchers.IO) { repository.sortedRoutes() } }

    LazyColumn(Modifier.fillMaxSize()) {
        items(routes, key = { it.id }) { route ->
            ListItem(
                leadingContent = { LineBadge(route, route.id) },
                headlineContent = { Text(route.longName ?: route.shortName) },
                modifier = Modifier.clickable { onRouteSelected(route) },
            )
            HorizontalDivider()
        }
    }
}
