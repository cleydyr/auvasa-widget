package io.github.cleydyr.auvasa.widget

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.cleydyr.auvasa.data.ArrivalsResult
import org.json.JSONArray
import org.json.JSONObject

/** Per-widget state keys (Glance stores one Preferences file per widget). */
object WidgetKeys {
    /** JSON array of the widget's stops, in display order: [{"id": "...", "name": "..."}]. */
    val STOPS = stringPreferencesKey("stops")
    /** Single-stop keys written by the first version; read only to migrate old widgets. */
    val LEGACY_STOP_ID = stringPreferencesKey("stop_id")
    val LEGACY_STOP_NAME = stringPreferencesKey("stop_name")
    /** JSON object: stop id -> {"ok": bool, "a": [arrivals]}. */
    val ARRIVALS = stringPreferencesKey("arrivals_by_stop")
    val UPDATED_AT = longPreferencesKey("updated_at")
    /** Changes on every redraw so that Glance recomputes the minutes left. */
    val DRAWN_AT = longPreferencesKey("drawn_at")
    /** "loading", "error", "nort" (no realtime) or absent. */
    val STATUS = stringPreferencesKey("status")
}

const val MAX_WIDGET_STOPS = 5

data class WidgetStop(val id: String, val name: String)

object WidgetStops {
    fun read(prefs: Preferences): List<WidgetStop> {
        prefs[WidgetKeys.STOPS]?.let { json ->
            return runCatching {
                val array = JSONArray(json)
                (0 until array.length()).map {
                    val o = array.getJSONObject(it)
                    WidgetStop(o.getString("id"), o.optString("name", o.getString("id")))
                }
            }.getOrDefault(emptyList())
        }
        val legacyId = prefs[WidgetKeys.LEGACY_STOP_ID] ?: return emptyList()
        return listOf(WidgetStop(legacyId, prefs[WidgetKeys.LEGACY_STOP_NAME] ?: legacyId))
    }

    fun encode(stops: List<WidgetStop>): String =
        JSONArray().apply { stops.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) } }.toString()
}

/** An arrival with everything the widget needs to draw it, so rendering needs no database. */
data class WidgetArrival(
    val line: String,
    val color: Int?,
    val textColor: Int?,
    val headsign: String,
    val epochSeconds: Long,
    val realtime: Boolean,
)

/** What the widget knows about one stop: [ok] is false when its last refresh failed. */
data class StopArrivals(val ok: Boolean, val arrivals: List<WidgetArrival>)

object WidgetArrivalCodec {
    /** [results] maps stop id to its arrivals, or null when fetching them failed. */
    fun encode(results: Map<String, ArrivalsResult?>): String {
        val root = JSONObject()
        results.forEach { (stopId, result) ->
            val array = JSONArray()
            result?.arrivals?.take(30)?.forEach { a ->
                val route = result.routes[a.routeId]
                array.put(
                    JSONObject()
                        .put("l", route?.shortName ?: a.routeId)
                        .put("c", route?.color ?: JSONObject.NULL)
                        .put("tc", route?.textColor ?: JSONObject.NULL)
                        .put("h", a.headsign ?: "")
                        .put("t", a.epochSeconds)
                        .put("rt", a.realtime),
                )
            }
            root.put(stopId, JSONObject().put("ok", result != null).put("a", array))
        }
        return root.toString()
    }

    fun decode(json: String?): Map<String, StopArrivals> {
        if (json.isNullOrEmpty()) return emptyMap()
        return runCatching {
            val root = JSONObject(json)
            root.keys().asSequence().associateWith { stopId ->
                val entry = root.getJSONObject(stopId)
                val array = entry.getJSONArray("a")
                StopArrivals(
                    ok = entry.optBoolean("ok", true),
                    arrivals = (0 until array.length()).map { i ->
                        val o = array.getJSONObject(i)
                        WidgetArrival(
                            line = o.getString("l"),
                            color = if (o.isNull("c")) null else o.getInt("c"),
                            textColor = if (o.isNull("tc")) null else o.getInt("tc"),
                            headsign = o.optString("h"),
                            epochSeconds = o.getLong("t"),
                            realtime = o.getBoolean("rt"),
                        )
                    },
                )
            }
        }.getOrDefault(emptyMap())
    }
}
