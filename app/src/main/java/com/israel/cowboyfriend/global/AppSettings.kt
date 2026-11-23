package com.israel.cowboyfriend.global

import android.content.Context

/**
 * The settings that the user changes in the settings tab and that are kept on the phone (not on the server: they are about how this phone shows
 * things). the language is kept by AppCompat (see [AppLanguage]), so it is not here.
 */
object AppSettings {

    /** how many days an event that was closed is still shown on the card of the animal (see EventSummary): the default, and the limits of the choice */
    const val DEFAULT_CLOSED_DAYS = 14
    const val MIN_CLOSED_DAYS = 1
    const val MAX_CLOSED_DAYS = 90

    private const val KEY_CLOSED_DAYS = "closed_events_days"
    private const val KEY_COW_LIST_GRID = "cow_list_grid"
    private const val DAY_MILLIS = 86_400_000L

    private fun prefs(context: Context) = context.getSharedPreferences(SHARED_PREF_FILE_NAME, Context.MODE_PRIVATE)

    //the days that a closed event stays on the card; a value that is out of the limits (a wrong saved value) gives the default
    fun closedEventsDays(context: Context): Int =
        prefs(context).getInt(KEY_CLOSED_DAYS, DEFAULT_CLOSED_DAYS).takeIf { it in MIN_CLOSED_DAYS..MAX_CLOSED_DAYS } ?: DEFAULT_CLOSED_DAYS

    fun setClosedEventsDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_CLOSED_DAYS, days.coerceIn(MIN_CLOSED_DAYS, MAX_CLOSED_DAYS)).apply()
    }

    /** true when the list of the cows is shown as the grid of the quick mark (the last choice is kept), false for the cards */
    fun cowListGrid(context: Context): Boolean = prefs(context).getBoolean(KEY_COW_LIST_GRID, false)

    fun setCowListGrid(context: Context, grid: Boolean) {
        prefs(context).edit().putBoolean(KEY_COW_LIST_GRID, grid).apply()
    }

    /**
     * the grid of the quick mark locks again after this time without touches: the choices of the settings (30 seconds, 1 minute, 1.5 minutes, 2 minutes) and
     * the default (1 minute). a saved value that is not one of the choices gives the default
     */
    val GRID_LOCK_CHOICES_MILLIS = longArrayOf(30_000L, 60_000L, 90_000L, 120_000L)
    const val DEFAULT_GRID_LOCK_MILLIS = 60_000L
    private const val KEY_GRID_LOCK_MILLIS = "grid_lock_millis"

    fun gridLockMillis(context: Context): Long =
        prefs(context).getLong(KEY_GRID_LOCK_MILLIS, DEFAULT_GRID_LOCK_MILLIS).takeIf { it in GRID_LOCK_CHOICES_MILLIS } ?: DEFAULT_GRID_LOCK_MILLIS

    fun setGridLockMillis(context: Context, millis: Long) {
        if (millis in GRID_LOCK_CHOICES_MILLIS) prefs(context).edit().putLong(KEY_GRID_LOCK_MILLIS, millis).apply()
    }

    /** true when the grid hides the animals that were seen today (the last choice is kept) */
    fun gridHideSeen(context: Context): Boolean = prefs(context).getBoolean(KEY_GRID_HIDE_SEEN, false)

    fun setGridHideSeen(context: Context, hide: Boolean) {
        prefs(context).edit().putBoolean(KEY_GRID_HIDE_SEEN, hide).apply()
    }

    private const val KEY_GRID_HIDE_SEEN = "grid_hide_seen"

    //the same, in milliseconds, for [com.israel.cowboyfriend.classes.EventSummary.shownEvents]
    fun closedEventsMillis(context: Context): Long = closedEventsDays(context) * DAY_MILLIS
}
