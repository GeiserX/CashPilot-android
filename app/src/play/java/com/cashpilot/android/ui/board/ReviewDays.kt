package com.cashpilot.android.ui.board

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey

internal fun Board.healthyForReview(): Boolean =
    !blind && running.isNotEmpty() && stopped.isEmpty() && unknown.isEmpty() &&
        (server == ServerState.NONE || (server == ServerState.OK && lastReport > 0))

private val lastDay = longPreferencesKey("last_day")
private val days = intPreferencesKey("healthy_days")
private const val REVIEW_DAY = 7

/** The seventh day consumes the only attempt, even if Play never shows a card. */
internal suspend fun recordHealthyDay(store: DataStore<Preferences>, day: Long): Boolean {
    var request = false
    store.edit { prefs ->
        val count = prefs[days] ?: 0
        if (count >= REVIEW_DAY || day <= (prefs[lastDay] ?: Long.MIN_VALUE)) return@edit
        prefs[lastDay] = day
        prefs[days] = count + 1
        request = count + 1 == REVIEW_DAY
    }
    return request
}
