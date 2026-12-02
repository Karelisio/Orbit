package io.karelisio.orbit.ui.theme

import android.os.Build
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.dynamicColorScheme

/**
 * Thème d'Orbit : image de thème choisie sur ce téléphone (si préférée),
 * sinon couleurs dynamiques (Material You, Android 12+), sinon violet de
 * marque ; typographie et mouvements « expressive ».
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OrbitTheme(
    dark: Boolean,
    preferThemeImage: Boolean,
    themeSeed: Int?,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val source = themeColorSource(preferThemeImage, themeSeed)
    val colorScheme = remember(source, themeSeed, dark, context) {
        when {
            // Vérification répétée ici pour lint (NewApi) : SYSTEM implique déjà Android 12+.
            source == ThemeColorSource.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            source == ThemeColorSource.IMAGE && themeSeed != null ->
                dynamicColorScheme(seedColor = Color(themeSeed), isDark = dark)
            else -> dynamicColorScheme(seedColor = Color(BRAND_SEED), isDark = dark)
        }
    }
    val animations = rememberSystemAnimationsEnabled()
    CompositionLocalProvider(LocalAnimationsEnabled provides animations) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = OrbitTypography,
            content = content
        )
    }
}
