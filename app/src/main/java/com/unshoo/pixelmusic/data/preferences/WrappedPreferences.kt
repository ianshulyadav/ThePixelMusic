package com.unshoo.pixelmusic.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

const val RECAP_MIN_MS = 5 * 60_000L

enum class RecapCard { OFF, WHEN_READY, ALWAYS }

data class WrappedPeriod(val start: LocalDate, val monthly: Boolean) {
    val next: LocalDate get() = if (monthly) start.plusMonths(1) else start.plusYears(1)
    val opens: LocalDate get() = if (monthly) start.withDayOfMonth(16) else start.withMonth(11).withDayOfMonth(15)
    val label: String get() = if (monthly) start.format(DateTimeFormatter.ofPattern("MMM yyyy")) else start.year.toString()

    fun recent(today: LocalDate) = today >= opens && today < opens.plusDays(if (monthly) 7L else 14L)

    companion object {
        fun latest(monthly: Boolean, today: LocalDate = LocalDate.now()): WrappedPeriod {
            val current = WrappedPeriod(if (monthly) today.withDayOfMonth(1) else today.withDayOfYear(1), monthly)
            if (today >= current.opens) return current
            return WrappedPeriod(if (monthly) current.start.minusMonths(1) else current.start.minusYears(1), monthly)
        }
    }
}

data class WrappedPreferences(
    val monthly: Boolean = false,
    val home: RecapCard = RecapCard.WHEN_READY,
    val stats: RecapCard = RecapCard.ALWAYS,
    val advance: Boolean = true,
    val music: Boolean = true,
    val artwork: Boolean = true,
    val hidden: Set<String> = emptySet()
) {
    fun visible(onHome: Boolean, today: LocalDate) = when (if (onHome) home else stats) {
        RecapCard.OFF -> false
        RecapCard.ALWAYS -> true
        RecapCard.WHEN_READY -> WrappedPeriod.latest(monthly, today).recent(today)
    }
}

object WrappedStore {
    val monthly = booleanPreferencesKey("wrapped_monthly")
    val home = stringPreferencesKey("wrapped_home")
    val stats = stringPreferencesKey("wrapped_stats")
    val advance = booleanPreferencesKey("wrapped_advance")
    val music = booleanPreferencesKey("wrapped_music")
    val artwork = booleanPreferencesKey("wrapped_artwork")
    val hidden = stringSetPreferencesKey("wrapped_hidden")

    fun observe(context: Context) = context.applicationContext.dataStore.data.map { prefs ->
        WrappedPreferences(
            monthly = prefs[monthly] ?: false,
            home = RecapCard.entries.find { it.name == prefs[home] } ?: RecapCard.WHEN_READY,
            stats = RecapCard.entries.find { it.name == prefs[stats] && it != RecapCard.OFF } ?: RecapCard.ALWAYS,
            advance = prefs[advance] ?: true,
            music = prefs[music] ?: true,
            artwork = prefs[artwork] ?: true,
            hidden = prefs[hidden].orEmpty()
        )
    }.distinctUntilChanged()
}
