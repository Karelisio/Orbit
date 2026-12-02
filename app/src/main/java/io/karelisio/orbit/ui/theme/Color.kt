package io.karelisio.orbit.ui.theme

import android.os.Build

/** Violet de marque (#6750a4) : couleur source de repli, avant Android 12 et sans image de thème. */
const val BRAND_SEED: Int = 0xFF6750A4.toInt()

/** D'où viennent les couleurs de l'app. */
enum class ThemeColorSource { IMAGE, SYSTEM, BRAND }

/**
 * Image de thème si elle est préférée et que sa couleur est connue, sinon
 * couleurs dynamiques du système (Android 12+), sinon violet de marque.
 */
fun themeColorSource(
    preferThemeImage: Boolean,
    themeSeed: Int?,
    sdkInt: Int = Build.VERSION.SDK_INT
): ThemeColorSource = when {
    preferThemeImage && themeSeed != null -> ThemeColorSource.IMAGE
    sdkInt >= Build.VERSION_CODES.S -> ThemeColorSource.SYSTEM
    else -> ThemeColorSource.BRAND
}
