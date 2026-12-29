package com.unshoo.pixelmusic.data.preferences

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WrappedPreferencesTest {
    @Test
    fun yearlyOpeningAndExpiry() {
        val opening = LocalDate.of(2026, 11, 15)
        assertEquals(2025, WrappedPeriod.latest(false, opening.minusDays(1)).start.year)
        val period = WrappedPeriod.latest(false, opening)
        assertEquals(LocalDate.of(2026, 1, 1), period.start)
        assertEquals(LocalDate.of(2027, 1, 1), period.next)
        assertTrue(period.recent(opening))
        assertTrue(period.recent(opening.plusDays(13)))
        assertFalse(period.recent(opening.plusDays(14)))
    }

    @Test
    fun monthlyOpeningRollsBackAcrossNewYear() {
        val opening = LocalDate.of(2026, 1, 16)
        assertEquals(LocalDate.of(2025, 12, 1), WrappedPeriod.latest(true, opening.minusDays(1)).start)
        val period = WrappedPeriod.latest(true, opening)
        assertEquals(LocalDate.of(2026, 2, 1), period.next)
        assertTrue(period.recent(opening.plusDays(6)))
        assertFalse(period.recent(opening.plusDays(7)))
    }

    @Test
    fun cardChoicesAreIndependent() {
        val prefs = WrappedPreferences(monthly = true, home = RecapCard.OFF, stats = RecapCard.WHEN_READY)
        val date = LocalDate.of(2024, 2, 16)
        assertFalse(prefs.visible(true, date))
        assertTrue(prefs.visible(false, date))
        assertFalse(prefs.visible(false, date.plusDays(7)))
        assertTrue(prefs.copy(home = RecapCard.ALWAYS).visible(true, date.plusDays(7)))
    }
}
