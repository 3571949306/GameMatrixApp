package com.gamecenter.app.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutPreferencesTest {

    @Test
    fun normalizeColumns_acceptsFixed2To4AndFallsBackToAuto() {
        assertEquals(HomeLayoutPreferences.COLUMNS_AUTO, HomeLayoutPreferences.normalizeColumns(0))
        assertEquals(HomeLayoutPreferences.COLUMNS_AUTO, HomeLayoutPreferences.normalizeColumns(-1))
        assertEquals(HomeLayoutPreferences.COLUMNS_AUTO, HomeLayoutPreferences.normalizeColumns(1))
        assertEquals(2, HomeLayoutPreferences.normalizeColumns(2))
        assertEquals(3, HomeLayoutPreferences.normalizeColumns(3))
        assertEquals(4, HomeLayoutPreferences.normalizeColumns(4))
        assertEquals(HomeLayoutPreferences.COLUMNS_AUTO, HomeLayoutPreferences.normalizeColumns(5))
    }

    @Test
    fun resolveSpanCount_prefersExplicitSettingOverAuto() {
        assertEquals(4, HomeLayoutPreferences.resolveSpanCount(0, 4))
        assertEquals(2, HomeLayoutPreferences.resolveSpanCount(2, 4))
        assertEquals(3, HomeLayoutPreferences.resolveSpanCount(3, 4))
        assertEquals(4, HomeLayoutPreferences.resolveSpanCount(4, 2))
        assertEquals(1, HomeLayoutPreferences.resolveSpanCount(0, 0))
    }
}
