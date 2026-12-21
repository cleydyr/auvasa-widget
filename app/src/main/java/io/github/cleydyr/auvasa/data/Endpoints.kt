package io.github.cleydyr.auvasa.data

/** AUVASA open data (https://www.auvasa.es/empresa/datos-abiertos/). */
object Endpoints {
    private const val BASE = "http://212.170.201.204:50080/GTFSRTapi/api"
    const val GTFS_STATIC = "$BASE/GTFSFile"
    const val TRIP_UPDATES = "$BASE/tripupdate"
}
