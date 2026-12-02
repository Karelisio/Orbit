package io.karelisio.orbit.data

import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.data.prefs.NavTab
import io.karelisio.orbit.data.prefs.PrefsStore
import io.karelisio.orbit.data.prefs.WidgetFontScale
import io.karelisio.orbit.ui.navigation.TopLevelDestination
import io.karelisio.orbit.ui.navigation.visibleDestinations
import io.karelisio.orbit.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsStoreTest {
    @Test
    fun defaultsMatchTheWebApp() {
        val store = PrefsStore(FakeSharedPreferences())
        assertEquals(ThemeMode.SYSTEM, store.themeMode.value)
        assertTrue(store.preferThemeImage.value)
        assertNull(store.themeSeed.value)
        assertEquals(HomeSection.entries.toSet(), store.homeSections.value)
        assertEquals(NavTab.entries.toSet(), store.navTabs.value)
        assertTrue(store.showPeriodInCalendar.value)
        assertTrue(store.showPeriodInWidget.value)
        assertEquals(WidgetFontScale.NORMALE, store.widgetFontScale.value)
    }

    @Test
    fun changesArePersisted() {
        val prefs = FakeSharedPreferences()
        PrefsStore(prefs).apply {
            setThemeMode(ThemeMode.DARK)
            setPreferThemeImage(false)
            setThemeSeed(0xFF123456.toInt())
            setHomeSectionVisible(HomeSection.CYCLE, false)
            setNavTabVisible(NavTab.BUDGET, false)
            setShowPeriodInCalendar(false)
            setWidgetFontScale(WidgetFontScale.GRANDE)
        }
        val reread = PrefsStore(prefs)
        assertEquals(ThemeMode.DARK, reread.themeMode.value)
        assertFalse(reread.preferThemeImage.value)
        assertEquals(0xFF123456.toInt(), reread.themeSeed.value)
        assertFalse(HomeSection.CYCLE in reread.homeSections.value)
        assertFalse(NavTab.BUDGET in reread.navTabs.value)
        assertFalse(reread.showPeriodInCalendar.value)
        assertTrue(reread.showPeriodInWidget.value)
        assertEquals(WidgetFontScale.GRANDE, reread.widgetFontScale.value)

        reread.setThemeSeed(null)
        assertNull(PrefsStore(prefs).themeSeed.value)
    }

    @Test
    fun onboardingAndUpdateStateArePersisted() {
        val prefs = FakeSharedPreferences()
        PrefsStore(prefs).apply {
            assertFalse(onboardingDone.value)
            assertEquals(0L, lastUpdateCheckAt)
            assertNull(ignoredUpdateTag)
            assertNull(availableUpdateJson)
            setOnboardingDone()
            lastUpdateCheckAt = 1_800_000_000_000L
            ignoredUpdateTag = "v1.2.0"
            availableUpdateJson = "{}"
        }
        val reread = PrefsStore(prefs)
        assertTrue(reread.onboardingDone.value)
        assertEquals(1_800_000_000_000L, reread.lastUpdateCheckAt)
        assertEquals("v1.2.0", reread.ignoredUpdateTag)
        assertEquals("{}", reread.availableUpdateJson)
        reread.availableUpdateJson = null
        assertNull(PrefsStore(prefs).availableUpdateJson)
    }

    @Test
    fun homeTabIsAlwaysVisible() {
        assertEquals(listOf(TopLevelDestination.HOME), visibleDestinations(emptySet()))
        assertEquals(
            listOf(TopLevelDestination.HOME, TopLevelDestination.CALENDAR, TopLevelDestination.JOURNAL),
            visibleDestinations(setOf(NavTab.JOURNAL, NavTab.CALENDAR))
        )
    }
}
