package io.karelisio.orbit.data.prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.ktx.themeColorOrNull
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Image de thème de CE téléphone : fichier privé `filesDir/theme_image.jpg`
 * réduit à 800 px de côté, et sa couleur dominante gardée dans [PrefsStore]
 * (`themeSeed`) pour le schéma de couleurs. Choisie dans Réglages.
 */
class ThemeImageStore(private val context: Context, private val prefs: PrefsStore) {

    val file: File get() = File(context.filesDir, FILE_NAME)

    /**
     * Copie l'image [uri] réduite, en tire la couleur source et l'enregistre.
     * false si l'image est illisible (rien n'est changé).
     */
    suspend fun save(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bitmap = decodeScaled(uri) ?: return@withContext false
        val seed = bitmap.asImageBitmap().themeColorOrNull()?.toArgb()
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")
        tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        if (!tmp.renameTo(file)) {
            tmp.delete()
            return@withContext false
        }
        prefs.setThemeSeed(seed)
        true
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        prefs.setThemeSeed(null)
    }

    private fun decodeScaled(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIZE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val longest = max(decoded.width, decoded.height)
        if (longest <= MAX_SIZE) return decoded
        val ratio = MAX_SIZE.toFloat() / longest
        val scaled = decoded.scale(
            (decoded.width * ratio).roundToInt().coerceAtLeast(1),
            (decoded.height * ratio).roundToInt().coerceAtLeast(1)
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private companion object {
        const val FILE_NAME = "theme_image.jpg"
        const val MAX_SIZE = 800
        const val JPEG_QUALITY = 85
    }
}
