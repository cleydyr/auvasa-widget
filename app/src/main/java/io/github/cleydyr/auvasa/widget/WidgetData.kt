package io.github.cleydyr.auvasa.widget

import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.cleydyr.auvasa.data.ArrivalsResult
import org.json.JSONArray
import org.json.JSONObject

/** Per-widget state keys (Glance stores one Preferences file per widget). */
object WidgetKeys {
    val STOP_ID = stringPreferencesKey("stop_id")
    val STOP_NAME = stringPreferencesKey("stop_name")
    val ARRIVALS = stringPreferencesKey("arrivals")
    val UPDATED_AT = longPreferencesKey("updated_at")
    /** "loading", "error", "nort" (no realtime) or absent. */
    val STATUS = stringPreferencesKey("status")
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

object WidgetArrivalCodec {
    fun encode(result: ArrivalsResult): String {
        val array = JSONArray()
        result.arrivals.take(40).forEach { a ->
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
        return array.toString()
    }

    fun decode(json: String?): List<WidgetArrival> {
        if (json.isNullOrEmpty()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                WidgetArrival(
                    line = o.getString("l"),
                    color = if (o.isNull("c")) null else o.getInt("c"),
                    textColor = if (o.isNull("tc")) null else o.getInt("tc"),
                    headsign = o.optString("h"),
                    epochSeconds = o.getLong("t"),
                    realtime = o.getBoolean("rt"),
                )
            }
        }.getOrDefault(emptyList())
    }
}
