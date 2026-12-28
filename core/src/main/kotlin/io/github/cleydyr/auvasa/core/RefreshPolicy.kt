package io.github.cleydyr.auvasa.core

/**
 * Decides when the once-a-minute widget tick may also query AUVASA.
 *
 * Counting down needs no network, so a tick that is told "no" still redraws the widget.
 * AUVASA publishes no request limit, so this stays at one request a minute at most and backs
 * off when the server fails.
 */
object RefreshPolicy {
    const val TICK_SECONDS = 60L

    /** Alarms jitter by a few seconds; without slack every other tick could be skipped. */
    private const val JITTER_SECONDS = 10L

    /** Realtime data only helps for buses that are about to come. */
    const val REALTIME_HORIZON_SECONDS = 90 * 60L

    private const val MAX_BACKOFF_SECONDS = 15 * 60L

    /** Pause between requests after [failures] failed ones in a row: 1, 2, 4, 8, 15, 15... minutes. */
    fun intervalSeconds(failures: Int): Long =
        (TICK_SECONDS shl failures.coerceIn(0, 10)).coerceAtMost(MAX_BACKOFF_SECONDS)

    /**
     * @param lastAttempt epoch seconds of the last request, or null if there was none
     * @param nextBus epoch seconds of the first bus still to come on any widget, or null if none is known
     */
    fun shouldFetch(
        now: Long,
        lastAttempt: Long?,
        failures: Int,
        nextBus: Long?,
        screenOn: Boolean,
        powerSave: Boolean,
    ): Boolean {
        if (!screenOn || powerSave) return false
        if (nextBus == null || nextBus - now > REALTIME_HORIZON_SECONDS) return false
        // A clock moved backwards must not block requests until it catches up.
        if (lastAttempt == null || lastAttempt > now) return true
        return now - lastAttempt >= intervalSeconds(failures) - JITTER_SECONDS
    }
}
