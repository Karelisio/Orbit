package io.karelisio.orbit.ui

import android.os.Build
import io.karelisio.orbit.logic.OWNER_EVENT_COLOR
import io.karelisio.orbit.logic.PARTNER_EVENT_COLOR
import io.karelisio.orbit.ui.theme.ThemeColorSource
import io.karelisio.orbit.ui.theme.ThemeMode
import io.karelisio.orbit.ui.theme.parseHexColor
import io.karelisio.orbit.ui.theme.personTones
import io.karelisio.orbit.ui.theme.themeColorSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    private fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun hexParsing() {
        assertEquals(0xFF6750A4.toInt(), parseHexColor("#6750a4"))
        assertEquals(0xFF006874.toInt(), parseHexColor("006874"))
        assertEquals(0xFF79747E.toInt(), parseHexColor("pas une couleur"))
        assertEquals(0xFF79747E.toInt(), parseHexColor(null))
    }

    @Test
    fun personTonesStayReadableInLightAndDark() {
        for (hex in listOf(OWNER_EVENT_COLOR, PARTNER_EVENT_COLOR, "#79747e", "#e07000", "#b3261e")) {
            val argb = parseHexColor(hex)
            val light = personTones(argb, dark = false)
            val dark = personTones(argb, dark = true)
            assertTrue("$hex clair", contrast(light.container, light.onContainer) >= 4.5)
            assertTrue("$hex sombre", contrast(dark.container, dark.onContainer) >= 4.5)
            // Pastille foncée sur fond clair, lumineuse sur fond sombre.
            assertTrue(luminance(light.accent) < luminance(dark.accent))
            assertTrue(contrast(light.accent, 0xFFFFFFFF.toInt()) >= 3.0)
            assertTrue(contrast(dark.accent, 0xFF141218.toInt()) >= 3.0)
        }
    }

    @Test
    fun colorSourcePriority() {
        assertEquals(ThemeColorSource.IMAGE, themeColorSource(true, 0xFF00FF00.toInt(), Build.VERSION_CODES.S))
        assertEquals(ThemeColorSource.SYSTEM, themeColorSource(false, 0xFF00FF00.toInt(), Build.VERSION_CODES.S))
        assertEquals(ThemeColorSource.SYSTEM, themeColorSource(true, null, Build.VERSION_CODES.S))
        assertEquals(ThemeColorSource.BRAND, themeColorSource(true, null, Build.VERSION_CODES.R))
        assertEquals(ThemeColorSource.IMAGE, themeColorSource(true, 1, Build.VERSION_CODES.R))
    }

    @Test
    fun themeMode() {
        assertTrue(ThemeMode.SYSTEM.isDark(true))
        assertTrue(ThemeMode.DARK.isDark(false))
        assertTrue(!ThemeMode.LIGHT.isDark(true))
    }
}
