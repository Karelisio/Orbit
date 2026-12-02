package io.karelisio.orbit.update

import io.karelisio.orbit.data.model.OrbitJson
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

/** Release GitHub plus récente que la version installée, avec son APK. */
@Serializable
data class UpdateInfo(
    val tag: String,
    val changelog: String,
    @SerialName("apk_url") val apkUrl: String,
    /** Taille de l'APK en octets (0 si inconnue). */
    val size: Long = 0
)

/** Échec lisible (« GitHub a répondu 403 », réseau…). */
class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
internal data class GithubRelease(
    @SerialName("tag_name") val tagName: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList()
)

@Serializable
internal data class GithubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0
)

/**
 * APK à télécharger parmi les assets d'une release : [UpdateChecker.PREFERRED_ASSET]
 * s'il existe, sinon le premier « .apk » (nom de l'asset libre d'une release à l'autre).
 */
internal fun pickApkAsset(assets: List<GithubAsset>): GithubAsset? {
    val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank() }
    return apks.firstOrNull { it.name == UpdateChecker.PREFERRED_ASSET } ?: apks.firstOrNull()
}

/**
 * Réponse de `releases/latest` → [UpdateInfo] si le tag est plus récent que
 * [currentVersion] ET qu'un asset « .apk » est joint ([pickApkAsset]), sinon null.
 */
internal fun parseLatestRelease(json: String, currentVersion: String): UpdateInfo? {
    val release = OrbitJson.decodeFromString(GithubRelease.serializer(), json)
    val tag = release.tagName?.takeIf { it.isNotBlank() } ?: return null
    if (!isNewerVersion(tag, currentVersion)) return null
    val apk = pickApkAsset(release.assets) ?: return null
    return UpdateInfo(tag = tag, changelog = release.body ?: "", apkUrl = apk.browserDownloadUrl, size = apk.size)
}

/** Dernière release GitHub du dépôt [repo] (« owner/name »). */
class UpdateChecker(
    private val repo: String,
    private val http: OkHttpClient
) {
    /** Release plus récente que [currentVersion], ou null si à jour. Lève [UpdateException]. */
    suspend fun latest(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val (code, body) = try {
            http.newCall(request).execute().use { it.code to it.body.string() }
        } catch (e: IOException) {
            throw UpdateException("GitHub injoignable (${e.message ?: "réseau"})", e)
        }
        if (code !in 200..299) throw UpdateException("GitHub a répondu $code")
        try {
            parseLatestRelease(body, currentVersion)
        } catch (e: IllegalArgumentException) {
            // SerializationException en hérite.
            throw UpdateException("Réponse de GitHub illisible", e)
        }
    }

    companion object {
        /** Asset publié par la CI (build-android.yml). */
        const val PREFERRED_ASSET = "orbit-release.apk"

        /** Nom de l'APK téléchargé dans le cache privé (et dans la session PackageInstaller). */
        const val APK_NAME = "orbit-update.apk"

        /** Client partagé par la vérification et le téléchargement : 15 s connexion, 30 s lecture. */
        fun httpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
