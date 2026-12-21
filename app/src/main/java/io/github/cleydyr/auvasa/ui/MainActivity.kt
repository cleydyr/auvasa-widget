package io.github.cleydyr.auvasa.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel

sealed interface Screen {
    data object Home : Screen
    data class StopDetail(val stopId: String) : Screen
    data class RouteDetail(val routeId: String) : Screen
    data class Timetable(val routeId: String, val stopId: String) : Screen
}

/** Minimal back stack that survives configuration changes. */
class NavViewModel : ViewModel() {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    var homeTab = 0

    fun push(screen: Screen) { stack.add(screen) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun resetTo(screen: Screen) {
        stack.clear()
        stack.add(Screen.Home)
        if (screen != Screen.Home) stack.add(screen)
    }
}

class MainActivity : ComponentActivity() {
    private val nav: NavViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AuvasaTheme {
                BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
                when (val screen = nav.stack.last()) {
                    Screen.Home -> HomeScreen(nav)
                    is Screen.StopDetail -> StopDetailScreen(screen.stopId, nav)
                    is Screen.RouteDetail -> RouteDetailScreen(screen.routeId, nav)
                    is Screen.Timetable -> TimetableScreen(screen.routeId, screen.stopId, nav)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Opened from a widget: jump straight to that stop. */
    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_STOP_ID)?.let { nav.resetTo(Screen.StopDetail(it)) }
    }

    companion object {
        const val EXTRA_STOP_ID = "stop_id"
    }
}
